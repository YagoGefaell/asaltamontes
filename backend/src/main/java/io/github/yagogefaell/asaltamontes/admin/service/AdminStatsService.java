package io.github.yagogefaell.asaltamontes.admin.service;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.stereotype.Service;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminStatsDto;
import io.github.yagogefaell.asaltamontes.media.MediaProperties;

/**
 * Service status for the administration panel (T46a, D-041). It must never put the service under strain, so:
 * only {@code COUNT}/{@code SUM} over indexed columns (the indexes come from V40, each query's plan is in the PR),
 * everything cached in memory for {@link #CACHE_TTL} (a single computation at a time), and "connected now" read from
 * the in-memory STOMP registry, which is free and is not cached.
 * <p>
 * The hidden STAFF account (D-041) is in no figure: user counts exclude it explicitly, and it cannot connect to the
 * WebSocket, send messages, organise events or register push devices (it only reaches {@code /api/admin/**}), so the
 * other tables hold nothing of hers.
 */
@Service
public class AdminStatsService {

    static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final Logger log = LoggerFactory.getLogger(AdminStatsService.class);

    /** The people: not the STAFF account, not purged, not waiting for deletion. Matches the partial indexes of V40. */
    private static final String PEOPLE = "account_type = 'PERSON' AND deleted_at IS NULL AND deletion_requested_at IS NULL";

    private final JdbcTemplate jdbc;
    private final SimpUserRegistry userRegistry;
    private final ObjectProvider<BuildProperties> buildProperties;
    private final MediaProperties mediaProperties;
    private final Clock clock;

    private AdminStatsDto cached;
    private Instant cachedAt;

    @Autowired
    public AdminStatsService(JdbcTemplate jdbc, SimpUserRegistry userRegistry, ObjectProvider<BuildProperties> buildProperties,
            MediaProperties mediaProperties) {
        this(jdbc, userRegistry, buildProperties, mediaProperties, Clock.systemDefaultZone());
    }

    AdminStatsService(JdbcTemplate jdbc, SimpUserRegistry userRegistry, ObjectProvider<BuildProperties> buildProperties,
            MediaProperties mediaProperties, Clock clock) {
        this.jdbc = jdbc;
        this.userRegistry = userRegistry;
        this.buildProperties = buildProperties;
        this.mediaProperties = mediaProperties;
        this.clock = clock;
    }

    public AdminStatsDto stats() {
        AdminStatsDto snapshot = snapshot();
        return new AdminStatsDto(snapshot.generatedAt(), new AdminStatsDto.Now(userRegistry.getUserCount()), snapshot.users(),
                snapshot.activity(), snapshot.chat(), snapshot.events(), snapshot.communities(), snapshot.moderation(), snapshot.service());
    }

    /** Forgets the cached figures (the next call recomputes them). */
    public synchronized void invalidate() {
        cached = null;
        cachedAt = null;
    }

    private synchronized AdminStatsDto snapshot() {
        Instant now = clock.instant();
        if (cached == null || Duration.between(cachedAt, now).compareTo(CACHE_TTL) >= 0) {
            cached = compute(now);
            cachedAt = now;
        }
        return cached;
    }

    private AdminStatsDto compute(Instant instant) {
        ZoneId zone = clock.getZone();
        LocalDateTime now = LocalDateTime.ofInstant(instant, zone);
        OffsetDateTime nowWithZone = OffsetDateTime.ofInstant(instant, zone);
        LocalDate today = now.toLocalDate();
        LocalDateTime startOfToday = today.atStartOfDay();

        AdminStatsDto.Users users = new AdminStatsDto.Users(
                count("SELECT COUNT(*) FROM users WHERE " + PEOPLE),
                count("SELECT COUNT(*) FROM users WHERE " + PEOPLE + " AND created_at >= ?", now.minusDays(7)),
                count("SELECT COUNT(*) FROM users WHERE " + PEOPLE + " AND created_at >= ?", now.minusDays(30)),
                count("SELECT COUNT(*) FROM users WHERE " + PEOPLE + " AND (suspended_permanently OR suspended_until > ?)", now));

        String active = "SELECT COUNT(*) FROM users WHERE last_active_on IS NOT NULL AND " + PEOPLE + " AND last_active_on >= ?";
        AdminStatsDto.Activity activity = new AdminStatsDto.Activity(
                count(active, today), count(active, today.minusDays(6)), count(active, today.minusDays(29)));

        // System messages (no sender) are not messages anyone sent
        String messages = "SELECT COUNT(*) FROM messages WHERE type = 'USER' AND sent_at >= ?";
        AdminStatsDto.Chat chat = new AdminStatsDto.Chat(count(messages, startOfToday), count(messages, now.minusDays(7)));

        AdminStatsDto.Events events = new AdminStatsDto.Events(
                count("SELECT COUNT(*) FROM events WHERE status = 'SCHEDULED' AND starts_at > ?", nowWithZone),
                count("SELECT COUNT(*) FROM events WHERE created_at >= ?", nowWithZone.minusDays(7)),
                count("SELECT COALESCE(SUM(attendee_count), 0) FROM events WHERE status = 'SCHEDULED' AND starts_at > ?", nowWithZone));

        AdminStatsDto.Communities communities = new AdminStatsDto.Communities(
                // T66: a merged community is an empty shell of another one, not a community; nor is a deleted one (BUG-152)
                count("SELECT COUNT(*) FROM communities WHERE merged_into_id IS NULL AND deleted_at IS NULL"),
                count("SELECT COUNT(*) FROM communities WHERE merged_into_id IS NULL AND deleted_at IS NULL AND created_at >= ?", now.minusDays(30)));

        AdminStatsDto.Moderation moderation = new AdminStatsDto.Moderation(
                count("SELECT COUNT(*) FROM reports WHERE status = 'OPEN'"),
                count("SELECT COUNT(*) FROM feedback WHERE status = 'NEW'"),
                count("SELECT COUNT(*) FROM community_verification_requests WHERE status = 'PENDING'"));

        return new AdminStatsDto(instant, null, users, activity, chat, events, communities, moderation, service(instant,
                count("SELECT COUNT(*) FROM push_devices WHERE channel = 'WEB_PUSH'")));
    }

    private AdminStatsDto.Service service(Instant instant, long webPushDevices) {
        BuildProperties build = buildProperties.getIfAvailable();
        Instant started = Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime());
        Long free = null;
        Long total = null;
        try {
            // The volume of the media folder: asks the file system, it does not walk any file
            var store = Files.getFileStore(Path.of(mediaProperties.getDir()));
            free = store.getUsableSpace();
            total = store.getTotalSpace();
        } catch (IOException | RuntimeException e) {
            log.debug("Disk space of the media folder is not available: {}", e.toString());
        }
        return new AdminStatsDto.Service(build == null ? null : build.getVersion(), started, free, total, webPushDevices);
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }
}
