package io.github.yagogefaell.asaltamontes.auth.dto;

/**
 * Only the OAuth code. An account is never created here (BUG-112): a new email gets a pending sign-up back and
 * finishes it in {@code POST /auth/google/complete}, where the invitation and the terms are asked for.
 */
public record GoogleLoginRequest(String code) {
}
