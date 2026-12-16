package io.github.yagogefaell.asaltamontes.media.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtProperties;
import io.github.yagogefaell.asaltamontes.media.MediaProperties;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;

/**
 * Signed, expiring URLs for the images that belong to private content (T23d: post photos; T89a: event photos). The signature covers the
 * folder of one image ({@code post-image/<uuid>}), so the three variants share it; nginx asks the backend to check
 * it ({@code auth_request}) before serving the file. The expiry is rounded up to a fixed window, so the URL of an
 * image is the same for everyone during a whole window and the browser can keep it in cache.
 */
@Component
public class MediaUrlSigner {

    private final MediaProperties properties;
    private final byte[] secret;

    public MediaUrlSigner(MediaProperties properties, JwtProperties jwtProperties) {
        this.properties = properties;
        // The signing key is derived from the JWT secret (with a prefix) unless one is configured
        String configured = properties.getSigningSecret();
        String base = configured == null || configured.isBlank() ? "media-url:" + jwtProperties.getSecretKey() : configured;
        this.secret = base.getBytes(StandardCharsets.UTF_8);
    }

    /** True if the storage key ({@code purpose/uuid/variant.jpg}) belongs to a purpose that is served signed. */
    public static boolean isSignedKey(String key) {
        return key != null && (key.startsWith(MediaPurpose.POST_IMAGE.pathSegment() + "/")
                || key.startsWith(MediaPurpose.EVENT_PHOTO.pathSegment() + "/"));
    }

    /** The public URL of {@code key} with {@code ?e=<expiry>&s=<signature>} appended. */
    public String sign(String publicUrl, String key) {
        return sign(publicUrl, key, Instant.now());
    }

    String sign(String publicUrl, String key, Instant now) {
        long window = window().toSeconds();
        long expires = (now.getEpochSecond() / window + 2) * window; // valid for between one and two windows
        return publicUrl + "?e=" + expires + "&s=" + signature(folder(key), expires);
    }

    /**
     * Checks the original request URI nginx forwards ({@code /media/post-image/<uuid>/medium.jpg?e=..&s=..}).
     * Anything unexpected is simply invalid.
     */
    public boolean verify(String requestUri) {
        return verify(requestUri, Instant.now());
    }

    boolean verify(String requestUri, Instant now) {
        try {
            if (requestUri == null) {
                return false;
            }
            int q = requestUri.indexOf('?');
            if (q < 0) {
                return false;
            }
            String path = requestUri.substring(0, q);
            String prefix = properties.getPublicBaseUrl() + "/";
            if (!path.startsWith(prefix)) {
                return false;
            }
            String key = path.substring(prefix.length());
            if (!isSignedKey(key) || key.contains("..") || key.contains("%") || key.contains("\\")) {
                return false;
            }
            String expiresText = null;
            String sig = null;
            for (String pair : requestUri.substring(q + 1).split("&")) {
                if (pair.startsWith("e=")) {
                    expiresText = pair.substring(2);
                } else if (pair.startsWith("s=")) {
                    sig = pair.substring(2);
                }
            }
            if (expiresText == null || sig == null || expiresText.length() > 12) {
                return false;
            }
            long expires = Long.parseLong(expiresText);
            if (expires <= now.getEpochSecond()) {
                return false;
            }
            return MessageDigest.isEqual(signature(folder(key), expires).getBytes(StandardCharsets.UTF_8),
                    sig.getBytes(StandardCharsets.UTF_8));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private Duration window() {
        Duration window = properties.getSignedUrlWindow();
        return window.compareTo(Duration.ofMinutes(1)) < 0 ? Duration.ofMinutes(1) : window;
    }

    /** {@code post-image/<uuid>} out of {@code post-image/<uuid>/medium.jpg}. */
    private static String folder(String key) {
        int slash = key.indexOf('/');
        int second = slash < 0 ? -1 : key.indexOf('/', slash + 1);
        return second < 0 ? key : key.substring(0, second);
    }

    private String signature(String folder, long expires) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            byte[] out = mac.doFinal((folder + "\n" + expires).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(out);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
