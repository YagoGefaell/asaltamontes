package io.github.yagogefaell.asaltamontes.push.dto;

/**
 * The real outcome of a test notice (T49c): {@code result} is DELIVERED, GONE or FAILED, {@code status} the HTTP status of
 * the push service (0 when it did not answer), {@code reason} its short reason when it gave one, and {@code message} a
 * sentence in Spanish for the user.
 */
public record PushTestResultDto(String result, int status, String reason, String message) {
}
