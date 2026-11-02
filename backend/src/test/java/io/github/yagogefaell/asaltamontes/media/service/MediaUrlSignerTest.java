package io.github.yagogefaell.asaltamontes.media.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtProperties;
import io.github.yagogefaell.asaltamontes.media.MediaProperties;

/** T23d: signed URLs of private images. */
class MediaUrlSignerTest {

    private static final String ID = "4f8c9c0e-1b5a-4c3e-9d6f-0a1b2c3d4e5f";
    private static final Instant NOW = Instant.parse("2026-11-02T10:00:00Z");

    private final MediaUrlSigner signer = signer("jwt-secret-one");

    private static MediaUrlSigner signer(String jwtSecret) {
        MediaProperties properties = new MediaProperties();
        properties.setSignedUrlWindow(Duration.ofHours(2));
        JwtProperties jwt = new JwtProperties();
        jwt.setSecretKey(jwtSecret);
        return new MediaUrlSigner(properties, jwt);
    }

    private String url(MediaUrlSigner s, String variant, Instant now) {
        String key = "post-image/" + ID + "/" + variant + ".jpg";
        return s.sign("/media/" + key, key, now);
    }

    @Test
    void aFreshSignedUrlIsValidForAllVariants_andOnlyWhileItHasNotExpired() {
        assertThat(signer.verify(url(signer, "thumb", NOW), NOW)).isTrue();
        // The signature covers the folder: another variant of the same image reuses it
        String thumb = url(signer, "thumb", NOW);
        String large = thumb.replace("/thumb.jpg", "/large.jpg");
        assertThat(signer.verify(large, NOW)).isTrue();
        assertThat(signer.verify(thumb, NOW.plus(Duration.ofHours(1)))).isTrue();
        assertThat(signer.verify(thumb, NOW.plus(Duration.ofHours(4)))).isFalse();
    }

    @Test
    void theUrlIsStableInsideAWindow() {
        assertThat(url(signer, "medium", NOW)).isEqualTo(url(signer, "medium", NOW.plusSeconds(600)));
    }

    @Test
    void tamperedMissingOrForeignUrlsAreRejected() {
        String url = url(signer, "medium", NOW);
        String other = "post-image/00000000-0000-4000-8000-000000000000/medium.jpg";
        String sig = url.substring(url.indexOf("&s=") + 3);
        String expiry = url.substring(url.indexOf("?e=") + 3, url.indexOf("&s="));

        assertThat(signer.verify("/media/post-image/" + ID + "/medium.jpg", NOW)).isFalse();
        assertThat(signer.verify("/media/" + other + "?e=" + expiry + "&s=" + sig, NOW)).isFalse();
        assertThat(signer.verify(url.replace("&s=", "&s=x"), NOW)).isFalse();
        assertThat(signer.verify(url.replace(expiry, String.valueOf(Long.parseLong(expiry) + 7200)), NOW)).isFalse();
        assertThat(signer.verify(url(signer("another-secret"), "medium", NOW), NOW)).isFalse();
        assertThat(signer.verify(null, NOW)).isFalse();
        assertThat(signer.verify("/media/post-image/" + ID + "/medium.jpg?e=abc&s=" + sig, NOW)).isFalse();
        assertThat(signer.verify("/media/avatar/" + ID + "/medium.jpg?e=" + expiry + "&s=" + sig, NOW)).isFalse();
        assertThat(signer.verify("/media/post-image/../post-image/" + ID + "/medium.jpg?e=" + expiry + "&s=" + sig, NOW)).isFalse();
        assertThat(signer.verify("/other/post-image/" + ID + "/medium.jpg?e=" + expiry + "&s=" + sig, NOW)).isFalse();
    }
}
