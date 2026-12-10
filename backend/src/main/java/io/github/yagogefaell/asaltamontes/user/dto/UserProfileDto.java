package io.github.yagogefaell.asaltamontes.user.dto;


public record UserProfileDto(
    String username,
    // Email confirmed (T24a). Not the ✓: that is {@code verified}
    Boolean isVerified,
    // T77 (D-070): the account carries the ✓ of a verified account, set only by the administration
    boolean verified,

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

    // Public even in a private profile (D-079)
    Long followersCount,
    Long followingCount,
    // T90 (D-072.2): how many events she went to (confirmed, D-063), for everybody. Not shown yet: it waits for the
    // scrollable profile (D-079)
    Long attendedCount,
    // True for herself and her friends (they follow each other, D-059): they may open which events those were
    Boolean canViewAttended
) {}
