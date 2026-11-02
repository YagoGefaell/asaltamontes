package io.github.yagogefaell.asaltamontes.recommendation;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;

/**
 * Opaque cursor of a ranked list: base64url of {@code kind|score|publicId}. The score depends on who asks and moves
 * over time, so the next page is "lower score, or the same score and a lower public id"; between pages a row can
 * repeat or be missed and clients deduplicate. Encoded, not signed; a malformed token is a 400.
 */
public record ScoreCursor(int score, UUID publicId) {

    public static final String COMMUNITY = "rc";

    private static final String INVALID = "Cursor no válido";

    public static String encode(String kind, int score, UUID publicId) {
        String raw = kind + "|" + score + "|" + publicId;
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
            UUID id = UUID.fromString(parts[2]);
            if (score < 0 || !encode(expectedKind, score, id).equals(token)) {
                throw new BadRequestException(INVALID);
            }
            return new ScoreCursor(score, id);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(INVALID);
        }
    }
}
