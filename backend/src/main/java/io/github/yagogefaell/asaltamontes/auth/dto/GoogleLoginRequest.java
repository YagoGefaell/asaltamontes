package io.github.yagogefaell.asaltamontes.auth.dto;

import jakarta.validation.constraints.Size;

/** {@code inviteCode} is only read when the email has no account yet and registration is INVITE_ONLY (T25a). */
public record GoogleLoginRequest(String code, @Size(max = 64) String inviteCode) {

    public GoogleLoginRequest(String code) {
        this(code, null);
    }
}
