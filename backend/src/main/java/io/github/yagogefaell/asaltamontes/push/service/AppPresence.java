package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * What each live STOMP session says it is showing (D-046): whether the app is visible and which chat is open. The push
 * dispatcher uses it to decide if a push is redundant ("she is looking at it") or not ("the app is in her pocket").
 *
 * <p>It is only read by the server: it is never sent to any client, so nobody can find out whether another user is
 * connected or what she has open. A session that never reported counts as hidden (a push too many is better than a
 * missed one). What a session reported only counts while the broker still has that session, so a connection that dies
 * (no heartbeats, see {@code WebSocketConfig}) stops suppressing pushes even if its disconnect event was missed.
 *
 * <p>It lives in the memory of this instance: with one backend (D-007) that is the whole truth. With several replicas
 * (T48) it must move to a shared store.
 */
@Component
public class AppPresence {

    private record Report(boolean visible, UUID conversationId, long at) {
    }

    /** An identical report of the same session closer than this to the previous one is ignored (a misbehaving client). */
    static final long IDENTICAL_REPORT_WINDOW_MS = 1_000;

    private final SimpUserRegistry userRegistry;
    private final Clock clock;
    /** user id → session id → last report. */
    private final ConcurrentHashMap<Long, ConcurrentHashMap<String, Report>> reports = new ConcurrentHashMap<>();
    /** session id → user id, so a disconnect does not have to look through every user. */
    private final ConcurrentHashMap<String, Long> userOfSession = new ConcurrentHashMap<>();

    @Autowired
    public AppPresence(SimpUserRegistry userRegistry) {
        this(userRegistry, Clock.systemUTC());
    }

    public AppPresence(SimpUserRegistry userRegistry, Clock clock) {
        this.userRegistry = userRegistry;
        this.clock = clock;
    }

    /**
     * Records what a session is showing. {@code conversationId} only counts if the app is visible. A session the broker
     * does not have (already closed, or never connected) is not recorded, so a late report cannot outlive its session.
     */
    public void report(Long userId, String sessionId, boolean visible, UUID conversationId) {
        if (userId == null || sessionId == null || !isLive(userId, sessionId)) {
            return;
        }
        UUID chat = visible ? conversationId : null;
        long now = clock.millis();
        ConcurrentHashMap<String, Report> sessions = reports.computeIfAbsent(userId, id -> new ConcurrentHashMap<>());
        Report previous = sessions.get(sessionId);
        if (previous != null && previous.visible() == visible && Objects.equals(previous.conversationId(), chat)
                && now - previous.at() < IDENTICAL_REPORT_WINDOW_MS) {
            return;
        }
        sessions.put(sessionId, new Report(visible, chat, now));
        userOfSession.put(sessionId, userId);
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        forget(event.getSessionId());
    }

    public void forget(String sessionId) {
        Long userId = userOfSession.remove(sessionId);
        if (userId == null) {
            return;
        }
        reports.computeIfPresent(userId, (k, sessions) -> {
            sessions.remove(sessionId);
            return sessions.isEmpty() ? null : sessions;
        });
    }

    /** Drops what is left of sessions the broker no longer has (a disconnect event that was missed). */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void purgeDeadSessions() {
        userOfSession.forEach((sessionId, userId) -> {
            if (!isLive(userId, sessionId)) {
                forget(sessionId);
            }
        });
    }

    /** Sessions with a report (for tests and diagnostics). */
    public int trackedSessions() {
        return userOfSession.size();
    }

    private boolean isLive(Long userId, String sessionId) {
        SimpUser user = userRegistry.getUser(String.valueOf(userId));
        return user != null && user.getSession(sessionId) != null;
    }

    /** Some live session of her has the app visible, on any screen. */
    public boolean isVisible(Long userId) {
        return anyLive(userId, report -> report.visible());
    }

    /** Some live, visible session of her has this chat open. */
    public boolean isViewingChat(Long userId, UUID conversationId) {
        return conversationId != null && anyLive(userId, report -> report.visible() && conversationId.equals(report.conversationId()));
    }

    private boolean anyLive(Long userId, Predicate<Report> test) {
        ConcurrentHashMap<String, Report> sessions = reports.get(userId);
        if (sessions == null) {
            return false;
        }
        SimpUser user = userRegistry.getUser(String.valueOf(userId));
        if (user == null) {
            return false;
        }
        return sessions.entrySet().stream().anyMatch(e -> test.test(e.getValue()) && user.getSession(e.getKey()) != null);
    }
}
