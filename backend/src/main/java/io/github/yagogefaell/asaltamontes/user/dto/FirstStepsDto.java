package io.github.yagogefaell.asaltamontes.user.dto;

/**
 * The «Primeros pasos» card (T86a, T101, D-069): whether it shows and which of its 5 steps she has already done.
 * Each step is worked out from what she did, never ticked by hand.
 *
 * @param visible   only for a new user (no event yet, or an account younger than 30 days) who has not closed it; with
 *                  the 5 steps done too, so she sees it complete once before the client closes it (T101)
 * @param photo     she has a profile photo (uploaded, or copied from Google at sign-up)
 * @param bio       she has a bio that is not blank
 * @param zone      she has a zone (T59a)
 * @param community she is in a community
 * @param event     she has signed up to an event (going or on the waitlist), organised ones included
 */
public record FirstStepsDto(boolean visible, boolean photo, boolean bio, boolean zone, boolean community, boolean event) {}
