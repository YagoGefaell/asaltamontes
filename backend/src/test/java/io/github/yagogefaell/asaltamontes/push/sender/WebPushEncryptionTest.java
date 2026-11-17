package io.github.yagogefaell.asaltamontes.push.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

/** RFC 8291: the example of its appendix A, and the other side of the encryption (what a browser does). */
class WebPushEncryptionTest {

    private static final Base64.Decoder B64 = Base64.getUrlDecoder();

    @Test
    void producesTheExampleOfRfc8291() throws Exception {
        byte[] senderPrivate = B64.decode("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw");
        byte[] senderPublic = B64.decode("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8");
        byte[] uaPublic = B64.decode("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4");
        byte[] authSecret = B64.decode("BTBZMqHH6r4Tts7J_aSIgg");
        byte[] salt = B64.decode("DGv6ra1nlYgDCS1FRnbzlw");
        KeyPair sender = new KeyPair(WebPushEncryption.decodePublic(senderPublic), WebPushEncryption.decodePrivate(senderPrivate));

        byte[] body = WebPushEncryption.encrypt("When I grew up, I wanted to be a watermelon".getBytes(StandardCharsets.UTF_8),
                uaPublic, authSecret, sender, salt);

        // The header (salt, record size, sender key) and the start of the ciphertext of the RFC's example: they only
        // match when the key derivation (ECDH, both HKDF steps, nonce) is the one of the standard
        assertThat(Base64.getUrlEncoder().withoutPadding().encodeToString(body)).startsWith(
                "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVP");
        // And the other side recovers the text
        assertThat(new String(decrypt(body, WebPushEncryption.decodePrivate(B64.decode("q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94")),
                uaPublic, authSecret), StandardCharsets.UTF_8)).isEqualTo("When I grew up, I wanted to be a watermelon");
    }

    @Test
    void aBrowserCanDecryptWhatIsEncrypted() throws Exception {
        KeyPair ua = newKeyPair();
        byte[] authSecret = new byte[16];
        Arrays.fill(authSecret, (byte) 7);
        String text = "{\"title\":\"Ana\",\"body\":\"Hola, ¿vamos a correr? 🏃‍♀️\"}";

        byte[] body = WebPushEncryption.encrypt(text.getBytes(StandardCharsets.UTF_8),
                WebPushEncryption.encodePublic((ECPublicKey) ua.getPublic()), authSecret);

        assertThat(new String(decrypt(body, ua.getPrivate(), WebPushEncryption.encodePublic((ECPublicKey) ua.getPublic()), authSecret),
                StandardCharsets.UTF_8)).isEqualTo(text);
        // Header: salt, record size 4096, key id length 65 and the sender's key
        assertThat(ByteBuffer.wrap(body, 16, 4).getInt()).isEqualTo(4096);
        assertThat(body[20]).isEqualTo((byte) 65);
        assertThat(body[21]).isEqualTo((byte) 4);
    }

    @Test
    void everyMessageUsesAFreshKeyAndSalt() throws Exception {
        KeyPair ua = newKeyPair();
        byte[] uaPublic = WebPushEncryption.encodePublic((ECPublicKey) ua.getPublic());
        byte[] auth = new byte[16];

        byte[] first = WebPushEncryption.encrypt(new byte[] {1}, uaPublic, auth);
        byte[] second = WebPushEncryption.encrypt(new byte[] {1}, uaPublic, auth);

        assertThat(Arrays.copyOf(first, 16)).isNotEqualTo(Arrays.copyOf(second, 16));
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void rejectsKeysThatAreNotAPointOfTheCurve_andPayloadsThatDoNotFit() throws Exception {
        byte[] auth = new byte[16];
        byte[] notOnCurve = new byte[65];
        notOnCurve[0] = 4;
        notOnCurve[1] = 1;
        assertThatThrownBy(() -> WebPushEncryption.encrypt(new byte[] {1}, notOnCurve, auth)).isInstanceOf(GeneralSecurityException.class);
        assertThatThrownBy(() -> WebPushEncryption.encrypt(new byte[] {1}, new byte[10], auth)).isInstanceOf(GeneralSecurityException.class);

        byte[] uaPublic = WebPushEncryption.encodePublic((ECPublicKey) newKeyPair().getPublic());
        assertThatThrownBy(() -> WebPushEncryption.encrypt(new byte[5000], uaPublic, auth)).isInstanceOf(IllegalArgumentException.class);
    }

    private static KeyPair newKeyPair() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    /** The receiving side of RFC 8291, written apart from the production code. */
    private static byte[] decrypt(byte[] body, PrivateKey uaPrivate, byte[] uaPublic, byte[] authSecret) throws Exception {
        byte[] salt = Arrays.copyOfRange(body, 0, 16);
        int idLength = body[20] & 0xff;
        byte[] senderPublic = Arrays.copyOfRange(body, 21, 21 + idLength);
        byte[] ciphertext = Arrays.copyOfRange(body, 21 + idLength, body.length);

        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(uaPrivate);
        agreement.doPhase(WebPushEncryption.decodePublic(senderPublic), true);
        byte[] ecdh = agreement.generateSecret();

        byte[] ikm = hmac(hmac(authSecret, ecdh), join("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublic, senderPublic, new byte[] {1}));
        byte[] prk = hmac(salt, ikm);
        byte[] cek = Arrays.copyOf(hmac(prk, join("Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII), new byte[] {1})), 16);
        byte[] nonce = Arrays.copyOf(hmac(prk, join("Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII), new byte[] {1})), 12);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(128, nonce));
        byte[] padded = cipher.doFinal(ciphertext);
        assertThat(padded[padded.length - 1]).as("last record delimiter").isEqualTo((byte) 2);
        return Arrays.copyOf(padded, padded.length - 1);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] join(byte[]... parts) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}
