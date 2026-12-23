package io.github.yagogefaell.asaltamontes.auth.dto;

import static io.github.yagogefaell.asaltamontes.user.validation.UserFieldRules.*;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
    @NotBlank(message = "{validation.fullName.required}")
    @Size(min = FULL_NAME_MIN, max = FULL_NAME_MAX, message = FULL_NAME_SIZE_MESSAGE)
    @Pattern(regexp = FULL_NAME_PATTERN, message = FULL_NAME_PATTERN_MESSAGE)
    String fullName,

    @NotBlank(message = "{validation.username.required}")
    @Size(min = USERNAME_MIN, max = USERNAME_MAX, message = USERNAME_SIZE_MESSAGE)
    @Pattern(regexp = USERNAME_PATTERN, message = USERNAME_PATTERN_MESSAGE)
    String username,

    @NotBlank(message = "{validation.email.required}")
    @Size(max = EMAIL_MAX, message = "{validation.email.size}")
    @Pattern(regexp = EMAIL_PATTERN, message = EMAIL_PATTERN_MESSAGE)
    String email,

    @NotBlank(message = "{validation.password.required}")
    @Size(min = PASSWORD_MIN, max = PASSWORD_MAX, message = PASSWORD_SIZE_MESSAGE)
    String password,

    String confirmPassword,

    /** Required when registration is INVITE_ONLY (T25a); the check and its neutral error live in InviteService. */
    @Size(max = 64, message = "{auth.invite.invalid}")
    String inviteCode,

    /** Version of the terms she ticked (T25c); must be the one in force (checked in LegalService). */
    @Size(max = 32, message = "{validation.terms.version}")
    String acceptedTermsVersion
) {
    public RegisterRequest(String fullName, String username, String email, String password, String confirmPassword) {
        this(fullName, username, email, password, confirmPassword, null, null);
    }

    public RegisterRequest(String fullName, String username, String email, String password, String confirmPassword, String inviteCode) {
        this(fullName, username, email, password, confirmPassword, inviteCode, null);
    }
}
