package io.github.yagogefaell.asaltamontes.auth.dto;

import jakarta.validation.constraints.Size;

/**
 * {@code inviteCode} is only read when the email has no account yet and registration is INVITE_ONLY (T25a);
 * {@code acceptedTermsVersion} likewise: an existing account logs in without accepting anything (T25c).
 */
public record GoogleLoginRequest(String code, @Size(max = 64) String inviteCode, @Size(max = 32) String acceptedTermsVersion) {

    public GoogleLoginRequest(String code) {
        this(code, null, null);
    }

    public GoogleLoginRequest(String code, String inviteCode) {
        this(code, inviteCode, null);
    }
}
