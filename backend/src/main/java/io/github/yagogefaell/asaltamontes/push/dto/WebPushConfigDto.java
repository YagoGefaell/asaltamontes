package io.github.yagogefaell.asaltamontes.push.dto;

/**
 * What the browser needs to subscribe to Web Push (T42c). {@code publicKey} is the public half of the VAPID pair
 * (public by design: it goes to every browser that subscribes) and is {@code null} when the server has no keys; then
 * {@code enabled} is false and the client does not offer notifications.
 */
public record WebPushConfigDto(boolean enabled, String publicKey) {
}
