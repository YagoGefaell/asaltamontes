package io.github.yagogefaell.asaltamontes.push.service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;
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

    private record Report(boolean visible, UUID conversationId) {
    }

    private final SimpUserRegistry userRegistry;
    /** user id → session id → last report. */
    private final ConcurrentHashMap<Long, ConcurrentHashMap<String, Report>> reports = new ConcurrentHashMap<>();

    public AppPresence(SimpUserRegistry userRegistry) {
        this.userRegistry = userRegistry;
    }

    /** Records what a session is showing. {@code conversationId} only counts if the app is visible. */
    public void report(Long userId, String sessionId, boolean visible, UUID conversationId) {
        if (userId == null || sessionId == null) {
            return;
        }
        reports.computeIfAbsent(userId, id -> new ConcurrentHashMap<>())
                .put(sessionId, new Report(visible, visible ? conversationId : null));
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        forget(event.getSessionId());
    }

    void forget(String sessionId) {
        reports.forEach((userId, sessions) -> {
            sessions.remove(sessionId);
            if (sessions.isEmpty()) {
                reports.computeIfPresent(userId, (k, v) -> v.isEmpty() ? null : v);
            }
        });
    }

    /** Some live session of her has the app visible, on any screen. */
    public boolean isVisible(Long userId) {
        return anyLive(userId, report -> report.visible());
    }

    /** Some live, visible session of her has this chat open. */
    public boolean isViewingChat(Long userId, UUID conversationId) {
        return conversationId != null && anyLive(userId, report -> report.visible() && conversationId.equals(report.conversationId()));
    }

    private boolean anyLive(Long userId, java.util.function.Predicate<Report> test) {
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
