package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Client IP as a rate-limit key (BUG-084). An IPv6 user owns a whole /64, so the key is the /64 and not the address. */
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
                return HexFormat.of().formatHex(Arrays.copyOf(address.getAddress(), 8)) + "::/64";
            }
            return address.getHostAddress();
        } catch (UnknownHostException e) {
            return ip;
        }
    }
}
