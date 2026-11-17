package io.github.yagogefaell.asaltamontes.user.repository;

/**
 * The one definition, for native SQL, of an "active account": not suspended (permanently or until a future instant),
 * not in the grace period of a deletion and not purged (T24c). Every recommendation query uses it (T32) so that two
 * lists never disagree on who is visible. The query must bind {@code :now}.
 */
public final class ActiveAccountSql {

    private ActiveAccountSql() {}

    /** Condition true when the account in {@code alias} (a row of {@code users}) is active. */
    public static String isActive(String alias) {
        return "(" + alias + ".account_type <> 'STAFF' AND NOT " + alias + ".suspended_permanently"
                + " AND (" + alias + ".suspended_until IS NULL OR " + alias + ".suspended_until <= :now)"
                + " AND " + alias + ".deletion_requested_at IS NULL AND " + alias + ".deleted_at IS NULL)";
    }
}
