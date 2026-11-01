package io.github.yagogefaell.asaltamontes.user.dto;

import java.time.LocalDate;

public record UserSelfDto(
    String username,
    String email,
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
