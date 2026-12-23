package io.github.yagogefaell.asaltamontes.push.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.identifier.UuidV7;
import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushDevice;
import io.github.yagogefaell.asaltamontes.push.domain.PushPlatform;
import io.github.yagogefaell.asaltamontes.push.dto.PushDeviceDto;
import io.github.yagogefaell.asaltamontes.push.dto.RegisterPushDeviceRequest;
import io.github.yagogefaell.asaltamontes.push.dto.UnregisterPushDeviceRequest;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import lombok.RequiredArgsConstructor;

/**
 * The devices of a user that receive push notifications (T42a). Registering is an idempotent upsert by channel and
 * token; a token that was another user's is reassigned to the caller (a shared phone where someone else logs in); each
 * user keeps at most {@link #MAX_DEVICES_PER_USER}, the least recently used one leaves. Tokens and keys are never logged
 * nor returned: they are capabilities to push to the device.
 */
@Service
@RequiredArgsConstructor
public class PushDeviceService {

    static final int MAX_DEVICES_PER_USER = 10;
    /** First key of the advisory lock ("PUSH"), so it cannot clash with other advisory locks of the app. */
    private static final long LOCK_KEY = 0x50555348_00000000L;

    private static final Pattern EXPO_TOKEN = Pattern.compile("^Expo(nent)?PushToken\\[[A-Za-z0-9_-]{8,128}\\]$");
    private static final List<String> PUSH_SERVICE_DOMAINS = List.of(
            "fcm.googleapis.com", "push.services.mozilla.com", "push.apple.com", "notify.windows.com");

    private final PushDeviceRepository repository;
    private final JdbcTemplate jdbc;

    /** The result of a registration: the device and whether it is new (201) or an existing one that was refreshed (200). */
    public record Registration(PushDeviceDto device, boolean created) {}

