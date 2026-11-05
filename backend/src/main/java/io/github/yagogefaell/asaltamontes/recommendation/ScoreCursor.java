package io.github.yagogefaell.asaltamontes.recommendation;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;

/**
 * Opaque cursor of a ranked list: base64url of {@code kind|score|key}, where key is the public id (communities) or the
 * username (users). The score depends on who asks and moves over time, so the next page is "lower score, or the same
 * score and a lower key"; between pages a row can repeat or be missed and clients deduplicate. Encoded, not signed;
 * a malformed token is a 400.
 */
public record ScoreCursor(int score, String key) {

    public static final String COMMUNITY = "rc";
    public static final String USER = "ru";
    /** Explorar (T32d): key is the public id of the post. */
    public static final String EXPLORE = "re";

    private static final String INVALID = "Cursor no válido";

    public static String encode(String kind, int score, UUID publicId) {
        return encode(kind, score, publicId.toString());
    }

    public static String encode(String kind, int score, String key) {
        String raw = kind + "|" + score + "|" + key;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    /** Blank means "first page" (null). */
    public static ScoreCursor decode(String token, String expectedKind) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            String[] parts = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8).split("\\|", -1);
            if (parts.length != 3 || !parts[0].equals(expectedKind)) {
                throw new BadRequestException(INVALID);
            }
            int score = Integer.parseInt(parts[1]);
            String key = parts[2];
            if (COMMUNITY.equals(expectedKind) || EXPLORE.equals(expectedKind)) {
                key = UUID.fromString(key).toString();
            }
            if (score < 0 || key.isEmpty() || !encode(expectedKind, score, key).equals(token)) {
                throw new BadRequestException(INVALID);
            }
            return new ScoreCursor(score, key);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(INVALID);
        }
    }
}
