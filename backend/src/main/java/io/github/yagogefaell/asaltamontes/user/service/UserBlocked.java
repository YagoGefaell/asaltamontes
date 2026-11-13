package io.github.yagogefaell.asaltamontes.user.service;

/** One user blocked another (BUG-130). Published inside the blocking transaction. Internal ids: never leaves the backend. */
public record UserBlocked(Long blockerId, Long blockedId) {}
