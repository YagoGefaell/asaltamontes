package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
    void aReportOfASessionTheBrokerNoLongerHas_doesNotCount() {
        presence.report(1L, "dead", true, chat);
        when(registry.getUser("1")).thenReturn(null);
        assertThat(presence.isVisible(1L)).isFalse();

        SimpUser user = mock(SimpUser.class); // she is connected, but with another session
        when(registry.getUser("1")).thenReturn(user);
        assertThat(presence.isVisible(1L)).isFalse();
        assertThat(presence.isViewingChat(1L, chat)).isFalse();
    }
}
