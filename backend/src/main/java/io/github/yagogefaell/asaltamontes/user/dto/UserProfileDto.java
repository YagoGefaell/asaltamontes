package io.github.yagogefaell.asaltamontes.user.dto;


public record UserProfileDto(
    String username,
    Boolean isVerified,

    String fullName,
    String bio,
    String city,
    String profilePictureUrl,

    Boolean isPublicProfile,
    Boolean isFollowing,
    // True when the requester asked to follow this private profile and waits for approval (T23a)
    Boolean isFollowRequested,
    // False for a private profile she does not follow: no lists, events, communities or posts (D-025)
    Boolean canViewContent,
    // True when the requester has blocked this user (so the client offers "Desbloquear")
    Boolean isBlockedByMe,

    // T90 (D-072): her followers and following are hers alone (UserSelfDto), never here. In public, how many events she
    // went to (confirmed, D-063)
    Long attendedCount,
    // True for herself and her friends (they follow each other, D-059): they may open which events those were
    Boolean canViewAttended
) {}
