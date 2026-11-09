package io.github.yagogefaell.asaltamontes.auth.dto;

/**
 * Answer of {@code POST /auth/google} for an email without account: what Google proved, to pre-fill the sign-up form,
 * and the signed token that the completion needs. {@code signupRequired} is always true; it is how the front tells it
 * apart from a login ({@code accessToken}).
 */
public record GoogleSignupPending(boolean signupRequired, String signupToken, String email, String fullName, String suggestedUsername) {

    public GoogleSignupPending(String signupToken, String email, String fullName, String suggestedUsername) {
        this(true, signupToken, email, fullName, suggestedUsername);
    }
}
