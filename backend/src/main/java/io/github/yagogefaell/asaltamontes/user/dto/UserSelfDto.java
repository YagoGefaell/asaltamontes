package io.github.yagogefaell.asaltamontes.user.dto;

import java.time.LocalDate;

public record UserSelfDto(
    String username,
    String email,
    /** PERSON or STAFF (T45a): the front shows only the administration panel to a STAFF account. */
    String accountType,
    /**
     * T119: USER, MODERATOR or ADMIN, the role the backend authorizes with (read from the database on every request).
     * Only in her own profile: the front uses it to show the moderation rows instead of probing /api/admin.
     */
    String role,
    Boolean isVerified,
    /** T77: her account carries the ✓ (set only by the administration). Not the email: that is {@code isVerified}. */
    boolean verified,
    /** False for Google-only accounts: they confirm sensitive actions with Google instead of a password. */
    Boolean hasPassword,

    String fullName,
    String bio,
    String city,
    String profilePictureUrl,

    LocalDate birthDate,
    String phoneNumber,
    Boolean isPublicProfile,
    String dmPolicy,

    Long followersCount,
    Long followingCount,
    /** T90 (D-072): how many events she went to (confirmed, D-063), the number the others see too. */
    Long attendedCount,
    /** T59a: her zone for «Próximas cerca de ti»; null when she has not set one. Only in her own profile. */
    HomeZoneDto homeZone,
    /** T94 (D-075): who sees her personal events, PUBLIC or FRIENDS. Only in her own profile. */
    String eventVisibility,
    /** T131a (D-084): the interface language she chose ("es", "en"); null while she has not chosen one. Only in her own profile. */
    String locale
) {}
