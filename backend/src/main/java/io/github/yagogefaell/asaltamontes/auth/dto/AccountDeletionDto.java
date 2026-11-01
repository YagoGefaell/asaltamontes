package io.github.yagogefaell.asaltamontes.auth.dto;

import java.time.Instant;

/** When the account will be deleted for good if she does not log in before. */
public record AccountDeletionDto(Instant scheduledFor) {}