    @Transactional
    public Registration register(Long userId, RegisterPushDeviceRequest request) {
        String token = request.token().trim();
        String label = blankToNull(request.label());
        String p256dh = blankToNull(request.p256dh());
        String auth = blankToNull(request.auth());
        validate(request.channel(), request.platform(), token, p256dh, auth);
        if (request.channel() == PushChannel.EXPO) {
            // Keys only mean something for Web Push
            p256dh = null;
            auth = null;
        }

        repository.lockUser(LOCK_KEY ^ userId);
        // clock_timestamp(), not now(): after waiting for the lock, now() is the start of the transaction and the row
        // just written could look older than the others and be the one the limit removes
        // A token that changes hands also gets a new public id and creation date: the previous owner's id must be dead
        UUID newId = UuidV7.next();
        PushDeviceDto device = jdbc.queryForObject("""
                INSERT INTO push_devices (public_id, user_id, channel, token, p256dh, auth, platform, label, created_at, last_used_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, clock_timestamp(), clock_timestamp())
                ON CONFLICT (channel, token) DO UPDATE SET
                    public_id = CASE WHEN push_devices.user_id = EXCLUDED.user_id THEN push_devices.public_id ELSE EXCLUDED.public_id END,
                    created_at = CASE WHEN push_devices.user_id = EXCLUDED.user_id THEN push_devices.created_at ELSE clock_timestamp() END,
                    user_id = EXCLUDED.user_id, p256dh = EXCLUDED.p256dh, auth = EXCLUDED.auth,
                    platform = EXCLUDED.platform, label = EXCLUDED.label, last_used_at = clock_timestamp()
                RETURNING public_id, channel, platform, label, created_at, last_used_at
                """, (rs, i) -> new PushDeviceDto(
                        rs.getObject("public_id", UUID.class),
                        PushChannel.valueOf(rs.getString("channel")),
                        PushPlatform.valueOf(rs.getString("platform")),
                        rs.getString("label"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("last_used_at").toInstant()),
                newId, userId, request.channel().name(), token, p256dh, auth, request.platform().name(), label);
        repository.trimToLimit(userId, MAX_DEVICES_PER_USER);
        // Same public id = it was already hers; any other = new device for her (inserted, or taken over from someone else)
        return new Registration(device, device.publicId().equals(newId));
    }

    @Transactional(readOnly = true)
    public List<PushDeviceDto> list(Long userId) {
        return repository.findByUserIdOrderByLastUsedAtDescIdDesc(userId).stream().map(PushDeviceService::toDto).toList();
    }

    /** Idempotent: removing a device that is not there (or is not hers) is not an error, and reveals nothing. */
    @Transactional
    public void remove(Long userId, UUID publicId) {
        repository.deleteOwned(publicId, userId);
    }

    /** Idempotent, and only the caller's own device: someone else's token is left alone. */
    @Transactional
    public void removeByToken(Long userId, UnregisterPushDeviceRequest request) {
        repository.deleteOwnedByToken(request.channel(), request.token().trim(), userId);
    }

    private static PushDeviceDto toDto(PushDevice d) {
        Instant created = d.getCreatedAt();
        return new PushDeviceDto(d.getPublicId(), d.getChannel(), d.getPlatform(), d.getLabel(), created, d.getLastUsedAt());
    }

    private static void validate(PushChannel channel, PushPlatform platform, String token, String p256dh, String auth) {
        if (channel == PushChannel.EXPO) {
            if (platform == PushPlatform.WEB) {
                throw new BadRequestException(MessageKey.of("push.device.platformMismatch"));
            }
            if (!EXPO_TOKEN.matcher(token).matches()) {
                throw new BadRequestException(MessageKey.of("push.device.tokenInvalid"));
            }
            return;
        }
        if (platform != PushPlatform.WEB) {
            throw new BadRequestException(MessageKey.of("push.device.platformMismatch"));
        }
        if (p256dh == null || auth == null) {
            throw new BadRequestException(MessageKey.of("push.device.keysMissing"));
        }
        if (!isPublicHttpsEndpoint(token)) {
            throw new BadRequestException(MessageKey.of("push.device.endpointInvalid"));
        }
    }

    /**
     * The endpoint is a URL that the server will POST to (T42b), so it must belong to a real push service: HTTPS on 443
     * and a host that is, or is under, one of {@link #PUSH_SERVICE_DOMAINS} (FCM for Chrome/Android/Edge-Chromium family,
     * Mozilla, Apple, Windows). An allow-list, not a block-list: IP literals, localhost, private names and trailing-dot
     * tricks ("localhost.") all fall outside it. A new browser vendor means adding its domain here.
     * The sender of T42b must still resolve the host when it sends and refuse private addresses (DNS can be changed later).
     */
    public static boolean isPublicHttpsEndpoint(String endpoint) {
        try {
            URI uri = new URI(endpoint);
            String host = uri.getHost();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) {
                return false;
            }
            String h = host.toLowerCase(Locale.ROOT);
            while (h.endsWith(".")) {
                h = h.substring(0, h.length() - 1);
            }
            for (String domain : PUSH_SERVICE_DOMAINS) {
                if (h.equals(domain) || h.endsWith("." + domain)) {
                    return true;
                }
            }
            return false;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    /**
     * The push service an endpoint belongs to (the matching domain of the allow-list, e.g. {@code push.apple.com}), or
     * {@code other}. Bounded on purpose: it goes into logs and metric tags, where an arbitrary subdomain would grow the
     * number of series without limit.
     */
    public static String pushServiceOf(String endpoint) {
        try {
            String host = new URI(endpoint).getHost();
            if (host != null) {
                String h = host.toLowerCase(Locale.ROOT);
                for (String domain : PUSH_SERVICE_DOMAINS) {
                    if (h.equals(domain) || h.endsWith("." + domain)) {
                        return domain;
                    }
                }
            }
        } catch (URISyntaxException e) {
            // falls through
        }
        return "other";
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
