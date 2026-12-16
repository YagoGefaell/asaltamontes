package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Client IP as a rate-limit key (BUG-084). An IPv6 user owns a whole /64, so the key is the /64 and not the address.
 * Whoever holds a /48 owns 65 536 of them, so the IPv6 limits add a looser bucket on the /48 ({@link #wideKey}, BUG-178).
 */
public final class ClientIp {

    private ClientIp() { }

    /** The address of the current HTTP request, or null outside one (scheduled jobs, plain unit tests). */
    public static String current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest().getRemoteAddr() : null;
    }

    /** IPv4 and IPv4-mapped addresses stay as they are; IPv6 is cut to its /64. Anything that is not an IP literal is returned unchanged. */
    public static String key(String ip) {
        if (ip == null || ip.indexOf(':') < 0) {
            return ip;
        }
        try {
            // Only literals reach here (it contains ':'), so no DNS lookup happens
            InetAddress address = InetAddress.getByName(ip);
            if (address instanceof Inet6Address) {
                return prefix(address, 8) + "::/64";
            }
            return address.getHostAddress();
        } catch (UnknownHostException e) {
            return ip;
        }
    }

    /**
     * The /48 of an IPv6 address (BUG-178), for a bucket shared by all its /64s; null for IPv4 (and IPv4-mapped) and for
     * anything that is not an IP literal, which have no wider bucket.
     */
    public static String wideKey(String ip) {
        if (ip == null || ip.indexOf(':') < 0) {
            return null;
        }
        try {
            InetAddress address = InetAddress.getByName(ip);
            return address instanceof Inet6Address ? prefix(address, 6) + "::/48" : null;
        } catch (UnknownHostException e) {
            return null;
        }
    }

    /** The first bytes of the address in hex, without ':' so the limiter's key family stays the text before the value. */
    private static String prefix(InetAddress address, int bytes) {
        return HexFormat.of().formatHex(Arrays.copyOf(address.getAddress(), bytes));
    }
}
