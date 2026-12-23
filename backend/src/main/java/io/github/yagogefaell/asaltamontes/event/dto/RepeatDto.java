package io.github.yagogefaell.asaltamontes.event.dto;

import java.time.LocalDate;

import io.github.yagogefaell.asaltamontes.event.domain.SeriesFrequency;
import jakarta.validation.constraints.NotNull;

/**
 * T80a (D-065): the new event repeats, on the same day of the week and local time as its start. {@code endsOn}: last day
 * an occurrence may fall on (optional).
 */
public record RepeatDto(
    @NotNull(message = "{validation.repeat.frequency.required}")
    SeriesFrequency frequency,

    LocalDate endsOn
) {}
