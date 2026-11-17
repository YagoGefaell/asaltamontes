package io.github.yagogefaell.asaltamontes.user.repository;

/**
 * JPQL fragment for «active account»: not pending deletion, not purged and not suspended right now (BUG-88).
 * Use it in the public listings (search, members, followers, attendees...) by closing and reopening the text block
 * ({@code AND [text block end] + ActiveAccount.U + [text block start]}), with the account aliased {@code u}.
 * The constant is padded with spaces because text blocks strip trailing whitespace.
 * (Spring Data does not evaluate {@code T(...)} SpEL inside {@code @Query}.)
 * Same rule as {@code UserAccount#isDeactivated()} plus {@code UserAccount#isSuspended()}.
 */
public final class ActiveAccount {

    public static final String U = " u.deletionRequestedAt IS NULL AND u.deletedAt IS NULL "
            + "AND u.accountType <> io.github.yagogefaell.asaltamontes.user.domain.UserAccountType.STAFF "
            + "AND u.suspendedPermanently = false AND (u.suspendedUntil IS NULL OR u.suspendedUntil <= CURRENT_TIMESTAMP) ";

    private ActiveAccount() {
    }
}
