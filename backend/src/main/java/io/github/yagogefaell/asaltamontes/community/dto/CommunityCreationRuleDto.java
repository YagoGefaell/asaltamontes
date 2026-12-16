package io.github.yagogefaell.asaltamontes.community.dto;

/**
 * T83a (D-064.1): whether she can create a community now and, if not, what is missing, so the «Crear comunidad» screen
 * explains it instead of failing at the end of the form.
 *
 * @param allowed         she can create one now
 * @param daysLeft        days until her account is old enough (0 when it is)
 * @param attendedMissing events she still has to confirm she went to (0 when none)
 * @param reason          the sentence to show her, e.g. «Podrás crear una comunidad dentro de 9 días»; null when allowed
 */
public record CommunityCreationRuleDto(boolean allowed, int daysLeft, int attendedMissing, String reason) {}
