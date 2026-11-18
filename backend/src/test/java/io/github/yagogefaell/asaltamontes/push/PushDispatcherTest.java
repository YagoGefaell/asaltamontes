package io.github.yagogefaell.asaltamontes.push;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.message.domain.MessageType;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.push.service.AppPresence;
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
                null, "Ana"));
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
                MessageType.SYSTEM, java.util.Map.of()));

        verifyNoInteractions(devices, jdbc);
    }
}
