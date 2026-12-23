package io.github.yagogefaell.asaltamontes.community.service;

import java.text.Normalizer;
import java.util.Locale;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/**
 * URL slug of a community name (T14): lowercase ASCII letters, digits and single hyphens.
 * "Trail Vigo / Sur #1" → "trail-vigo-sur-1". Same rules as the backfill in V4.
 */
public final class SlugGenerator {

    public static final int MAX_BASE_LENGTH = 100;
    /** Same as {@code communities.name varchar(100)}. */
    public static final int NAME_MAX = 100;
    private static final String FALLBACK = "comunidad";

    private SlugGenerator() {
    }

    public static String slugify(String name) {
        if (name == null) {
            return FALLBACK;
        }
        String ascii = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String slug = ascii.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.length() > MAX_BASE_LENGTH) {
            slug = slug.substring(0, MAX_BASE_LENGTH).replaceAll("-+$", "");
        }
        return slug.isEmpty() ? FALLBACK : slug;
    }

    /**
     * Trimmed, with single spaces: the form in which names are stored and compared (BUG-047). BUG-157: invisible
     * characters (zero-width and other format characters, \p{Cf}) are dropped, any kind of space (NBSP and the rest of
     * \p{Z}) counts as a space, and compatibility forms are folded (NFKC: «Ｔｒａｉｌ» is «Trail»), so a name cannot look
     * the same as another one and still pass as different.
     */
    public static String normalizeName(String name) {
        if (name == null) {
            return null;
        }
        String folded = Normalizer.normalize(name, Normalizer.Form.NFKC).replaceAll("\\p{Cf}", "");
        return folded.replaceAll("[\\s\\p{Z}]+", " ").strip();
    }

    /**
     * BUG-179: the community name as stored, checked after normalising. Bean Validation sees the raw text, but invisible
     * characters vanish (a name of only zero-width spaces is empty) and NFKC can expand («㍿» is 4 characters), so the
     * limits are checked again on what is going to be saved.
     */
    public static String requireValidName(String raw) {
        String name = raw == null ? "" : normalizeName(raw);
        if (name.isEmpty()) {
            throw new BadRequestException(MessageKey.of("validation.community.name.required"));
        }
        if (name.length() > NAME_MAX) {
            throw new BadRequestException(MessageKey.of("validation.name.sizeMax", String.valueOf(NAME_MAX)));
        }
        return name;
    }
}
