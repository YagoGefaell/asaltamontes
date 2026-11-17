package io.github.yagogefaell.asaltamontes.user.dto;

import java.time.LocalDate;

public record UserSelfDto(
    String username,
    String email,
    /** PERSON or STAFF (T45a): the front shows only the administration panel to a STAFF account. */
    String accountType,
    Boolean isVerified,
    /** False for Google-only accounts: they confirm sensitive actions with Google instead of a password. */
    Boolean hasPassword,

    String fullName,
    String bio,
    String city,
    String profilePictureUrl,
    String runningLevel,

    LocalDate birthDate,
    String phoneNumber,
    Boolean isPublicProfile,
    String dmPolicy,

    Long followersCount,
    Long followingCount
) {}
