package io.github.yagogefaell.asaltamontes.push.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * What every push leaves behind for whoever operates the server (T49c): one log line and the metrics, with no personal
 * data (never the endpoint, keys, payload or user). {@code service} is one of the known push-service domains, so the
 * metric tags stay bounded.
 */
public class PushTelemetry {

    private static final Logger log = LoggerFactory.getLogger(PushTelemetry.class);

    /** Why a push that could have been sent was not (a silent suppression looks the same as a failure otherwise). */
    public enum Skip {
        PRESENCE, PREFS, THROTTLE, NO_DEVICES, DISABLED;

        String tag() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final MeterRegistry meters;

    public PushTelemetry(MeterRegistry meters) {
        this.meters = meters;
    }

    /** {@code type} is {@code chat}, {@code notification} or {@code test}. */
    public void delivery(PushChannel channel, PushSender.Outcome outcome, String type) {
        String service = outcome.service() == null ? "none" : outcome.service();
        String status = String.valueOf(outcome.status());
        String reason = outcome.reason();
        if (outcome.result() == PushSender.Result.DELIVERED) {
            log.info("Web Push result={} status={} host={} type={}", outcome.result(), status, service, type);
        } else if (reason == null) {
            log.warn("Web Push result={} status={} host={} type={}", outcome.result(), status, service, type);
        } else {
            log.warn("Web Push result={} status={} host={} type={} reason={}", outcome.result(), status, service, type, reason);
        }
        String ch = channel.name();
        switch (outcome.result()) {
            case DELIVERED -> meters.counter("asaltamontes.push.sent", "channel", ch, "status", status, "host", service).increment();
            case GONE -> meters.counter("asaltamontes.push.devices.removed", "channel", ch, "status", status, "host", service).increment();
            case FAILED -> meters.counter("asaltamontes.push.failed", "channel", ch, "status", status, "host", service).increment();
        }
    }

    public void skipped(Skip reason, int count) {
        if (count > 0) {
            meters.counter("asaltamontes.push.skipped", "reason", reason.tag()).increment(count);
        }
    }
}
