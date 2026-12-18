package io.github.yagogefaell.asaltamontes.push.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationDto;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.Delivery;
import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushDevice;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** BUG-135 and BUG-136: the author by her id, and large dispatches walked page by page so nobody is always left out. */
class PushDispatcherPagingTest {

    private static final UUID CHAT = UUID.randomUUID();

    private final PushDeviceRepository devices = mock(PushDeviceRepository.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AppPresence presence = mock(AppPresence.class);
    private final PendingCounter pending = mock(PendingCounter.class);
    private final PushSender sender = mock(PushSender.class);
    private final Set<String> delivered = ConcurrentHashMap.newKeySet();
    private PushDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        when(sender.isEnabled()).thenReturn(true);
        when(sender.channel()).thenReturn(PushChannel.WEB_PUSH);
        when(sender.deliver(any(), any())).thenAnswer(invocation -> {
            delivered.add(invocation.<PushTarget>getArgument(0).token());
            return PushSender.Outcome.of(PushSender.Result.DELIVERED);
        });
        when(jdbc.queryForList(anyString(), any(UUID.class))).thenReturn(List.<Map<String, Object>>of(Map.of("chat_type", "GROUP", "group_name", "Grupo")));
        dispatcher = new PushDispatcher(devices, List.of(sender), new PushContentFactory(), new PushThrottle(),
                mock(BlockService.class), presence, jdbc, new SimpleMeterRegistry(), pending, 2);
    }

    private static PushDevice device(long id, long userId) {
        PushDevice device = mock(PushDevice.class);
        when(device.getId()).thenReturn(id);
        when(device.getUserId()).thenReturn(userId);
        when(device.getChannel()).thenReturn(PushChannel.WEB_PUSH);
        when(device.getToken()).thenReturn("token-" + id);
        return device;
    }

    private static MessageDto message(String senderUsername) {
        return new MessageDto(UUID.randomUUID(), CHAT, senderUsername, "hola", LocalDateTime.now(), null, "Ana");
    }

    @Test
    void theAuthorIsLeftOutByHerId_withoutLookingHerUsernameUp() {
        List<PushDevice> page1 = List.of(device(10, 2));
        when(devices.findEligibleByConversation(eq(CHAT), eq(1L), eq(0L), anyInt())).thenReturn(page1);

        // The username is no longer hers (she renamed herself and someone else took it): it must not matter
        dispatcher.dispatchChatMessage(message("old-name"), 1L);

        assertThat(delivered).containsExactly("token-10");
        verify(jdbc, never()).queryForList(eq("SELECT id FROM users WHERE username = ?"), eq(Long.class), any());
    }

    @Test
    void aChatWithMoreDevicesThanAPage_reachesThemAll_andDecidesEachRecipientOnce() {
        // User 7 has a device on each page: she is filtered and her badge counted once
        List<PushDevice> page2 = List.of(device(3, 7), device(5, 8));
        when(devices.findEligibleByConversation(eq(CHAT), eq(1L), eq(0L), eq(2))).thenReturn(page2);
        List<PushDevice> page3 = List.of(device(9, 7), device(11, 9));
        when(devices.findEligibleByConversation(eq(CHAT), eq(1L), eq(5L), eq(2))).thenReturn(page3);
        List<PushDevice> page4 = List.of(device(12, 10));
        when(devices.findEligibleByConversation(eq(CHAT), eq(1L), eq(11L), eq(2))).thenReturn(page4);

        dispatcher.dispatchChatMessage(message("ana"), 1L);

        assertThat(delivered).containsExactlyInAnyOrder("token-3", "token-5", "token-9", "token-11", "token-12");
        verify(presence, times(1)).isVisible(7L);
        verify(pending, times(1)).forUser(7L);
        verify(devices, never()).findEligibleByConversation(eq(CHAT), eq(1L), eq(12L), anyInt());
    }

    @Test
    void notificationsForMoreDevicesThanAPage_reachThemAll() {
        List<PushDevice> page5 = List.of(device(3, 7), device(5, 8));
        when(devices.findEligibleByUserIds(any(), eq(0L), eq(2))).thenReturn(page5);
        List<PushDevice> page6 = List.of(device(9, 7), device(11, 8));
        when(devices.findEligibleByUserIds(any(), eq(5L), eq(2))).thenReturn(page6);
        when(devices.findEligibleByUserIds(any(), eq(11L), eq(2))).thenReturn(List.of());

        dispatcher.dispatchNotifications(List.of(delivery(7), delivery(8)));

        assertThat(delivered).containsExactlyInAnyOrder("token-3", "token-5", "token-9", "token-11");
        verify(presence, times(1)).isVisible(7L);
        verify(pending, times(1)).forUser(8L);
    }

    @Test
    void aPageWhoseIdsDoNotMoveForward_endsTheDispatch() {
        List<PushDevice> page7 = List.of(device(0, 7), device(0, 8));
        when(devices.findEligibleByUserIds(any(), anyLong(), anyInt())).thenReturn(page7);

        dispatcher.dispatchNotifications(List.of(delivery(7), delivery(8)));

        verify(devices, times(1)).findEligibleByUserIds(any(), anyLong(), anyInt());
    }

    private static Delivery delivery(long userId) {
        return new Delivery(userId, new NotificationDto(UUID.randomUUID(), NotificationType.COMMUNITY_JOIN_APPROVED, null, null,
                Map.of(), 1, List.of(), null, Instant.now()));
    }
}
