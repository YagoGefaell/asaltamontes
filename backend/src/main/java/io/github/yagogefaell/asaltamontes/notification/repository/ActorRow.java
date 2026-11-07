package io.github.yagogefaell.asaltamontes.notification.repository;

/** An actor of a grouped notification, as the query returns it. {@code id} is internal. */
public record ActorRow(Long id, String username, String fullName, String picture, boolean privateProfile) {
}
