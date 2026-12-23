package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushDevice;
import io.github.yagogefaell.asaltamontes.push.dto.PushTestResultDto;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage.Urgency;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * The test notice (T49c): a fixed push to one device of the caller that skips presence and preferences (she asked for it
 * by pressing a button) and answers with what the push service really said, so "it does not arrive" can be told apart
 * from "the server cannot send" and "the push service refuses". Only the caller's own device: anything else is a 404.
 * Not a transaction: the call to the push service must not hold a database connection.
 */
@Service
public class PushTestService {

    private static final Logger log = LoggerFactory.getLogger(PushTestService.class);

    /** In Spanish; {@link #testMessage(Locale)} in her language (T131c). */
    static final PushMessage TEST_MESSAGE = testMessage(ServerMessages.DEFAULT);

    private final PushDeviceRepository devices;
    private final Map<PushChannel, PushSender> senders = new EnumMap<>(PushChannel.class);
    private final PushTelemetry telemetry;
    /** At most this many test notices in flight in the whole app: each holds a thread for up to the transport timeout. */
    static final int MAX_CONCURRENT = 4;
    private final java.util.concurrent.Semaphore slots = new java.util.concurrent.Semaphore(MAX_CONCURRENT);

    public PushTestService(PushDeviceRepository devices, List<PushSender> pushSenders, MeterRegistry meters) {
        this.devices = devices;
        this.telemetry = new PushTelemetry(meters);
        pushSenders.stream().filter(PushSender::isEnabled).forEach(s -> senders.put(s.channel(), s));
    }

    static PushMessage testMessage(Locale locale) {
        return new PushMessage(ServerMessages.get(locale, "push.test.title"), ServerMessages.get(locale, "push.test.body"),
                "/settings/notifications", "push-test", "notification", "TEST", Urgency.HIGH, Duration.ofMinutes(2));
    }

    public PushTestResultDto send(Long userId, UUID devicePublicId) {
        return send(userId, devicePublicId, ServerMessages.DEFAULT);
    }

    /** The notice and the answer in {@code locale}: the language of the app she pressed the button in. */
    public PushTestResultDto send(Long userId, UUID devicePublicId, Locale locale) {
        PushDevice device = devices.findByPublicIdAndUserId(devicePublicId, userId)
                .orElseThrow(() -> new NotFoundException(MessageKey.of("push.device.notFound")));
        PushSender sender = senders.get(device.getChannel());
        if (sender == null) {
            return new PushTestResultDto("FAILED", 0, "SENDER_OFF", ServerMessages.get(locale,
                    device.getChannel() == PushChannel.WEB_PUSH ? "push.test.senderOff" : "push.test.unsupportedDevice"));
        }
        if (!slots.tryAcquire()) {
            throw new io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException(
                    MessageKey.of("push.test.busy"), 5);
        }
        PushSender.Outcome outcome;
        try {
            outcome = sender.deliver(new PushTarget(device.getChannel(), device.getToken(), device.getP256dh(), device.getAuth()),
                    testMessage(locale));
        } catch (RuntimeException e) {
            log.warn("Push test failed ({})", e.getClass().getSimpleName());
            outcome = PushSender.Outcome.of(PushSender.Result.FAILED);
        } finally {
            slots.release();
        }
        telemetry.delivery(device.getChannel(), outcome, "test");
        if (outcome.result() == PushSender.Result.GONE) {
            log.info("Web Push: device removed after HTTP {} from the push service (test notice)", outcome.status());
            devices.deleteGone(device.getId(), device.getToken());
        }
        return new PushTestResultDto(outcome.result().name(), outcome.status(), outcome.reason(), describe(outcome, locale));
    }

    static String describe(PushSender.Outcome outcome) {
        return describe(outcome, ServerMessages.DEFAULT);
    }

    static String describe(PushSender.Outcome outcome, Locale locale) {
        int status = outcome.status();
        String key = switch (outcome.result()) {
            case DELIVERED -> "push.test.delivered";
            case GONE -> "push.test.gone";
            case FAILED -> status == 401 || status == 403
                    ? "push.test.identityRejected"
                    : status > 0
                            ? "push.test.rejected"
                            : "TIMEOUT".equals(outcome.reason()) ? "push.test.timeout"
                            : "TLS".equals(outcome.reason()) ? "push.test.tls"
                            : "push.test.unreachable";
        };
        // Only the two with the HTTP status take an argument: a text without one is not run through MessageFormat
        return status > 0 && outcome.result() == PushSender.Result.FAILED
                ? ServerMessages.get(locale, key, String.valueOf(status))
                : ServerMessages.get(locale, key);
    }
}
