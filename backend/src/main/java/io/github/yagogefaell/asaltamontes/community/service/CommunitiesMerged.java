package io.github.yagogefaell.asaltamontes.community.service;

import java.util.List;

/**
 * T66: an admin merged a community into another. Its members who are now in the kept one are told «X ahora es Y».
 * Internal ids; the slug and the name are those of the kept community after the merge.
 */
public record CommunitiesMerged(String communitySlug, String communityName, String fromName, List<Long> recipientIds) {
}
