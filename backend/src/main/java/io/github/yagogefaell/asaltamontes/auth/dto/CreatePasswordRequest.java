package io.github.yagogefaell.asaltamontes.auth.dto;

import static io.github.yagogefaell.asaltamontes.user.validation.UserFieldRules.*;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** T24g: the new password of a Google-only account and the code of the Google re-authentication that proves it is her. */
public record CreatePasswordRequest(
    @NotBlank(message = "{validation.password.required}")
    @Size(min = PASSWORD_MIN, max = PASSWORD_MAX, message = PASSWORD_SIZE_MESSAGE)
    String password,

    String confirmPassword,

    @Size(max = 2048) String googleCode
) {
    /** Never in logs or error reports (D-043). */
    @Override
    public String toString() {
        return "CreatePasswordRequest[password=***, confirmPassword=***, googleCode=***]";
    }
}
