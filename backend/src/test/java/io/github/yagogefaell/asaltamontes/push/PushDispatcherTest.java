package io.github.yagogefaell.asaltamontes.push;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.message.domain.MessageType;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationDto;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.Delivery;
import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushDevice;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage;
import io.github.yagogefaell.asaltamontes.push.service.PushTarget;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.push.service.AppPresence;
import io.github.yagogefaell.asaltamontes.push.service.PushContentFactory;
import io.github.yagogefaell.asaltamontes.push.service.PushDispatcher;
import io.github.yagogefaell.asaltamontes.push.service.PushSender;
import io.github.yagogefaell.asaltamontes.push.service.PushThrottle;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.push.service.PendingCounter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** T42b: without credentials the dispatcher does nothing, not even a query. */
class PushDispatcherTest {

    @Test
    void withoutAnEnabledSender_nothingIsQueried() {
        PushSender off = mock(PushSender.class);
        when(off.isEnabled()).thenReturn(false);
        when(off.channel()).thenReturn(PushChannel.WEB_PUSH);
        PushDeviceRepository devices = mock(PushDeviceRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PushDispatcher dispatcher = new PushDispatcher(devices, List.of(off), new PushContentFactory(), new PushThrottle(),
                mock(BlockService.class), mock(AppPresence.class), jdbc, new SimpleMeterRegistry(), mock(PendingCounter.class));

        dispatcher.dispatchChatMessage(new MessageDto(UUID.randomUUID(), UUID.randomUUID(), "ana", "hola", LocalDateTime.now(),
                null, "Ana"), 1L);
        dispatcher.dispatchNotifications(List.of());

        verifyNoInteractions(devices, jdbc);
        org.mockito.Mockito.verify(off, org.mockito.Mockito.never()).send(any(), any());
    }

    @Test
    void systemMessagesAreIgnoredBeforeAnyQuery() {
        PushSender on = mock(PushSender.class);
        when(on.isEnabled()).thenReturn(true);
        when(on.channel()).thenReturn(PushChannel.WEB_PUSH);
        PushDeviceRepository devices = mock(PushDeviceRepository.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PushDispatcher dispatcher = new PushDispatcher(devices, List.of(on), new PushContentFactory(), new PushThrottle(),
                mock(BlockService.class), mock(AppPresence.class), jdbc, new SimpleMeterRegistry(), mock(PendingCounter.class));

        dispatcher.dispatchChatMessage(new MessageDto(UUID.randomUUID(), UUID.randomUUID(), null, "x", LocalDateTime.now(),
                MessageType.SYSTEM, java.util.Map.of()), null);

        verifyNoInteractions(devices, jdbc);
    }

    private static PushDevice device(long userId, String token) {
        PushDevice device = mock(PushDevice.class);
        when(device.getUserId()).thenReturn(userId);
        when(device.getChannel()).thenReturn(PushChannel.WEB_PUSH);
        when(device.getToken()).thenReturn(token);
        return device;
    }

    private static Delivery delivery(long userId) {
        return new Delivery(userId, new NotificationDto(UUID.randomUUID(), NotificationType.COMMUNITY_JOIN_APPROVED, null, null,
                java.util.Map.of(), 1, List.of(), null, Instant.now()));
    }

    /** T49b: one count per recipient even with several devices (or when it could not be counted), all before sending. */
    @Test
    void theBadgesAreCountedOncePerRecipient_beforeTheFirstSend_andACountThatFailedIsNotRepeated() {
        PushSender sender = mock(PushSender.class);
        when(sender.isEnabled()).thenReturn(true);
        when(sender.channel()).thenReturn(PushChannel.WEB_PUSH);
        when(sender.deliver(any(), any())).thenReturn(PushSender.Outcome.of(PushSender.Result.DELIVERED));
        PushDeviceRepository devices = mock(PushDeviceRepository.class);
        List<PushDevice> all = List.of(device(7, "a"), device(7, "b"), device(8, "c"));
        when(devices.findEligibleByUserIds(any(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(all);
        AppPresence presence = mock(AppPresence.class);
        PendingCounter pending = mock(PendingCounter.class);
        when(pending.forUser(7L)).thenReturn(null); // could not be counted
        when(pending.forUser(8L)).thenReturn(3);
        PushDispatcher dispatcher = new PushDispatcher(devices, List.of(sender), new PushContentFactory(), new PushThrottle(),
                mock(BlockService.class), presence, mock(JdbcTemplate.class), new SimpleMeterRegistry(), pending);

        dispatcher.dispatchNotifications(List.of(delivery(7), delivery(8)));

        verify(pending, times(1)).forUser(7L);
        verify(pending, times(1)).forUser(8L);
        InOrder order = inOrder(pending, sender);
        order.verify(pending).forUser(7L);
        order.verify(pending).forUser(8L);
        order.verify(sender, times(3)).deliver(any(), any());
        ArgumentCaptor<PushMessage> sent = ArgumentCaptor.forClass(PushMessage.class);
        ArgumentCaptor<PushTarget> targets = ArgumentCaptor.forClass(PushTarget.class);
        verify(sender, times(3)).deliver(targets.capture(), sent.capture());
        for (int i = 0; i < 3; i++) {
            Integer expected = targets.getAllValues().get(i).token().equals("c") ? 3 : null;
            org.assertj.core.api.Assertions.assertThat(sent.getAllValues().get(i).badge()).isEqualTo(expected);
        }
    }

    // ---- T49c: what the operator can see ----

    private static double count(SimpleMeterRegistry meters, String name, String... tags) {
        io.micrometer.core.instrument.Counter c = meters.find(name).tags(tags).counter();
        return c == null ? 0 : c.count();
    }

    @Test
    void everyDeliveryCountsWithItsStatusAndPushService_andNeverWithAnEndpoint() {
        PushSender sender = mock(PushSender.class);
        when(sender.isEnabled()).thenReturn(true);
        when(sender.channel()).thenReturn(PushChannel.WEB_PUSH);
        when(sender.deliver(any(), any()))
                .thenReturn(new PushSender.Outcome(PushSender.Result.DELIVERED, 201, "push.apple.com", null))
                .thenReturn(new PushSender.Outcome(PushSender.Result.FAILED, 403, "push.apple.com", "BadJwtToken"))
                .thenReturn(new PushSender.Outcome(PushSender.Result.GONE, 410, "fcm.googleapis.com", null));
        PushDeviceRepository devices = mock(PushDeviceRepository.class);
        List<PushDevice> all = List.of(device(7, "a"), device(7, "b"), device(7, "c"));
        when(devices.findEligibleByUserIds(any(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(all);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        PushDispatcher dispatcher = new PushDispatcher(devices, List.of(sender), new PushContentFactory(), new PushThrottle(),
                mock(BlockService.class), mock(AppPresence.class), mock(JdbcTemplate.class), meters, mock(PendingCounter.class));

        dispatcher.dispatchNotifications(List.of(delivery(7)));

        org.assertj.core.api.Assertions.assertThat(count(meters, "asaltamontes.push.sent", "status", "201", "host", "push.apple.com")).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(count(meters, "asaltamontes.push.failed", "status", "403", "host", "push.apple.com")).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(count(meters, "asaltamontes.push.devices.removed", "status", "410", "host", "fcm.googleapis.com")).isEqualTo(1);
    }

    @Test
    void aSuppressedPushIsCountedWithItsReason_soItIsNotTakenForAFailure() {
        PushSender sender = mock(PushSender.class);
        when(sender.isEnabled()).thenReturn(true);
        when(sender.channel()).thenReturn(PushChannel.WEB_PUSH);
        PushDeviceRepository devices = mock(PushDeviceRepository.class);
        List<PushDevice> one = List.of(device(7, "a"));
        when(devices.findEligibleByUserIds(any(), org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.anyInt())).thenReturn(one);
        AppPresence presence = mock(AppPresence.class);
        when(presence.isVisible(7L)).thenReturn(true);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        PushDispatcher dispatcher = new PushDispatcher(devices, List.of(sender), new PushContentFactory(), new PushThrottle(),
                mock(BlockService.class), presence, mock(JdbcTemplate.class), meters, mock(PendingCounter.class));

        dispatcher.dispatchNotifications(List.of(delivery(7), delivery(8))); // 7 is looking at the app, 8 has no device

        org.assertj.core.api.Assertions.assertThat(count(meters, "asaltamontes.push.skipped", "reason", "presence")).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(count(meters, "asaltamontes.push.skipped", "reason", "no_devices")).isEqualTo(1);
        verify(sender, org.mockito.Mockito.never()).deliver(any(), any());
    }

    @Test
    void withoutASender_theSkipIsCountedAsDisabled() {
        PushSender off = mock(PushSender.class);
        when(off.isEnabled()).thenReturn(false);
        when(off.channel()).thenReturn(PushChannel.WEB_PUSH);
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        PushDispatcher dispatcher = new PushDispatcher(mock(PushDeviceRepository.class), List.of(off), new PushContentFactory(),
                new PushThrottle(), mock(BlockService.class), mock(AppPresence.class), mock(JdbcTemplate.class), meters,
                mock(PendingCounter.class));

        dispatcher.dispatchNotifications(List.of(delivery(7)));

        org.assertj.core.api.Assertions.assertThat(count(meters, "asaltamontes.push.skipped", "reason", "disabled")).isEqualTo(1);
    }
}
