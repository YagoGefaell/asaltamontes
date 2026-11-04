package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClientIpTest {

    @Test
    void ipv4StaysAsItIs() {
        assertThat(ClientIp.key("203.0.113.9")).isEqualTo("203.0.113.9");
        assertThat(ClientIp.key(null)).isNull();
    }

    @Test
    void ipv6IsCutToItsSlash64_inAnyNotation() {
        String a = ClientIp.key("2001:db8:1:2:aaaa:bbbb:cccc:dddd");
        assertThat(ClientIp.key("2001:db8:1:2::1")).isEqualTo(a);
        assertThat(ClientIp.key("2001:0db8:0001:0002:0:0:0:ffff")).isEqualTo(a);
        assertThat(ClientIp.key("2001:db8:1:3::1")).isNotEqualTo(a);
    }

    @Test
    void ipv4MappedAddressesAreTreatedAsIpv4() {
        assertThat(ClientIp.key("::ffff:203.0.113.9")).isEqualTo("203.0.113.9");
    }
}
