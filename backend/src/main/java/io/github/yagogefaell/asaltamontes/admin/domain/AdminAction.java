package io.github.yagogefaell.asaltamontes.admin.domain;

/** What a row of the audit log records (T23c). */
public enum AdminAction {
    REPORT_DISMISSED,
    CONTENT_REMOVED,
    USER_SUSPENDED,
    USER_UNSUSPENDED,
    /** T24c: the user asked to delete her account (actor = herself). */
    ACCOUNT_DELETION_REQUESTED,
    /** T24c: she logged in during the grace period and kept the account (actor = herself). */
    ACCOUNT_RECOVERED,
    /** T24c: the purge job anonymised the account (no actor). */
    ACCOUNT_PURGED
}
