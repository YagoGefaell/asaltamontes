package io.github.yagogefaell.asaltamontes.feedback.dto;

import io.github.yagogefaell.asaltamontes.feedback.domain.FeedbackCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** {@code pageUrl} is the path the user was on; the query and the fragment are dropped on the server. */
public record CreateFeedbackDto(
        @NotNull(message = "{validation.feedback.category.required}") FeedbackCategory category,
        @NotBlank(message = "{feedback.text.required}") @Size(max = 2000, message = "{validation.size2000}") String message,
        @Size(max = 500) String pageUrl) {
}
