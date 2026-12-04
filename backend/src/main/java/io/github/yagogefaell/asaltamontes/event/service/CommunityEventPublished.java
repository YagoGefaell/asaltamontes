package io.github.yagogefaell.asaltamontes.event.service;

/**
 * T59d (V-3): a captain published an event of her community (created published, or a draft published; T75: signed or
 * not). The members are told; {@code actorId} is who published it (left out, and blocks apply). {@code hosted}: signed by
 * the community, so the notice speaks as the community; otherwise as her.
 */
public record CommunityEventPublished(Long eventId, Long actorId, Long communityId, String communitySlug, String communityName,
                                      boolean hosted) {}
