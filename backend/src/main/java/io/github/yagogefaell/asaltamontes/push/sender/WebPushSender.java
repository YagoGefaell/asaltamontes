package io.github.yagogefaell.asaltamontes.push.sender;

import java.io.IOException;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.service.PushDeviceService;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage;
import io.github.yagogefaell.asaltamontes.push.service.PushSender;
import io.github.yagogefaell.asaltamontes.push.service.PushTarget;
import io.jsonwebtoken.Jwts;

/**
 * Standard Web Push (RFC 8030) with VAPID (RFC 8292) and encrypted payloads (RFC 8291), straight to the push service of
 * the browser; no third-party service in between. Written on the JDK's crypto and the JWT library the app already has
 * instead of a Web Push library (see the PR of T42b for why).
 *
 * <p>Off unless both VAPID keys are set (and then the application refuses to start if they are malformed or are not a
 * pair: a wrong key would otherwise fail silently on every send). Before connecting it checks the endpoint again
 * against the allow-list, resolves the host itself and refuses non-public addresses, connects to the checked address
 * ({@link PinnedHttpsTransport}), follows no redirects and times out. Logs say what happened, never to whom or what.
 */
@Component
public class WebPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(WebPushSender.class);

    private static final Duration VAPID_LIFETIME = Duration.ofHours(12);
    private static final Duration VAPID_REFRESH_MARGIN = Duration.ofHours(1);
    private static final Base64.Encoder B64URL = Base64.getUrlEncoder().withoutPadding();

    /** Looks a host name up. */
    @FunctionalInterface
    interface HostResolver {
        InetAddress[] resolve(String host) throws IOException;
    }

    private record CachedToken(String jwt, Instant expiresAt) {
    }

    private final boolean enabled;
    private final PrivateKey privateKey;
    private final String subject;
    private final String publicKeyParam;
    private final ObjectMapper objectMapper;
    private final PinnedHttpsTransport transport;
    private final HostResolver resolver;
    private final Map<String, CachedToken> tokens = new ConcurrentHashMap<>();

    @Autowired
    public WebPushSender(@Value("${asaltamontes.push.web.vapid-public-key:}") String publicKey,
                         @Value("${asaltamontes.push.web.vapid-private-key:}") String privateKey,
                         @Value("${asaltamontes.push.web.subject:}") String subject,
                         ObjectMapper objectMapper) {
        this(publicKey, privateKey, subject, objectMapper, new PinnedHttpsTransport(), InetAddress::getAllByName);
    }

    WebPushSender(String publicKey, String privateKey, String subject, ObjectMapper objectMapper,
                  PinnedHttpsTransport transport, HostResolver resolver) {
        this.objectMapper = objectMapper;
        this.transport = transport;
        this.resolver = resolver;
        boolean noPublic = publicKey == null || publicKey.isBlank();
        boolean noPrivate = privateKey == null || privateKey.isBlank();
        if (noPublic && noPrivate) {
            this.enabled = false;
            this.privateKey = null;
            this.subject = null;
            this.publicKeyParam = null;
            log.info("Web Push is off: no VAPID keys configured (WEB_PUSH_VAPID_PUBLIC_KEY / WEB_PUSH_VAPID_PRIVATE_KEY)");
            return;
        }
        if (noPublic || noPrivate) {
            throw new IllegalStateException("Web Push needs both WEB_PUSH_VAPID_PUBLIC_KEY and WEB_PUSH_VAPID_PRIVATE_KEY");
        }
        if (subject == null || !(subject.startsWith("mailto:") || subject.startsWith("https://"))) {
            throw new IllegalStateException("WEB_PUSH_SUBJECT must be a mailto: or https: URL (VAPID contact)");
        }
        try {
            byte[] publicBytes = Base64.getUrlDecoder().decode(publicKey.trim());
            byte[] privateBytes = Base64.getUrlDecoder().decode(privateKey.trim());
            PublicKey vapidPublic = WebPushEncryption.decodePublic(publicBytes);
            PrivateKey vapidPrivate = WebPushEncryption.decodePrivate(privateBytes);
            requirePair(vapidPrivate, vapidPublic);
            this.privateKey = vapidPrivate;
            this.publicKeyParam = B64URL.encodeToString(WebPushEncryption.encodePublic((ECPublicKey) vapidPublic));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("The VAPID keys are not valid (generate them again, see README)");
        }
        this.subject = subject;
        this.enabled = true;
        log.info("Web Push is on");
    }

    /** Signs and verifies something: the only way the JDK offers to know that the two halves belong together. */
    private static void requirePair(PrivateKey privateKey, PublicKey publicKey) throws GeneralSecurityException {
        byte[] data = "vapid".getBytes(StandardCharsets.US_ASCII);
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(privateKey);
        signer.update(data);
        byte[] signature = signer.sign();
        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(publicKey);
        verifier.update(data);
        if (!verifier.verify(signature)) {
            throw new GeneralSecurityException("VAPID keys are not a pair");
        }
    }

    @Override
    public PushChannel channel() {
        return PushChannel.WEB_PUSH;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    /** The public VAPID key (base64url, uncompressed point) the browser subscribes with, or {@code null} when off. */
    public String publicKey() {
        return publicKeyParam;
    }

    @Override
    public Result send(PushTarget target, PushMessage message) {
        if (!enabled) {
            return Result.FAILED;
        }
        // The same allow-list as the registration: a row from before it, or a hand-edited one, is dropped
        if (!PushDeviceService.isPublicHttpsEndpoint(target.token())) {
            return Result.GONE;
        }
        URI endpoint = URI.create(target.token());

        byte[] body;
        try {
            body = WebPushEncryption.encrypt(payload(message), decode(target.p256dh()), decode(target.auth()));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Keys that cannot encrypt will never work for this subscription
            return Result.GONE;
        }

        InetAddress address;
        try {
            address = publicAddressOf(endpoint.getHost());
        } catch (IOException e) {
            log.warn("Web Push: the push service host could not be resolved or is not public");
            return Result.FAILED;
        }

        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "vapid t=" + vapidToken(endpoint) + ", k=" + publicKeyParam);
        headers.put("Content-Type", "application/octet-stream");
        headers.put("Content-Encoding", "aes128gcm");
        headers.put("TTL", String.valueOf(Math.max(0, message.ttl().toSeconds())));
        headers.put("Urgency", message.urgency().headerValue());
        if (message.tag() != null) {
            headers.put("Topic", topic(message.tag()));
        }

        try {
            int status = transport.post(address, endpoint, headers, body);
            if (status >= 200 && status < 300) {
                return Result.DELIVERED;
            }
            if (status == 404 || status == 410) {
                return Result.GONE;
            }
            // 401/403 with a valid subscription means the push service rejects our VAPID identity: worth an error
            if (status == 401 || status == 403) {
                log.error("Web Push: the push service rejected the VAPID credentials (HTTP {})", status);
            } else {
                log.warn("Web Push: not delivered (HTTP {})", status);
            }
            return Result.FAILED;
        } catch (IOException e) {
            log.warn("Web Push: not delivered ({})", e.getClass().getSimpleName());
            return Result.FAILED;
        }
    }

    /** Every address the name resolves to must be public (one internal record is enough to refuse), and one is used. */
    private InetAddress publicAddressOf(String host) throws IOException {
        InetAddress[] addresses = resolver.resolve(host);
        if (addresses == null || addresses.length == 0) {
            throw new IOException("No address");
        }
        for (InetAddress address : addresses) {
            if (!PublicAddresses.isPublic(address)) {
                throw new IOException("Not a public address");
            }
        }
        return addresses[0];
    }

    byte[] payload(PushMessage message) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("title", message.title());
        json.put("body", message.body());
        json.put("url", message.url());
        json.put("tag", message.tag());
        json.put("kind", message.kind());
        json.put("type", message.type());
        json.put("badge", message.badge());
        try {
            return objectMapper.writeValueAsBytes(json);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Payload not serializable", e);
        }
    }

    private static byte[] decode(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Missing key");
        }
        return Base64.getUrlDecoder().decode(value);
    }

    /** VAPID JWT for the origin of the push service; reused until it is about to expire. */
    private String vapidToken(URI endpoint) {
        String audience = "https://" + endpoint.getHost().toLowerCase(java.util.Locale.ROOT);
        Instant now = Instant.now();
        CachedToken cached = tokens.get(audience);
        if (cached != null && cached.expiresAt().minus(VAPID_REFRESH_MARGIN).isAfter(now)) {
            return cached.jwt();
        }
        Instant expires = now.plus(VAPID_LIFETIME);
        String jwt = Jwts.builder()
                .audience().add(audience).and()
                .subject(subject)
                .expiration(Date.from(expires))
                .signWith(privateKey, Jwts.SIG.ES256)
                .compact();
        if (tokens.size() >= 50) {
            // Subdomains of the allow-list are registrable by anyone: do not let them grow the cache
            tokens.clear();
        }
        tokens.put(audience, new CachedToken(jwt, expires));
        return jwt;
    }

    /** The Topic header replaces a pending message with the same one: at most 32 characters of URL-safe base64. */
    static String topic(String tag) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(tag.getBytes(StandardCharsets.UTF_8));
            return B64URL.encodeToString(Arrays.copyOf(hash, 18));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
