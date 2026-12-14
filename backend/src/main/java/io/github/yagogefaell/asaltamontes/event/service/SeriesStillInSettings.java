package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * T80c (D-065.4b, «valores en la configuración»): when a member of a series is asked «¿Sigues en la serie?».
 * {@code occurrences}: how many in a row she was going to without confirming she went. {@code settle}: how long after
 * each one is over before it counts, so she has time to answer «¿Fuiste?». {@code answerWindow}: how long she has to
 * answer before she leaves the ones to come.
 */
@Component
public class SeriesStillInSettings {

    private final int occurrences;
    private final Duration settle;
    private final Duration answerWindow;

    public SeriesStillInSettings(
            @Value("${asaltamontes.events.series.still-in.occurrences:3}") int occurrences,
            @Value("${asaltamontes.events.series.still-in.settle:P2D}") Duration settle,
            @Value("${asaltamontes.events.series.still-in.answer-window:P7D}") Duration answerWindow) {
        if (occurrences < 1 || settle.isNegative() || answerWindow.isNegative() || answerWindow.isZero()) {
            throw new IllegalStateException("asaltamontes.events.series.still-in: invalid values");
        }
        this.occurrences = occurrences;
        this.settle = settle;
        this.answerWindow = answerWindow;
    }

    public int occurrences() {
        return occurrences;
    }

    public Duration settle() {
        return settle;
    }

    public Duration answerWindow() {
        return answerWindow;
    }
}
