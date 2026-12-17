package io.github.yagogefaell.asaltamontes.community.dto;

import java.util.List;

/**
 * T76 (D-061): the «Capitanas» screen of the panel. {@code ownerRuleMet}: its owner is the association's account or a
 * coordinator designated from the panel (D-061.3); only meaningful for a verified community.
 */
public record AdminCommunityCaptainsDto(
    String slug,
    String name,
    boolean verified,
    boolean ownerRuleMet,
    List<AdminCaptainDto> captains
) {}
