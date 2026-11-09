package io.github.yagogefaell.asaltamontes.recommendation;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtProperties;

/**
 * Opaque cursor of a ranked list (BUG-104): AES-GCM of {@code kind|score|key}, base64url, with a random nonce. The
 * score is a function of who asks and of other people's data (shared city, shared events...), so it must not be
 * readable by the client; being authenticated, a tampered or invented token is a 400. The key is derived from the
 * JWT secret (with a prefix), like the one of the signed media URLs.
 */
@Component
public class ScoreCursorCodec {

    private static final String INVALID = "Cursor no válido";
    private static final int NONCE_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    public ScoreCursorCodec(JwtProperties jwtProperties) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(("score-cursor:" + jwtProperties.getSecretKey()).getBytes(StandardCharsets.UTF_8));
            this.key = new SecretKeySpec(digest, "AES");
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public String encode(String kind, int score, UUID publicId) {
        return encode(kind, score, publicId.toString());
    }

    public String encode(String kind, int score, String rowKey) {
        try {
            byte[] nonce = new byte[NONCE_BYTES];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, nonce));
            byte[] sealed = cipher.doFinal((kind + "|" + score + "|" + rowKey).getBytes(StandardCharsets.UTF_8));
            byte[] out = Arrays.copyOf(nonce, NONCE_BYTES + sealed.length);
            System.arraycopy(sealed, 0, out, NONCE_BYTES, sealed.length);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Blank means "first page" (null). Anything that is not a token of the expected kind is a 400. */
    public ScoreCursor decode(String token, String expectedKind) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            byte[] in = Base64.getUrlDecoder().decode(token);
            if (in.length <= NONCE_BYTES) {
                throw new BadRequestException(INVALID);
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, Arrays.copyOf(in, NONCE_BYTES)));
            String raw = new String(cipher.doFinal(in, NONCE_BYTES, in.length - NONCE_BYTES), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 3 || !parts[0].equals(expectedKind)) {
                throw new BadRequestException(INVALID);
            }
            int score = Integer.parseInt(parts[1]);
            String rowKey = parts[2];
            if (!ScoreCursor.USER.equals(expectedKind)) {
                rowKey = UUID.fromString(rowKey).toString();
            }
            if (score < 0 || rowKey.isEmpty()) {
                throw new BadRequestException(INVALID);
            }
            return new ScoreCursor(score, rowKey);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new BadRequestException(INVALID);
        }
    }
}
