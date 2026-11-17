package io.github.yagogefaell.asaltamontes.user.activity;

import java.security.Principal;
import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;

import io.github.yagogefaell.asaltamontes.infrastructure.config.AsyncConfig;

/**
 * Records the last day a user used the app (T46a): {@code users.last_active_on}, a date and nothing else, used only for
 * the aggregated figures of the administration panel. Written at most once a day per user, when she opens a STOMP
 * connection, in a separate thread so the connection never waits. It does not touch the login flow (D-012).
 * <p>
 * Two guards keep the write rate at one per user per day: a map of the day already written (a reconnect costs no query)
 * and the {@code WHERE} of the {@code UPDATE} itself (another instance, or a restart, writes nothing either).
 */
@Component
public class UserActivityRecorder {

    private static final Logger log = LoggerFactory.getLogger(UserActivityRecorder.class);
    /** Safety valve for the map (one entry per user active today): far above any real load, cleared if ever reached. */
    private static final int MAX_TRACKED = 200_000;

    private final JdbcTemplate jdbc;
    private final Map<Long, LocalDate> recorded = new ConcurrentHashMap<>();

    public UserActivityRecorder(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** The day used everywhere for "activity" (the server's calendar day). */
    public static LocalDate today() {
        return LocalDate.now();
    }

    @EventListener
    @Async(AsyncConfig.ACTIVITY_EXECUTOR)
    public void onConnected(SessionConnectedEvent event) {
        Principal user = event.getUser();
        if (user == null) {
            return;
        }
        try {
            // The principal's name is the user id (WebSocketJwtInterceptor)
            record(Long.parseLong(user.getName()));
        } catch (RuntimeException e) {
            // Statistics never break (or even slow) a connection
            log.warn("Could not record the last active day: {}", e.toString());
        }
    }

    void record(long userId) {
        LocalDate today = today();
        if (today.equals(recorded.get(userId))) {
            return;
        }
        markActive(userId, today);
        if (recorded.size() >= MAX_TRACKED) {
            recorded.clear();
        }
        recorded.put(userId, today);
    }

    /** @return 1 if the day was written, 0 if she already had it (or a later one) */
    int markActive(long userId, LocalDate day) {
        return jdbc.update("UPDATE users SET last_active_on = ? WHERE id = ? AND (last_active_on IS NULL OR last_active_on < ?)",
                day, userId, day);
    }
}
