package io.github.yagogefaell.asaltamontes.push.sender;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * A POST over HTTPS to an address that the caller already resolved and checked (T42b). Java's own HTTP client resolves
 * the name again when it connects, so a DNS answer that changes between the check and the connection (rebinding) could
 * point it at the internal network; here the socket goes to the checked address, and the name is only used for the
 * TLS handshake (SNI and certificate verification). It never follows redirects (it only reads the status line), has
 * short timeouts and does not reuse connections. It speaks the little HTTP/1.1 that Web Push needs.
 */
final class PinnedHttpsTransport {

    static final int CONNECT_TIMEOUT_MS = 4_000;
    static final int READ_TIMEOUT_MS = 8_000;
    private static final int MAX_STATUS_LINE = 256;
    private static final int MAX_HEADER_LINES = 64;
    /** The most of the response body that is read: only its reason is of interest (T49c). */
    static final int MAX_BODY = 200;
    /** The whole exchange (connect, handshake, request, status line) must end by then, however slowly the peer drips bytes. */
    static final int TOTAL_TIMEOUT_MS = 15_000;
    private static final java.util.concurrent.ScheduledExecutorService WATCHDOG =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "push-transport-watchdog");
                t.setDaemon(true);
                return t;
            });

    /** Opens the connection to an address; the real one adds TLS. Tests swap it for a plain local socket. */
    @FunctionalInterface
    interface SocketOpener {
        Socket open(InetAddress address, String host, int port) throws IOException;
    }

    private final SocketOpener opener;
    private final int readTimeoutMs;
    private final int totalTimeoutMs;

    PinnedHttpsTransport() {
        this(PinnedHttpsTransport::openTls, READ_TIMEOUT_MS, TOTAL_TIMEOUT_MS);
    }

    PinnedHttpsTransport(SocketOpener opener, int readTimeoutMs) {
        this(opener, readTimeoutMs, TOTAL_TIMEOUT_MS);
    }

    PinnedHttpsTransport(SocketOpener opener, int readTimeoutMs, int totalTimeoutMs) {
        this.opener = opener;
        this.readTimeoutMs = readTimeoutMs;
        this.totalTimeoutMs = totalTimeoutMs;
    }

    private static Socket openTls(InetAddress address, String host, int port) throws IOException {
        Socket raw = new Socket();
        try {
            raw.connect(new InetSocketAddress(address, port), CONNECT_TIMEOUT_MS);
            raw.setSoTimeout(READ_TIMEOUT_MS);
            SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, host, port, true);
            SSLParameters parameters = tls.getSSLParameters();
            // Verify the certificate against the host name, not against the address we connect to
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            parameters.setServerNames(List.of(new SNIHostName(host)));
            tls.setSSLParameters(parameters);
            tls.startHandshake();
            return tls;
        } catch (IOException | RuntimeException e) {
            raw.close();
            throw e;
        }
    }

    /** What the push service answered: the status and the start of the body (at most {@link #MAX_BODY} bytes). */
    record Response(int status, String body) {
    }

    /** The HTTP status of the response (the body is not read). */
    int post(InetAddress address, URI endpoint, Map<String, String> headers, byte[] body) throws IOException {
        return postForResponse(address, endpoint, headers, body).status();
    }

    Response postForResponse(InetAddress address, URI endpoint, Map<String, String> headers, byte[] body) throws IOException {
        String host = endpoint.getHost();
        int port = endpoint.getPort() == -1 ? 443 : endpoint.getPort();
        String path = endpoint.getRawPath() == null || endpoint.getRawPath().isEmpty() ? "/" : endpoint.getRawPath();
        if (endpoint.getRawQuery() != null) {
            path += "?" + endpoint.getRawQuery();
        }

        StringBuilder head = new StringBuilder();
        head.append("POST ").append(requireNoLineBreak(path)).append(" HTTP/1.1\r\n");
        head.append("Host: ").append(requireNoLineBreak(host)).append("\r\n");
        head.append("Content-Length: ").append(body.length).append("\r\n");
        head.append("Connection: close\r\n");
        for (Map.Entry<String, String> header : headers.entrySet()) {
            head.append(requireNoLineBreak(header.getKey())).append(": ").append(requireNoLineBreak(header.getValue())).append("\r\n");
        }
        head.append("\r\n");

        // Per-read timeouts do not bound a peer that answers one byte at a time: close the socket at an absolute deadline
        java.util.concurrent.atomic.AtomicReference<Socket> opened = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.ScheduledFuture<?> guard = WATCHDOG.schedule(() -> {
            Socket s = opened.get();
            if (s != null) {
                try {
                    s.close();
                } catch (IOException ignored) {
                    // nothing to do
                }
            }
        }, totalTimeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
        try (Socket socket = opener.open(address, host, port)) {
            opened.set(socket);
            socket.setSoTimeout(readTimeoutMs);
            OutputStream out = socket.getOutputStream();
            out.write(head.toString().getBytes(StandardCharsets.US_ASCII));
            out.write(body);
            out.flush();
            return readResponse(new BufferedInputStream(socket.getInputStream()));
        } finally {
            guard.cancel(false);
        }
    }

    private static String requireNoLineBreak(String value) throws IOException {
        if (value.indexOf('\r') >= 0 || value.indexOf('\n') >= 0) {
            throw new IOException("Invalid header");
        }
        return value;
    }

    /**
     * The status line ("HTTP/1.1 201 Created" -> 201) and, for what is not a 2xx, the start of the body. Best effort:
     * the headers and the body are read under the same total deadline, a failure there never hides the status.
     */
    private static Response readResponse(InputStream in) throws IOException {
        int status = readStatus(in);
        if (status >= 200 && status < 300) {
            return new Response(status, "");
        }
        try {
            // Skip the headers up to the empty line; each line is bounded
            int lines = 0;
            while (lines++ < MAX_HEADER_LINES) {
                ByteArrayOutputStream line = new ByteArrayOutputStream();
                int b;
                while ((b = in.read()) != -1 && b != '\n') {
                    if (line.size() < MAX_STATUS_LINE) {
                        line.write(b);
                    }
                }
                if (b == -1) {
                    return new Response(status, "");
                }
                if (line.toString(StandardCharsets.US_ASCII).trim().isEmpty()) {
                    break;
                }
            }
            byte[] buffer = in.readNBytes(MAX_BODY);
            return new Response(status, new String(buffer, StandardCharsets.UTF_8));
        } catch (IOException e) {
            return new Response(status, "");
        }
    }

    private static int readStatus(InputStream in) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1 && b != '\n') {
            if (line.size() >= MAX_STATUS_LINE) {
                throw new IOException("Status line too long");
            }
            line.write(b);
        }
        String[] parts = line.toString(StandardCharsets.US_ASCII).trim().split(" ", 3);
        if (parts.length < 2 || !parts[0].startsWith("HTTP/")) {
            throw new IOException("Not an HTTP response");
        }
        try {
            int status = Integer.parseInt(parts[1]);
            if (status < 100 || status > 599) {
                // Bounds the `status` tag of the metrics: a hostile service cannot invent series
                throw new IOException("Not an HTTP response");
            }
            return status;
        } catch (NumberFormatException e) {
            throw new IOException("Not an HTTP response", e);
        }
    }
}
