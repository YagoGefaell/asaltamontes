package io.github.yagogefaell.asaltamontes.user.dto;

/**
 * A user in a list (search, followers, following, recommendations). {@code isFollowing}: the viewer follows her (null
 * for the viewer herself). {@code isFollowRequested}: the viewer asked to follow her private profile and is waiting
 * (BUG-102). {@code isPrivate}: following her needs her approval, so the button says «Solicitar». {@code verified}: the
 * account carries the ✓ (T77).
 */
public record UserSearchDto (
    String username,
    String fullName,
    String profilePictureUrl,
    Boolean isFollowing,
    boolean isFollowRequested,
    boolean isPrivate,
    boolean verified
) {
    /** Without the request state (nothing pending, public profile). */
    public UserSearchDto(String username, String fullName, String profilePictureUrl, Boolean isFollowing) {
        this(username, fullName, profilePictureUrl, isFollowing, false, false, false);
    }
}
