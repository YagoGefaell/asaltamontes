package io.github.yagogefaell.asaltamontes.user.validation;

/**
 * Single source of truth for user field rules (T06b). Used by the Bean Validation annotations of the
 * request DTOs and by UserValidator. The texts are keys of {@code messages*.properties} (T131c): {@code *_MESSAGE} is the
 * Bean Validation template of {@code *_KEY}. The frontend mirrors them in src/config/constants.js (VALIDATION).
 */
public final class UserFieldRules {

    private UserFieldRules() {}

    public static final int USERNAME_MIN = 3;
    public static final int USERNAME_MAX = 30;
    /** Letters, digits, dots and underscores; no dot at the start or at the end. */
    public static final String USERNAME_PATTERN = "^(?![.])[a-zA-Z0-9._]+(?<![.])$";
    public static final String USERNAME_SIZE_KEY = "validation.username.size";
    public static final String USERNAME_SIZE_MESSAGE = "{" + USERNAME_SIZE_KEY + "}";
    public static final String USERNAME_PATTERN_KEY = "validation.username.pattern";
    public static final String USERNAME_PATTERN_MESSAGE = "{" + USERNAME_PATTERN_KEY + "}";

    public static final int PASSWORD_MIN = 8;
    public static final int PASSWORD_MAX = 100;
    public static final String PASSWORD_SIZE_KEY = "validation.password.size";
    public static final String PASSWORD_SIZE_MESSAGE = "{" + PASSWORD_SIZE_KEY + "}";

    public static final int FULL_NAME_MIN = 2;
    public static final int FULL_NAME_MAX = 60;
    /** Letters of any language, spaces, hyphens and apostrophes, starting with a letter. */
    public static final String FULL_NAME_PATTERN = "^\\p{L}[\\p{L} '\\-]*$";
    public static final String FULL_NAME_SIZE_KEY = "validation.fullName.size";
    public static final String FULL_NAME_SIZE_MESSAGE = "{" + FULL_NAME_SIZE_KEY + "}";
    public static final String FULL_NAME_PATTERN_KEY = "validation.fullName.pattern";
    public static final String FULL_NAME_PATTERN_MESSAGE = "{" + FULL_NAME_PATTERN_KEY + "}";

    public static final int EMAIL_MAX = 255;
    public static final String EMAIL_PATTERN = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
    public static final String EMAIL_PATTERN_KEY = "validation.email.pattern";
    public static final String EMAIL_PATTERN_MESSAGE = "{" + EMAIL_PATTERN_KEY + "}";
}
