package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.user.SimpSession;
import org.springframework.messaging.simp.user.SimpUser;
import org.springframework.messaging.simp.user.SimpUserRegistry;

import io.github.yagogefaell.asaltamontes.push.service.AppPresence;

/** T49a, D-046: what counts as "she is looking at it". */
class AppPresenceTest {

    private final SimpUserRegistry registry = mock(SimpUserRegistry.class);
    private final AppPresence presence = new AppPresence(registry);
    private final UUID chat = UUID.randomUUID();

    private void sessionIsLive(long userId, String sessionId) {
        SimpUser user = mock(SimpUser.class);
        when(user.getSession(sessionId)).thenReturn(mock(SimpSession.class));
        when(registry.getUser(String.valueOf(userId))).thenReturn(user);
    }

    @Test
    void nothingReported_isNotVisible() {
        sessionIsLive(1L, "s1");
        assertThat(presence.isVisible(1L)).isFalse();
        assertThat(presence.isViewingChat(1L, chat)).isFalse();
    }

    @Test
    void hiddenIsNotVisible_andAChatOnlyCountsWhileVisible() {
        sessionIsLive(1L, "s1");
        presence.report(1L, "s1", false, chat);
        assertThat(presence.isVisible(1L)).isFalse();
        assertThat(presence.isViewingChat(1L, chat)).isFalse();
    }

    @Test
    void visibleWithAChat_isVisibleAndViewingOnlyThatChat() {
        sessionIsLive(1L, "s1");
        presence.report(1L, "s1", true, chat);
        assertThat(presence.isVisible(1L)).isTrue();
        assertThat(presence.isViewingChat(1L, chat)).isTrue();
        assertThat(presence.isViewingChat(1L, UUID.randomUUID())).isFalse();
        assertThat(presence.isVisible(2L)).isFalse();
    }

    @Test
    void aReportOfASessionTheBrokerDoesNotHave_isNotRecordedAtAll() {
        presence.report(1L, "dead", true, chat); // no such user in the registry
        assertThat(presence.trackedSessions()).isZero();

        SimpUser user = mock(SimpUser.class); // she is connected, but with another session
        when(registry.getUser("1")).thenReturn(user);
        presence.report(1L, "dead", true, chat);
        assertThat(presence.trackedSessions()).isZero();
        assertThat(presence.isVisible(1L)).isFalse();
    }

    @Test
    void whenTheBrokerLosesASession_itNoLongerCounts_andThePurgeForgetsIt() {
        sessionIsLive(1L, "s1");
        presence.report(1L, "s1", true, chat);
        assertThat(presence.trackedSessions()).isOne();

        when(registry.getUser("1")).thenReturn(null);
        assertThat(presence.isVisible(1L)).isFalse();
        presence.purgeDeadSessions();
        assertThat(presence.trackedSessions()).isZero();
    }

    @Test
    void thePurgeKeepsTheLiveSessions() {
        sessionIsLive(1L, "s1");
        presence.report(1L, "s1", true, chat);
        presence.purgeDeadSessions();
        assertThat(presence.trackedSessions()).isOne();
        assertThat(presence.isVisible(1L)).isTrue();
    }

    @Test
    void forgetRemovesOnlyThatSession() {
        SimpUser user = mock(SimpUser.class);
        when(user.getSession("a")).thenReturn(mock(SimpSession.class));
        when(user.getSession("b")).thenReturn(mock(SimpSession.class));
        when(registry.getUser("1")).thenReturn(user);
        presence.report(1L, "a", true, chat);
        presence.report(1L, "b", false, null);

        presence.forget("a");

        assertThat(presence.trackedSessions()).isOne();
        assertThat(presence.isVisible(1L)).isFalse();
    }

    @Test
    void anIdenticalReportWithinASecondIsIgnored_butTheFirstAndChangesAreNot() {
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(10_000);
        Clock clock = new Clock() {
            @Override public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public java.time.Instant instant() { return java.time.Instant.ofEpochMilli(now.get()); }
        };
        AppPresence timed = new AppPresence(registry, clock);
        sessionIsLive(1L, "s1");

        timed.report(1L, "s1", true, chat);
        assertThat(timed.isVisible(1L)).isTrue();

        // A change goes through at once, even right after
        now.addAndGet(100);
        timed.report(1L, "s1", false, null);
        assertThat(timed.isVisible(1L)).isFalse();

        // Identical to the last one, 200 ms later: ignored (and harmless, the state is the same)
        now.addAndGet(100);
        timed.report(1L, "s1", false, null);
        assertThat(timed.isVisible(1L)).isFalse();

        // Identical but after the window: accepted again
        now.addAndGet(2_000);
        timed.report(1L, "s1", false, null);
        timed.report(1L, "s1", true, chat);
        assertThat(timed.isViewingChat(1L, chat)).isTrue();
    }
}
