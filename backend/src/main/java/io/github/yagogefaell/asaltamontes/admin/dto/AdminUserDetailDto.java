package io.github.yagogefaell.asaltamontes.admin.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Detail of a user for the administration panel (T46b): the list row plus the email and what moderation needs.
 * Never: password hash, tokens, IPs, birth date, location, messages or content. Reading it is audited.
 */
public record AdminUserDetailDto(
        String username,
        String fullName,
        String avatarUrl,
        String role,
        String status,
        LocalDateTime createdAt,
        LocalDate lastActiveOn,
        long communities,
        long eventsOrganized,
        String email,
        boolean emailVerified,
        /** T77: the account carries the ✓ (set from this panel only). */
        boolean verified,
        /** PASSWORD or GOOGLE (an account with no password was created with Google). No provider ids. */
        String signInMethod,
        long followers,
        long following,
        Reports reports,
        List<SuspensionEntry> suspensions) {

    /** Reports received. The queue itself is the existing reports tab. */
    public record Reports(long total, long open) {
    }

    /** One suspension or reactivation from the audit log, most recent first. */
    public record SuspensionEntry(String action, Instant at, String note) {
    }
}
