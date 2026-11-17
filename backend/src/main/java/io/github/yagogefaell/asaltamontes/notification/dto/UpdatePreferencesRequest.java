package io.github.yagogefaell.asaltamontes.notification.dto;

import java.util.Map;

/** Only what is present changes (D-020); the values are required booleans. At least one of the three must come. */
public record UpdatePreferencesRequest(Map<String, Boolean> types, Boolean chatMessages, Boolean pushPreview) {
}
