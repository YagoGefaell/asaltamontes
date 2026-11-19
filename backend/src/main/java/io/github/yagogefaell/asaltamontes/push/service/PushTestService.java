package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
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

    static final PushMessage TEST_MESSAGE = new PushMessage("Aviso de prueba",
            "Si ves esto, los avisos funcionan en este dispositivo.", "/settings/notifications", "push-test",
            "notification", "TEST", Urgency.HIGH, Duration.ofMinutes(2));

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

    public PushTestResultDto send(Long userId, UUID devicePublicId) {
        PushDevice device = devices.findByPublicIdAndUserId(devicePublicId, userId)
                .orElseThrow(() -> new NotFoundException("Dispositivo no encontrado"));
        PushSender sender = senders.get(device.getChannel());
        if (sender == null) {
            return new PushTestResultDto("FAILED", 0, "SENDER_OFF", device.getChannel() == PushChannel.WEB_PUSH
                    ? "El servidor no tiene los avisos configurados. Avisa a quien administra la app."
                    : "Este tipo de dispositivo todavía no recibe avisos.");
        }
        if (!slots.tryAcquire()) {
            throw new io.github.yagogefaell.asaltamontes.common.exceptions.TooManyRequestsException(
                    "Hay muchas pruebas en curso. Vuelve a probar en unos segundos", 5);
        }
        PushSender.Outcome outcome;
        try {
            outcome = sender.deliver(new PushTarget(device.getChannel(), device.getToken(), device.getP256dh(), device.getAuth()),
                    TEST_MESSAGE);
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
        return new PushTestResultDto(outcome.result().name(), outcome.status(), outcome.reason(), describe(outcome));
    }

    static String describe(PushSender.Outcome outcome) {
        int status = outcome.status();
        return switch (outcome.result()) {
            case DELIVERED -> "El servicio de avisos ha aceptado el aviso. Debería aparecer en unos segundos; si no, revisa los "
                    + "ajustes de notificaciones del móvil.";
            case GONE -> "El servicio de avisos dice que este dispositivo ya no existe. Lo hemos quitado: vuelve a activar los avisos.";
            case FAILED -> status == 401 || status == 403
                    ? "El servicio de avisos ha rechazado la identidad del servidor (HTTP " + status + "). Avisa a quien administra la app."
                    : status > 0
                            ? "El servicio de avisos ha rechazado el aviso (HTTP " + status + "). Inténtalo más tarde."
                            : "TIMEOUT".equals(outcome.reason()) ? "El servicio de avisos ha tardado demasiado en responder. Inténtalo más tarde."
                            : "TLS".equals(outcome.reason()) ? "No se ha podido establecer una conexión segura con el servicio de avisos."
                            : "No se ha podido contactar con el servicio de avisos. Inténtalo más tarde.";
        };
    }
}
