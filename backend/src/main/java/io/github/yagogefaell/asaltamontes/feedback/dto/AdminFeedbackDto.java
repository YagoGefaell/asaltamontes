package io.github.yagogefaell.asaltamontes.feedback.dto;

import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.feedback.domain.FeedbackCategory;
import io.github.yagogefaell.asaltamontes.feedback.domain.FeedbackStatus;

/** What the moderation sees; {@code author} is the username, null if the account is gone. */
public record AdminFeedbackDto(UUID id, FeedbackCategory category, String message, String pageUrl, String userAgent,
                               FeedbackStatus status, Instant createdAt, String author) {
}
