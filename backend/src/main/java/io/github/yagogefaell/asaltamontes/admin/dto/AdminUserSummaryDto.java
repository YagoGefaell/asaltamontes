package io.github.yagogefaell.asaltamontes.admin.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One row of the administration user list (T46b). Deliberately has no email: that is only in the detail, whose every
 * read is audited. Users are exposed by username (D-021).
 */
public record AdminUserSummaryDto(
        String username,
        String fullName,
        String avatarUrl,
        String role,
        String status,
        LocalDateTime createdAt,
        LocalDate lastActiveOn,
        long communities,
        long eventsOrganized) {
}
