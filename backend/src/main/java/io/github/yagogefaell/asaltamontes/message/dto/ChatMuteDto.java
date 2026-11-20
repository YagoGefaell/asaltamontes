package io.github.yagogefaell.asaltamontes.message.dto;

import java.time.Instant;

/**
 * Whether a chat is muted for the caller (T55c). Today muting is on or off (D-049), so a mute is always {@code forever}
 * and {@code mutedUntil} null; the column keeps an end date in case durations come back.
 */
public record ChatMuteDto(boolean muted, boolean forever, Instant mutedUntil) {

    /** Stored for "forever": far enough to never be reached, and a plain timestamp for every query. */
    public static final Instant FOREVER = Instant.parse("9999-12-31T00:00:00Z");

    public static ChatMuteDto of(Instant mutedUntil, Instant now) {
        if (mutedUntil == null || !mutedUntil.isAfter(now)) {
            return new ChatMuteDto(false, false, null);
        }
        boolean forever = !mutedUntil.isBefore(FOREVER);
        return new ChatMuteDto(true, forever, forever ? null : mutedUntil);
    }
}
