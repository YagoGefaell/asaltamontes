package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.RateLimitProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.RateLimiter;
import io.github.yagogefaell.asaltamontes.push.controller.PushDeviceController;
import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushPlatform;
import io.github.yagogefaell.asaltamontes.push.dto.PushDeviceDto;
import io.github.yagogefaell.asaltamontes.push.dto.RegisterPushDeviceRequest;
import io.github.yagogefaell.asaltamontes.push.service.PushDeviceService;
import io.github.yagogefaell.asaltamontes.push.service.PushTestService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T42a: registering devices has its own per-user limit. A plain unit test (real {@link RateLimiter}, mocked service):
 * a Spring context per extra property set would add one more connection pool to the shared test database.
 */
class PushDeviceControllerTest {

    /** T49c: every test notice is a real call to the push service, so it has its own strict per-user limit. */
    @Test
    void theTestNoticeIsLimitedToThreePerMinute_perUser() {
        RateLimitProperties properties = new RateLimitProperties();
        PushTestService testService = mock(PushTestService.class);
        UUID device = UUID.randomUUID();
        when(testService.send(any(), any(), any())).thenReturn(new io.github.yagogefaell.asaltamontes.push.dto.PushTestResultDto("DELIVERED", 201, null, "ok"));
        PushDeviceController controller = new PushDeviceController(mock(PushDeviceService.class), testService, new RateLimiter(), properties);
        UserAccount me = new UserAccount();
        me.setId(1L);
        UserAccount other = new UserAccount();
        other.setId(2L);

        for (int i = 0; i < 3; i++) {
            assertThat(controller.test(me, device, null).result()).isEqualTo("DELIVERED");
        }
        assertThatThrownBy(() -> controller.test(me, device, null)).isInstanceOf(TooManyRequestsException.class);
        assertThat(controller.test(other, device, null).result()).isEqualTo("DELIVERED");
    }

    @Test
    void overTheLimit_is429_perUser() {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setPushDevicesPerMinute(2);
        PushDeviceService service = mock(PushDeviceService.class);
        PushDeviceDto dto = new PushDeviceDto(UUID.randomUUID(), PushChannel.EXPO, PushPlatform.IOS, null, Instant.now(), Instant.now());
        when(service.register(any(), any())).thenReturn(new PushDeviceService.Registration(dto, true));
        PushDeviceController controller = new PushDeviceController(service, mock(PushTestService.class), new RateLimiter(), properties);
        RegisterPushDeviceRequest request = new RegisterPushDeviceRequest(PushChannel.EXPO, "ExponentPushToken[abcdefghij]", null, null, PushPlatform.IOS, null);

        UserAccount me = new UserAccount();
        me.setId(1L);
        UserAccount other = new UserAccount();
        other.setId(2L);

        assertThat(controller.register(me, request).getStatusCode().value()).isEqualTo(201);
        assertThat(controller.register(me, request).getStatusCode().value()).isEqualTo(201);
        assertThatThrownBy(() -> controller.register(me, request))
                .isInstanceOf(TooManyRequestsException.class)
                .satisfies(e -> assertThat(((TooManyRequestsException) e).getRetryAfterSeconds()).isPositive());
        assertThat(controller.register(other, request).getStatusCode().value()).isEqualTo(201);
    }
}
