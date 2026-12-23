package io.github.yagogefaell.asaltamontes.push.controller;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.RateLimitProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.RateLimiter;
import io.github.yagogefaell.asaltamontes.push.dto.PushDeviceDto;
import io.github.yagogefaell.asaltamontes.push.dto.RegisterPushDeviceRequest;
import io.github.yagogefaell.asaltamontes.push.dto.UnregisterPushDeviceRequest;
import io.github.yagogefaell.asaltamontes.push.dto.PushTestResultDto;
import io.github.yagogefaell.asaltamontes.push.service.PushDeviceService;
import io.github.yagogefaell.asaltamontes.push.service.PushTestService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** The caller's own push devices (T42a): nobody can list, move or remove anyone else's. */
@RestController
@RequestMapping("/api/push/devices")
@RequiredArgsConstructor
public class PushDeviceController {

    private static final Duration PERIOD = Duration.ofMinutes(1);

    private final PushDeviceService service;
    private final PushTestService testService;
    private final RateLimiter rateLimiter;
    private final RateLimitProperties rateLimitProperties;

    @GetMapping
    public List<PushDeviceDto> list(@AuthenticationPrincipal UserAccount currentUser) {
        return service.list(currentUser.getId());
    }

    @PostMapping
    public ResponseEntity<PushDeviceDto> register(@AuthenticationPrincipal UserAccount currentUser,
                                                  @Valid @RequestBody RegisterPushDeviceRequest request) {
        limit(currentUser);
        PushDeviceService.Registration registration = service.register(currentUser.getId(), request);
        return ResponseEntity.status(registration.created() ? HttpStatus.CREATED : HttpStatus.OK).body(registration.device());
    }

    /** T49c: a fixed test notice to one of her own devices, with the real outcome. 404 if the device is not hers. */
    @PostMapping("/{publicId}/test")
    public PushTestResultDto test(@AuthenticationPrincipal UserAccount currentUser, @PathVariable UUID publicId,
            HttpServletRequest request) {
        if (rateLimitProperties.isEnabled()) {
            long retryAfter = rateLimiter.tryAcquire("push-test:user:" + currentUser.getId(),
                    rateLimitProperties.getPushTestsPerMinute(), PERIOD);
            if (retryAfter > 0) {
                throw new TooManyRequestsException(MessageKey.of("push.test.rateLimit", String.valueOf(retryAfter)), retryAfter);
            }
        }
        return testService.send(currentUser.getId(), publicId, ServerMessages.locale(request));
    }

    @DeleteMapping("/{publicId}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal UserAccount currentUser, @PathVariable UUID publicId) {
        service.remove(currentUser.getId(), publicId);
        return ResponseEntity.noContent().build();
    }

    /** POST, not DELETE: the token is a secret and stays out of the URL (and of the access logs). */
    @PostMapping("/unregister")
    public ResponseEntity<Void> unregister(@AuthenticationPrincipal UserAccount currentUser,
                                           @Valid @RequestBody UnregisterPushDeviceRequest request) {
        limit(currentUser);
        service.removeByToken(currentUser.getId(), request);
        return ResponseEntity.noContent().build();
    }

    // Per user, not per IP: behind the proxy every request shares one address
    private void limit(UserAccount user) {
        if (rateLimitProperties.isEnabled()) {
            long retryAfter = rateLimiter.tryAcquire("push-devices:user:" + user.getId(),
                    rateLimitProperties.getPushDevicesPerMinute(), PERIOD);
            if (retryAfter > 0) {
                throw new TooManyRequestsException(MessageKey.of("error.rateLimit", String.valueOf(retryAfter)), retryAfter);
            }
        }
    }
}
