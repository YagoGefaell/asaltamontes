package io.github.yagogefaell.asaltamontes.auth.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import io.github.yagogefaell.asaltamontes.auth.domain.RefreshSession;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleLoginResult;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleSignupCompleteRequest;
import io.github.yagogefaell.asaltamontes.auth.dto.GoogleSignupPending;
import io.github.yagogefaell.asaltamontes.auth.dto.RegisterRequest;
import io.github.yagogefaell.asaltamontes.auth.invite.InviteService;
import io.github.yagogefaell.asaltamontes.auth.dto.TokenPairs;
import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidGoogleSignupException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidTokenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidUsernameOrPasswordException;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleAuthService;
import io.github.yagogefaell.asaltamontes.infrastructure.google.GoogleTokenVerifier;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtProperties;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtUtil;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.validation.UserFieldRules;
import io.github.yagogefaell.asaltamontes.user.service.UserService;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserService userService;
    private final AuthenticationManager authenticationManager;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final GoogleAuthService googleAuthService;
    private final JwtUtil jwtUtil;
    private final JwtProperties jwtProperties;
    private final RefreshSessionRepository refreshSessionRepository;
    private final PushDeviceRepository pushDeviceRepository;
    private final AccountDeletionService accountDeletionService;
    private final InviteService inviteService;
    private final EmailVerificationService emailVerificationService;
    private final TransactionTemplate transactionTemplate;

    public TokenPairs login(String username, String password) {
        try {
            var authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, password)
            );
            
            UserAccount user = (UserAccount) authentication.getPrincipal();
            // Logging in during the grace period of a deletion recovers the account (T24c); too late or purged: like a wrong password
            if (!accountDeletionService.recoverIfPending(user)) {
                throw new InvalidUsernameOrPasswordException();
            }
            return generateTokens(user);

        } catch (Exception e) {
            throw new InvalidUsernameOrPasswordException();
        }
    }

    /**
     * An existing account logs in as always. A new email creates nothing here (BUG-112): Google only proved the email,
     * so she gets a signed, short-lived token plus what Google knows about her, and finishes the sign-up in
     * {@link #completeGoogleSignup} with the normal form (invitation, terms, username).
     */
    public GoogleLoginResult googleLogin(String code) {
        // The HTTP calls to Google run outside any transaction so a slow Google never holds a pooled connection (BUG-91)
        String tokenId = googleAuthService.exchangeCodeForIdToken(code);

        var payload = googleTokenVerifier.verify(tokenId);

        if (!Boolean.TRUE.equals(payload.getEmailVerified())) {
            throw new InvalidTokenException(MessageKey.of("auth.google.emailNotVerified"));
        }

        // One transaction only to find the account (+ recover a deleted one) and issue the tokens; nothing is ever created here
        return transactionTemplate.execute(status -> {
            UserAccount user = userService.findByEmail(payload.getEmail()).orElse(null);
            if (user == null) {
                return GoogleLoginResult.signupRequired(pendingSignup(payload));
            }
            if (user.isSuspended() || !accountDeletionService.recoverIfPending(user)) {
                throw new InvalidTokenException(MessageKey.of("auth.login.failed"));
            }
            // BUG-083: an unverified account with a password may be someone else's pre-registration of her address
            emailVerificationService.claimWithGoogle(user);
            return GoogleLoginResult.loggedIn(generateTokens(user));
        });
    }

    private GoogleSignupPending pendingSignup(GoogleIdToken.Payload payload) {
        String name = (String) payload.get("name");
        String givenName = (String) payload.get("given_name");
        String token = jwtUtil.generateGoogleSignupToken(payload.getSubject(), payload.getEmail(), (String) payload.get("picture"));
        return new GoogleSignupPending(token, payload.getEmail(), suggestedFullName(name),
                userService.suggestUsername(givenName != null ? givenName : name));
    }

    /** Google names can carry digits or emojis that the full-name rules reject: offer only the valid part, she edits it. */
    static String suggestedFullName(String name) {
        if (name == null) {
            return "";
        }
        String cleaned = name.replaceAll("[^\\p{L} '\\-]", "").replaceAll("^[^\\p{L}]+", "").strip();
        cleaned = cleaned.length() > UserFieldRules.FULL_NAME_MAX ? cleaned.substring(0, UserFieldRules.FULL_NAME_MAX).strip() : cleaned;
        return cleaned.length() < UserFieldRules.FULL_NAME_MIN ? "" : cleaned;
    }

    /**
     * The only place where an account of Google is created (BUG-112). Same rules as the normal sign-up: the invitation
     * is redeemed first and in the same transaction (a failure rolls its use back), then the terms and the username are
     * checked. The email comes from the token, which expires and, once the account exists, finds it taken: it cannot
     * be used twice.
     */
    public TokenPairs completeGoogleSignup(GoogleSignupCompleteRequest request) {
        Claims claims = verifyGoogleSignupToken(request.signupToken());
        String email = claims.get("email", String.class);
        String picture = claims.get("picture", String.class);

        return transactionTemplate.execute(status -> {
            // Serialise per email, then look again: a double click may have just created it (no double redeem)
            if (userService.lockAndFindByEmail(email).isPresent()) {
                throw new ConflictException(MessageKey.of("auth.google.emailTaken"));
            }
            Long inviteId = inviteService.redeemIfRequired(request.inviteCode());
            UserAccount user = userService.createGoogleUser(email, request.username(), request.fullName(), picture,
                    request.acceptedTermsVersion());
            inviteService.recordRedemption(inviteId, user.getId());
            return generateTokens(user);
        });
    }

    private Claims verifyGoogleSignupToken(String token) {
        try {
            Claims claims = jwtUtil.extractAllClaims(token); // signature and expiry
            if (!jwtUtil.isType(claims, JwtUtil.GOOGLE_SIGNUP_TYPE) || claims.get("email", String.class) == null) {
                throw new InvalidGoogleSignupException();
            }
            return claims;
        } catch (Exception e) {
            throw new InvalidGoogleSignupException();
        }
    }

    public String refreshAccessToken(String refreshToken) {

        Claims claims = validateToken(refreshToken);

        if (!jwtUtil.isType(claims, JwtUtil.REFRESH_TYPE) || claims.getId() == null) {
            throw new InvalidTokenException(MessageKey.of("auth.token.invalid"));
        }

        // The session row disappears with the user (ON DELETE CASCADE), so this also covers deleted accounts
        boolean sessionActive = refreshSessionRepository.findById(claims.getId())
                .map(RefreshSession::isActive)
                .orElse(false);
        if (!sessionActive) {
            throw new InvalidTokenException(MessageKey.of("auth.session.expired"));
        }

        Long id = jwtUtil.extractId(claims);

        // A suspended account cannot get new access tokens; her sessions are also revoked when she is suspended
        UserAccount account = userService.loadUserById(id);
        if (account.isSuspended() || account.isDeactivated()) {
            throw new InvalidTokenException(MessageKey.of("auth.session.expired"));
        }

        return jwtUtil.generateAccessToken(id);
    }

    public UserAccount verifyAccessToken(String accessToken) {

        Claims claims = validateToken(accessToken);

        if (!jwtUtil.isType(claims, JwtUtil.ACCESS_TYPE)) {
            throw new InvalidTokenException(MessageKey.of("auth.token.invalid"));
        }

        Long id = jwtUtil.extractId(claims);

        UserAccount user = loadUserById(id);
        if (user.isSuspended() || user.isDeactivated()) {
            throw new InvalidTokenException(MessageKey.of("auth.token.invalid"));
        }
        return user;
    }

    private Claims validateToken(String token) {

        if (token == null || token.isBlank()) {
            throw new InvalidTokenException(MessageKey.of("auth.token.missing"));
        }

        try {
            Claims claims = jwtUtil.extractAllClaims(token);

            if (jwtUtil.isExpired(claims)) {
                throw new InvalidTokenException(MessageKey.of("auth.token.expired"));
            }

            return claims;

        } catch (Exception e) {
            throw new InvalidTokenException(MessageKey.of("auth.token.invalid"));
        }
    }

    @Transactional
    public UserAccount register(RegisterRequest request) {
        // T25a: take the use of the code first, in this same transaction. If the account is not created (taken
        // username, invalid fields...) the exception rolls the use back, and an invalid code never shows validation errors.
        Long inviteId = inviteService.redeemIfRequired(request.inviteCode());
        UserAccount user = userService.registerUserWithProfile(
                request.fullName(),
                request.username(),
                request.email(),
                request.password(),
                request.confirmPassword(),
                request.acceptedTermsVersion()
        );
        inviteService.recordRedemption(inviteId, user.getId());
        return user;
    }

    public TokenPairs generateTokens(UserAccount user) {
        String jti = UUID.randomUUID().toString();
        String accessToken = jwtUtil.generateAccessToken(user.getId());
        String refreshToken = jwtUtil.generateRefreshToken(user.getId(), jti);

        refreshSessionRepository.save(new RefreshSession(
                jti,
                user,
                LocalDateTime.now().plus(Duration.ofMillis(jwtProperties.getRefreshExpiration()))
        ));

        return new TokenPairs(accessToken, refreshToken);
    }

    /** Revokes the session of this refresh token. Invalid or missing tokens are ignored: logout always succeeds. */
    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }

        try {
            Claims claims = jwtUtil.extractAllClaims(refreshToken);
            if (jwtUtil.isType(claims, JwtUtil.REFRESH_TYPE) && claims.getId() != null) {
                refreshSessionRepository.revoke(claims.getId(), LocalDateTime.now());
            }
        } catch (Exception e) {
            // Expired or tampered token: there is nothing to revoke
        }
    }

    /** Also drops her push devices (T42b): closing every session must stop the pushes to every phone she used. */
    @Transactional
    public void revokeAllSessions(Long userId) {
        refreshSessionRepository.revokeAllByUserId(userId, LocalDateTime.now());
        pushDeviceRepository.deleteAllOf(userId);
    }

    public UserAccount loadUserById(Long id) {
        return userService.loadUserById(id);
    }
}
