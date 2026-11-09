package io.github.yagogefaell.asaltamontes.auth.dto;

/** Either the tokens of an existing account that logged in, or a pending sign-up for a new email (exactly one is set). */
public record GoogleLoginResult(TokenPairs tokens, GoogleSignupPending pending) {

    public static GoogleLoginResult loggedIn(TokenPairs tokens) {
        return new GoogleLoginResult(tokens, null);
    }

    public static GoogleLoginResult signupRequired(GoogleSignupPending pending) {
        return new GoogleLoginResult(null, pending);
    }
}
