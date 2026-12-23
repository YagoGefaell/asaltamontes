package io.github.yagogefaell.asaltamontes.admin.staff;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.yagogefaell.asaltamontes.auth.repository.RefreshSessionRepository;
import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountType;
import io.github.yagogefaell.asaltamontes.user.domain.UserProfile;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;
import io.github.yagogefaell.asaltamontes.user.validation.UserFieldRules;
import lombok.RequiredArgsConstructor;

/**
 * Creates and keeps the hidden STAFF account (T45a, D-041). It lives in {@code admin/} because the account exists only
 * to serve the panel; the login itself is the normal one of {@code AuthService} (D-012: nothing of the auth is replaced).
 * Idempotent and safe with several replicas: a creation that loses the race against another instance falls back to
 * "it already exists". The password is never logged or put in an exception.
 */
@Service
@RequiredArgsConstructor
public class StaffAccountService {

    private static final Logger log = LoggerFactory.getLogger(StaffAccountService.class);

    public static final int PASSWORD_MIN = 16;
    /** BCrypt only uses the first 72 bytes: more would give a false sense of strength. */
    public static final int PASSWORD_MAX_BYTES = 72;
    public static final String EMAIL_DOMAIN = "staff.invalid";
    public static final String DISPLAY_NAME = "Administración";

    public enum Outcome { CREATED, PASSWORD_UPDATED, UNCHANGED }

    private final UserAccountRepository users;
    private final UserProfileRepository profiles;
    private final RefreshSessionRepository refreshSessions;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate tx;

    /** @throws StaffAccountConfigurationException if the values are not acceptable or the username belongs to a person */
    public Outcome ensure(String username, String password) {
        validate(username, password);

        Outcome outcome = createOrReconcile(username, password);
        retireOtherStaffAccounts(username);
        return outcome;
    }

    /**
     * Like {@link #ensure} but never suspends other STAFF accounts: for the demo seed (T121), which must not touch the
     * account a server configures. The caller checks first that there is no other active one.
     */
    public Outcome ensureLeavingOthers(String username, String password) {
        validate(username, password);
        return createOrReconcile(username, password);
    }

    private Outcome createOrReconcile(String username, String password) {
        Optional<UserAccount> existing = users.findByUsernameIgnoreCase(username);
        if (existing.isEmpty()) {
            try {
                tx.executeWithoutResult(status -> create(username, password));
                log.info("STAFF administration account '{}' created", username);
                return Outcome.CREATED;
            } catch (DataIntegrityViolationException e) {
                // Another instance created it at the same time (unique username or email)
                existing = users.findByUsernameIgnoreCase(username);
                if (existing.isEmpty()) {
                    throw e;
                }
            }
        }
        return reconcile(existing.get(), password);
    }

    /**
     * One STAFF account per deployment: if the username changed, the old account (and its old password, maybe leaked)
     * is suspended and loses its sessions, so it cannot be left behind as a second administrator.
     */
    private void retireOtherStaffAccounts(String currentUsername) {
        Long keepId = users.findByUsernameIgnoreCase(currentUsername).orElseThrow().getId();
        tx.executeWithoutResult(status -> {
            for (UserAccount old : users.findActiveStaffExcept(keepId)) {
                old.setSuspendedPermanently(true);
                users.save(old);
                refreshSessions.revokeAllByUserId(old.getId(), LocalDateTime.now());
                log.info("Previous STAFF administration account '{}' suspended: the configured username is now '{}'",
                        old.getUsername(), currentUsername);
            }
        });
    }

    private void validate(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new StaffAccountConfigurationException(
                    "STAFF_ADMIN_USERNAME y STAFF_ADMIN_PASSWORD deben definirse las dos o ninguna");
        }
        if (username.length() < UserFieldRules.USERNAME_MIN || username.length() > UserFieldRules.USERNAME_MAX
                || !username.matches(UserFieldRules.USERNAME_PATTERN)) {
            throw new StaffAccountConfigurationException("STAFF_ADMIN_USERNAME no es un nombre de usuario válido: "
                    + ServerMessages.spanish(UserFieldRules.USERNAME_SIZE_KEY) + "; "
                    + ServerMessages.spanish(UserFieldRules.USERNAME_PATTERN_KEY));
        }
        if (password.length() < PASSWORD_MIN) {
            throw new StaffAccountConfigurationException(
                    "STAFF_ADMIN_PASSWORD debe tener al menos " + PASSWORD_MIN + " caracteres");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
            throw new StaffAccountConfigurationException(
                    "STAFF_ADMIN_PASSWORD no puede superar los " + PASSWORD_MAX_BYTES + " bytes");
        }
    }

    private void create(String username, String password) {
        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setEmail(username.toLowerCase() + "@" + EMAIL_DOMAIN);
        account.setPasswordHash(passwordEncoder.encode(password));
        account.setRole(UserAccountRole.ADMIN);
        account.setAccountType(UserAccountType.STAFF);
        account.setIsVerified(true);
        account = users.save(account);

        UserProfile profile = new UserProfile();
        profile.setUser(account);
        profile.setFullName(DISPLAY_NAME);
        profile.setIsPublicProfile(false);
        profiles.save(profile);
    }

    private Outcome reconcile(UserAccount account, String password) {
        if (!account.isStaff()) {
            throw new StaffAccountConfigurationException("El usuario '" + account.getUsername()
                    + "' ya es una cuenta de persona; elige otro nombre en STAFF_ADMIN_USERNAME");
        }
        if (account.getPassword() != null && passwordEncoder.matches(password, account.getPassword())) {
            return Outcome.UNCHANGED;
        }
        tx.executeWithoutResult(status -> {
            UserAccount fresh = users.findById(account.getId()).orElseThrow();
            fresh.setPasswordHash(passwordEncoder.encode(password));
            users.save(fresh);
            refreshSessions.revokeAllByUserId(fresh.getId(), LocalDateTime.now());
        });
        log.info("STAFF administration account '{}': password updated and its sessions closed", account.getUsername());
        return Outcome.PASSWORD_UPDATED;
    }
}
