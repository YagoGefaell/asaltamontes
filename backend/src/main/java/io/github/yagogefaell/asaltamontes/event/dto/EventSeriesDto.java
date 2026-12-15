package io.github.yagogefaell.asaltamontes.event.dto;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.event.domain.SeriesFrequency;

/**
 * The series of an occurrence (T80a, D-065), for «Se repite cada martes» and «Apuntarme a todas». {@code dayOfWeek} and
 * {@code time} are local to {@code timezone}. {@code active} false: cancelled or ended, no more occurrences. {@code member}:
 * she joined the whole series. {@code edited}: this occurrence was changed by hand, so an edit of the series skips it.
 * {@code stillInAsked} (T80c): she is asked «¿Sigues en la serie?» and has not answered yet.
 */
public record EventSeriesDto(
    UUID id,
    SeriesFrequency frequency,
    DayOfWeek dayOfWeek,
    LocalTime time,
    String timezone,
    LocalDate endsOn,
    boolean active,
    boolean member,
    boolean edited,
    boolean stillInAsked
) {}
