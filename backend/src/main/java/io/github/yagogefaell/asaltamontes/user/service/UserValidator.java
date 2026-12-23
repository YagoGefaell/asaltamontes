package io.github.yagogefaell.asaltamontes.user.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.admin.staff.ReservedUsernames;
import io.github.yagogefaell.asaltamontes.admin.staff.StaffAccountService;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.MultipleFieldConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.SelfFollowException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.user.dto.UserUpdateDto;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.repository.UserFollowRepository;
import io.github.yagogefaell.asaltamontes.user.validation.UserFieldRules;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class UserValidator {

    private final UserAccountRepository userAccountRepository;
    private final UserFollowRepository userFollowRepository;
    private final ReservedUsernames reservedUsernames;

    // -----------------------------
    // VALIDACIÓN DE REGISTRO
    // -----------------------------
    public void validateNewUser(
            String fullName,
            String username,
            String email,
            String password,
            String confirmPassword
    ) {
        Map<String, MessageKey> errors = new HashMap<>();

        validateFullName(fullName, errors);
        validateUsername(username, null, errors);
        validateEmail(email, null, errors);
        validatePassword(password, confirmPassword, errors);

        if (!errors.isEmpty()) {
            throw MultipleFieldConflictException.of(errors);
        }
    }

    /** Sign-up with Google (BUG-112): the same name and username rules; the email is verified by Google and checked by the caller, and there is no password. */
    public void validateNewGoogleUser(String fullName, String username) {
        Map<String, MessageKey> errors = new HashMap<>();

        validateFullName(fullName, errors);
        validateUsername(username, null, errors);

        if (!errors.isEmpty()) {
            throw MultipleFieldConflictException.of(errors);
        }
    }

    // -----------------------------
    // VALIDACIÓN DE EDICIÓN DE PERFIL
    // -----------------------------
    public void validateProfileChange(Long userId, UserUpdateDto dto) {
        Map<String, MessageKey> errors = new HashMap<>();

        if (dto.username() != null) {
            validateUsername(dto.username().trim(), userId, errors);
        }

        if (dto.fullName() != null) {
            validateFullName(dto.fullName().trim(), errors);
        }

        if (dto.bio() != null && dto.bio().length() > 500) {
            errors.put("bio", MessageKey.of("validation.bio.size"));
        }

        if (dto.city() != null) {
            String city = dto.city().trim();
            if (city.length() < 2 || city.length() > 50) {
                errors.put("city", MessageKey.of("validation.city.size"));
            }
        }

        if (!errors.isEmpty()) {
            throw MultipleFieldConflictException.of(errors);
        }
    }

    // -----------------------------
    // VALIDACIÓN INICIO DE SESIÓN
    // -----------------------------
    public void validateLogin(String username, String password) {
        Map<String, MessageKey> errors = new HashMap<>();

        if (username == null || username.isBlank()) {
            errors.put("username", MessageKey.of("validation.username.required"));
        }

        if (password == null || password.isBlank()) {
            errors.put("password", MessageKey.of("validation.password.required"));
        }

        if (!errors.isEmpty()) {
            throw MultipleFieldConflictException.of(errors);
        }
    }   

    // -----------------------------
    // VALIDACIONES INDIVIDUALES
    // -----------------------------
    private void validateFullName(String fullName, Map<String, MessageKey> errors) {
        if (fullName == null || fullName.isBlank()) {
            errors.put("fullName", MessageKey.of("validation.fullName.required"));
        } else if (fullName.length() < UserFieldRules.FULL_NAME_MIN || fullName.length() > UserFieldRules.FULL_NAME_MAX) {
            errors.put("fullName", MessageKey.of(UserFieldRules.FULL_NAME_SIZE_KEY));
        } else if (!fullName.matches(UserFieldRules.FULL_NAME_PATTERN)) {
            errors.put("fullName", MessageKey.of(UserFieldRules.FULL_NAME_PATTERN_KEY));
        }
    }

    private void validateUsername(String username, Long excludeId, Map<String, MessageKey> errors) {
        if (username == null || username.isBlank()) {
            errors.put("username", MessageKey.of("validation.username.required"));
        } else if (username.length() < UserFieldRules.USERNAME_MIN || username.length() > UserFieldRules.USERNAME_MAX) {
            errors.put("username", MessageKey.of(UserFieldRules.USERNAME_SIZE_KEY));
        } else if (!username.matches(UserFieldRules.USERNAME_PATTERN)) {
            errors.put("username", MessageKey.of(UserFieldRules.USERNAME_PATTERN_KEY));
        } else {
            // The reserved STAFF name answers exactly like a taken one (BUG-133)
            boolean exists = reservedUsernames.isReserved(username) || ((excludeId == null)
                    ? userAccountRepository.existsByUsernameIgnoreCase(username)
                    : userAccountRepository.existsByUsernameExceptId(username, excludeId));

            if (exists) {
                errors.put("username", MessageKey.of("validation.username.taken"));
            }
        }
    }

    private void validateEmail(String email, Long excludeId, Map<String, MessageKey> errors) {
        if (email == null || email.isBlank()) {
            errors.put("email", MessageKey.of("validation.email.required"));
        } else if (!email.matches(UserFieldRules.EMAIL_PATTERN)
                || email.toLowerCase().endsWith("@" + StaffAccountService.EMAIL_DOMAIN)) {
            // The non-deliverable domain of the hidden STAFF account (T45a) is not a real mailbox
            errors.put("email", MessageKey.of(UserFieldRules.EMAIL_PATTERN_KEY));
        } else {
            boolean exists = (excludeId == null)
                    ? userAccountRepository.existsByEmailIgnoreCase(email)
                    : userAccountRepository.existsByEmailIgnoreCaseExceptId(email, excludeId);

            if (exists) {
                errors.put("email", MessageKey.of("validation.email.taken"));
            }
        }
    }

    private void validatePassword(String password, String confirmPassword, Map<String, MessageKey> errors) {
        if (password == null || password.isBlank()) {
            errors.put("password", MessageKey.of("validation.password.required"));
        } else if (password.length() < UserFieldRules.PASSWORD_MIN || password.length() > UserFieldRules.PASSWORD_MAX) {
            errors.put("password", MessageKey.of(UserFieldRules.PASSWORD_SIZE_KEY));
        }

        if (password != null && !password.equals(confirmPassword)) {
            errors.put("confirmPassword", MessageKey.of("validation.password.mismatch"));
        }
    }

    public void validateFollowAction(long followerId, long followingId) {
        if (followerId == followingId) {
            throw new SelfFollowException();
        }

        boolean alreadyFollowing = userFollowRepository.existsByFollowerIdAndFollowingId(followerId, followingId);
        if (alreadyFollowing) {
            throw new ConflictException(MessageKey.of("user.follow.already"));
        }
    }
}
