package io.github.yagogefaell.asaltamontes.community.service;

import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;

/** Its owner changed who sees the events of the community (T94, D-075): the future ones follow, in the same transaction. */
public record CommunityEventVisibilityChanged(Long communityId, EventVisibility visibility) {}
