package io.github.yagogefaell.asaltamontes.message.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.NotNull;

/** Body of PUT /api/conversations/{id}/mute (T55c, D-049). */
public record MuteChatDto(@NotNull Duration duration) {

    public enum Duration {
        @JsonProperty("8h") EIGHT_HOURS,
        @JsonProperty("1w") ONE_WEEK,
        @JsonProperty("forever") FOREVER
    }
}
