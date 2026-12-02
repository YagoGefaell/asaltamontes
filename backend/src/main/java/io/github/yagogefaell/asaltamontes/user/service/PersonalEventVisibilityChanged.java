package io.github.yagogefaell.asaltamontes.user.service;

import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;

/** She changed who sees her personal events (T94, D-075): her future ones follow, in the same transaction. */
public record PersonalEventVisibilityChanged(Long userId, EventVisibility visibility) {}
