package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException;
import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushDevice;
import io.github.yagogefaell.asaltamontes.push.dto.PushTestResultDto;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.push.service.PushSender;
import io.github.yagogefaell.asaltamontes.push.service.PushTestService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** T49c: the app-wide cap on test notices in flight, and the generic codes the client sees. */
class PushTestServiceTest {

    private static PushDeviceRepository repositoryWithADevice() {
        PushDevice device = mock(PushDevice.class);
        when(device.getChannel()).thenReturn(PushChannel.WEB_PUSH);
        when(device.getToken()).thenReturn("https://fcm.googleapis.com/fcm/send/x");
        PushDeviceRepository devices = mock(PushDeviceRepository.class);
        when(devices.findByPublicIdAndUserId(any(), any())).thenReturn(Optional.of(device));
        return devices;
    }

    private static PushSender enabledSender() {
        PushSender sender = mock(PushSender.class);
        when(sender.isEnabled()).thenReturn(true);
        when(sender.channel()).thenReturn(PushChannel.WEB_PUSH);
        return sender;
    }

    @Test
    void atMostFourTestsRunAtOnce_theFifthGetsAFriendly429_andTheSlotsComeBack() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(4);
        PushSender sender = enabledSender();
        when(sender.deliver(any(), any())).thenAnswer(inv -> {
            started.countDown();
            release.await(10, TimeUnit.SECONDS);
            return PushSender.Outcome.of(PushSender.Result.DELIVERED);
        });
        PushTestService service = new PushTestService(repositoryWithADevice(), List.of(sender), new SimpleMeterRegistry());
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            for (int i = 0; i < 4; i++) {
                pool.submit(() -> service.send(1L, UUID.randomUUID()));
            }
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> service.send(1L, UUID.randomUUID())).isInstanceOf(TooManyRequestsException.class);

            release.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
            assertThat(service.send(1L, UUID.randomUUID()).result()).isEqualTo("DELIVERED");
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void aSenderThatThrowsGivesAGenericAnswer_andFreesItsSlot() {
        PushSender sender = enabledSender();
        when(sender.deliver(any(), any())).thenThrow(new IllegalStateException("internal detail"));
        PushTestService service = new PushTestService(repositoryWithADevice(), List.of(sender), new SimpleMeterRegistry());

        for (int i = 0; i < 6; i++) {
            PushTestResultDto result = service.send(1L, UUID.randomUUID());
            assertThat(result.result()).isEqualTo("FAILED");
            assertThat(result.toString()).doesNotContain("internal detail").doesNotContain("IllegalState");
        }
    }

    @Test
    void withoutASender_theCodeIsSenderOff() {
        PushTestService service = new PushTestService(repositoryWithADevice(), List.of(), new SimpleMeterRegistry());

        assertThat(service.send(1L, UUID.randomUUID()).reason()).isEqualTo("SENDER_OFF");
    }
}
