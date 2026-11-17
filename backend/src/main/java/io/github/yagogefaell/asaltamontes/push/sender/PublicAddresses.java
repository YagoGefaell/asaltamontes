package io.github.yagogefaell.asaltamontes.push.sender;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;

/**
 * Whether an address is on the public internet. The sender only connects to those (T42b): a push endpoint whose name
 * resolves to the machine itself or to the home network is an attempt to make the server call something internal.
 */
final class PublicAddresses {

    private PublicAddresses() {
    }

    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            return isPublicV4(b[0] & 0xff, b[1] & 0xff, b[2] & 0xff);
        }
        if (address instanceof Inet6Address) {
            int first = b[0] & 0xff;
            // fc00::/7 unique local
            if ((first & 0xfe) == 0xfc) {
                return false;
            }
            // 2001:db8::/32 documentation
            if (first == 0x20 && b[1] == 0x01 && b[2] == 0x0d && (b[3] & 0xff) == 0xb8) {
                return false;
            }
            // 2002::/16 (6to4) and 2001::/32 (Teredo) embed an IPv4 address too
            if (first == 0x20 && ((b[1] == 0x02) || (b[1] == 0x01 && b[2] == 0 && b[3] == 0))) {
                return false;
            }
            // 64:ff9b::/96 NAT64 and ::/96 (IPv4-compatible): they embed an IPv4 address we would have to check
            boolean zeros = true;
            for (int i = 0; i < 12; i++) {
                zeros &= b[i] == 0;
            }
            boolean nat64 = b[0] == 0 && b[1] == 0x64 && (b[2] & 0xff) == 0xff && (b[3] & 0xff) == 0x9b;
            return !zeros && !nat64;
        }
        return false;
    }

    private static boolean isPublicV4(int a, int b, int c) {
        if (a == 0 || a >= 240) {
            return false; // "this" network, reserved and broadcast
        }
        if (a == 100 && b >= 64 && b <= 127) {
            return false; // carrier-grade NAT
        }
        if (a == 192 && b == 0 && (c == 0 || c == 2)) {
            return false; // IETF protocol assignments, documentation
        }
        if (a == 198 && (b == 18 || b == 19)) {
            return false; // benchmarking
        }
        if (a == 198 && b == 51 && c == 100) {
            return false; // documentation
        }
        return !(a == 203 && b == 0 && c == 113); // documentation
    }
}
