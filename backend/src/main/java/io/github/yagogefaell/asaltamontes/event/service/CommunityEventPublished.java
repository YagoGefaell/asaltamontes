package io.github.yagogefaell.asaltamontes.event.service;

/**
 * T59d (V-3): an event signed by its community was published (created published, or a draft published). The members
 * are told; {@code actorId} is who published it (left out, and blocks apply).
 */
public record CommunityEventPublished(Long eventId, Long actorId, Long communityId, String communitySlug, String communityName) {}
