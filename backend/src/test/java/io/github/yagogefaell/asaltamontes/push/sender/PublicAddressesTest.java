package io.github.yagogefaell.asaltamontes.push.sender;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PublicAddressesTest {

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "127.8.8.8", "10.0.0.5", "172.16.3.4", "172.31.255.1", "192.168.1.10", "169.254.169.254",
            "0.0.0.0", "0.1.2.3", "100.64.0.1", "100.127.255.1", "224.0.0.1", "255.255.255.255", "240.0.0.1", "192.0.0.1",
            "198.18.0.1", "203.0.113.5", "::1", "::", "fe80::1", "fc00::1", "fd12:3456::1", "ff02::1", "::ffff:10.0.0.1",
            "::ffff:127.0.0.1", "64:ff9b::7f00:1", "2001:db8::1", "::10.0.0.1", "2002:a00:1::1", "2001:0:4136:e378:8000:63bf:3fff:fdd2"})
    void internalAddressesAreRefused(String literal) throws Exception {
        assertThat(PublicAddresses.isPublic(InetAddress.getByName(literal))).as(literal).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "142.250.185.14", "17.253.144.10", "100.63.255.255", "172.32.0.1", "193.0.0.1",
            "2a00:1450:4003:80f::200e", "2606:4700:4700::1111"})
    void publicAddressesAreAccepted(String literal) throws Exception {
        assertThat(PublicAddresses.isPublic(InetAddress.getByName(literal))).as(literal).isTrue();
    }
}
