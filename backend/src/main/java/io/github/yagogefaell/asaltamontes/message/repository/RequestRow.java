package io.github.yagogefaell.asaltamontes.message.repository;

import java.time.LocalDateTime;

import io.github.yagogefaell.asaltamontes.message.domain.RequestState;

/** T130a: one side of a private chat, read fresh from the database (both null = an ordinary chat). */
public record RequestRow(RequestState state, LocalDateTime at) {
}
