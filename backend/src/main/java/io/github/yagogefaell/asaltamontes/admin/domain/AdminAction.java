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
    ACCOUNT_PURGED,
    /** T33: an admin approved the request for the community seal. */
    COMMUNITY_VERIFIED,
    COMMUNITY_VERIFY_REJECTED,
    /** T33: an admin took the seal away by hand. */
    COMMUNITY_UNVERIFIED,
    /** T33: the seal was lost because the name or the owner changed (actor = who made the change). */
    COMMUNITY_UNVERIFIED_AUTO,
    /** T25a: an admin created an invitation code (target = the code's public id; the code itself is never logged). */
    INVITE_CREATED,
    INVITE_REVOKED,
    /** T46b: an admin opened the detail of a user (email included). Target = that user; nothing else is stored. */
    ADMIN_VIEW_USER,
    /** T75 (D-077): an admin renamed a community; the seal stays (note = old → new name). */
    COMMUNITY_RENAMED,
    /** T66: an admin merged a community into another (target = the one kept; note = what moved). */
    COMMUNITY_MERGED,
    /** T77 (D-070): an admin gave the ✓ to an account (target = that user). */
    USER_VERIFIED,
    /** T77: an admin took the ✓ away from an account. */
    USER_UNVERIFIED,
    /** T76 (D-061): an admin designated a coordinator of a verified community (target = the community, target user = her; note = role before → after). */
    COORDINATOR_DESIGNATED,
    /** T76: an admin turned a captain of a verified community back into a plain member. */
    COORDINATOR_REMOVED,
    /** T76 (D-061.3): an admin gave the ownership of a verified community to someone (target user = the new owner); the seal stays. */
    COMMUNITY_OWNER_CHANGED,
    /** T69c (V-6, D-052.13): an admin marked a post as «Duplica una quedada» (target = the post). */
    POST_DUPLICATE_MARKED,
    /** T69c: an admin took that mark away. */
    POST_DUPLICATE_UNMARKED
}
