package io.github.yagogefaell.asaltamontes.notification.dto;

import java.util.Map;

/**
 * Every type with its switch, plus the push settings (T42d): {@code chatMessages} (push for new chat messages) and
 * {@code pushPreview} (the lock screen shows the start of the message).
 */
public record NotificationPreferencesDto(Map<String, Boolean> types, boolean chatMessages, boolean pushPreview) {
}
