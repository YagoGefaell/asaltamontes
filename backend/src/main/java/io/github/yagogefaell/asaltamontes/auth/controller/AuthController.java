package io.github.yagogefaell.asaltamontes.auth.controller;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.auth.dto.ForgotPasswordRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleLoginRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleLoginResult;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleSignupCompleteRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.ResetPasswordRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.LoginRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.RegisterRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.TokenPairs;
import io.github.yagogefaell.asaltamontes.auth.dto.VerifyEmailRequest;
import io.github.yagogefaell.asaltamontes.auth.invite.InviteService;
import io.github.yagogefaell.asaltamontes.auth.service.AuthService;
import io.github.yagogefaell.asaltamontes.auth.service.EmailChangeService;
import io.github.yagogefaell.asaltamontes.auth.service.EmailVerificationService;
import io.github.yagogefaell.asaltamontes.auth.service.PasswordResetService;
import io.github.yagogefaell.asaltamontes.common.cookies.CookieProperties;
import io.github.yagogefaell.asaltamontes.common.cookies.CookieUtil;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final CookieProperties cookieProperties;
    private final EmailVerificationService verificationService;
    private final PasswordResetService passwordResetService;
    private final EmailChangeService emailChangeService;
    private final InviteService inviteService;

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        TokenPairs tokens = authService.login(request.username(), request.password());

        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, CookieUtil.refreshToken(tokens.refreshToken(), cookieProperties).toString())
            .body(Map.of("accessToken", tokens.accessToken()));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = "refreshToken", required = false) String refreshToken) {
        authService.logout(refreshToken);

        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, CookieUtil.clear("refreshToken", "/", cookieProperties).toString())
            .build();
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@CookieValue(name = "refreshToken", required = false) String refreshToken) {
        String newAccessToken = authService.refreshAccessToken(refreshToken);
        
        return ResponseEntity.ok(Map.of("accessToken", newAccessToken));
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody RegisterRequest request) {

        UserAccount user = authService.register(request);

        TokenPairs tokens = authService.generateTokens(user);
        verificationService.sendVerificationEmail(user);

        return ResponseEntity.status(HttpStatus.CREATED)
            .header(HttpHeaders.SET_COOKIE, CookieUtil.refreshToken(tokens.refreshToken(), cookieProperties).toString())
            .body(Map.of("accessToken", tokens.accessToken()));
    }

    /** Public: lets the front show the invitation field or not (T25a). Only the mode, nothing else. */
    @GetMapping("/registration-mode")
    public Map<String, String> registrationMode() {
        return Map.of("mode", inviteService.mode().name());
    }

    /** The link of the verification email. Public: the token is the proof, and the user may open it in another browser. */
    @PostMapping("/verify-email")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        verificationService.verify(request.token());
        return ResponseEntity.noContent().build();
    }

    /** "I forgot my password". Always 202, whether or not the address has an account (no enumeration). */
    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.requestReset(request.email());
        return ResponseEntity.accepted().build();
    }

    /** The link of the reset email: sets the new password and closes every session. */
    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.reset(request.token(), request.password(), request.confirmPassword());
        return ResponseEntity.noContent().build();
    }

    /** The link sent to the new address of an email change. Public like verify-email: the token is the proof. */
    @PostMapping("/confirm-email-change")
    public ResponseEntity<Void> confirmEmailChange(@Valid @RequestBody VerifyEmailRequest request) {
        emailChangeService.confirm(request.token());
        return ResponseEntity.noContent().build();
    }

    /**
     * An existing account logs in (200 + tokens). A new email creates nothing: 200 with {@code signupRequired=true},
     * the data Google gave and a signup token for {@code /auth/google/complete} (BUG-112).
     */
    @PostMapping("/google")
    public ResponseEntity<?> googleLogin(@Valid @RequestBody GoogleLoginRequest request) {
        GoogleLoginResult result = authService.googleLogin(request.code());
        if (result.pending() != null) {
            return ResponseEntity.ok(result.pending());
        }

        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, CookieUtil.refreshToken(result.tokens().refreshToken(), cookieProperties).toString())
            .body(Map.of("accessToken", result.tokens().accessToken()));
    }

    /** Last step of the first Google sign-up: invitation, terms and username go through the same rules as /auth/register. */
    @PostMapping("/google/complete")
    public ResponseEntity<?> completeGoogleSignup(@Valid @RequestBody GoogleSignupCompleteRequest request) {
        TokenPairs tokens = authService.completeGoogleSignup(request);

        return ResponseEntity.status(HttpStatus.CREATED)
            .header(HttpHeaders.SET_COOKIE, CookieUtil.refreshToken(tokens.refreshToken(), cookieProperties).toString())
            .body(Map.of("accessToken", tokens.accessToken()));
    }
}
