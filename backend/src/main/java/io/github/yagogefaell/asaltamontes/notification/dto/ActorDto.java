package io.github.yagogefaell.asaltamontes.notification.dto;

/**
 * {@code followedByMe}: whether the recipient of the notification already follows the actor; {@code followRequestedByMe}:
 * she asked to follow the actor's private profile and is waiting; {@code privateProfile}: following needs approval
 * (BUG-102, the «Seguir también» button).
 */
public record ActorDto(String username, String fullName, String profilePictureUrl, boolean followedByMe,
                       boolean followRequestedByMe, boolean privateProfile) {
}
