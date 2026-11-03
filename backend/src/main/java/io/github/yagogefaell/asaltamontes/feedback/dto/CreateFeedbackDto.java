package io.github.yagogefaell.asaltamontes.feedback.dto;

import io.github.yagogefaell.asaltamontes.feedback.domain.FeedbackCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** {@code pageUrl} is the path the user was on; the query and the fragment are dropped on the server. */
public record CreateFeedbackDto(
        @NotNull(message = "Elige una categoría") FeedbackCategory category,
        @NotBlank(message = "Cuéntanos algo") @Size(max = 2000, message = "Máximo 2000 caracteres") String message,
        @Size(max = 500) String pageUrl) {
}
