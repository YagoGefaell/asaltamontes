package io.github.yagogefaell.asaltamontes.push.sender;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.yagogefaell.asaltamontes.push.controller.WebPushConfigController;
import io.github.yagogefaell.asaltamontes.push.dto.WebPushConfigDto;

/** T42c: the client gets the public VAPID key (and only that) when push is on, and "off" without keys. */
class WebPushConfigControllerTest {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    @Test
    void withKeys_returnsThePublicKeyOnly() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair = generator.generateKeyPair();
        String publicKey = B64.encodeToString(WebPushEncryption.encodePublic((ECPublicKey) pair.getPublic()));
        byte[] raw = ((ECPrivateKey) pair.getPrivate()).getS().toByteArray();
        byte[] scalar = new byte[32];
        System.arraycopy(raw, Math.max(0, raw.length - 32), scalar, Math.max(0, 32 - raw.length), Math.min(32, raw.length));
        String privateKey = B64.encodeToString(scalar);
        WebPushSender sender = new WebPushSender(publicKey, privateKey, "mailto:contacto@asaltamontes.test", new ObjectMapper());

        WebPushConfigDto config = new WebPushConfigController(sender).config();

        assertThat(config.enabled()).isTrue();
        assertThat(config.publicKey()).isEqualTo(publicKey).isNotEqualTo(privateKey);
    }

    @Test
    void withoutKeys_isOffAndHasNoKey() {
        WebPushConfigDto config = new WebPushConfigController(new WebPushSender("", "", "", new ObjectMapper())).config();

        assertThat(config.enabled()).isFalse();
        assertThat(config.publicKey()).isNull();
    }
}
