package io.github.yagogefaell.asaltamontes.user.service;

/**
 * An account stopped being active (BUG-193): suspended, or she asked to be deleted (T24c). Published inside that
 * transaction, only by the request that changed the row. Internal id: never leaves the backend.
 */
public record AccountDeactivated(Long userId) {}
