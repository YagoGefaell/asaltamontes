package io.github.yagogefaell.asaltamontes.auth.invite;

/** Who can create an account (T25a): only with an invitation code, or anyone. Existing accounts are never affected. */
public enum RegistrationMode {
    INVITE_ONLY, OPEN
}
