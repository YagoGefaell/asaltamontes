package io.github.yagogefaell.asaltamontes.auth.domain;

/** What a one-time account token is for. RESET_PASSWORD and CHANGE_EMAIL are used from T24b (CHANGE_EMAIL carries the new address as payload). */
public enum AccountTokenPurpose {
    VERIFY_EMAIL,
    RESET_PASSWORD,
    CHANGE_EMAIL,
    /** One-use nonce of the Google re-authentication that confirms an account deletion (T24e). */
    GOOGLE_REAUTH
}
