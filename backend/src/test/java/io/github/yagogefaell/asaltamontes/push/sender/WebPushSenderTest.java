package io.github.yagogefaell.asaltamontes.push.sender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage.Urgency;
import io.github.yagogefaell.asaltamontes.push.service.PushSender;
import io.github.yagogefaell.asaltamontes.push.service.PushSender.Result;
import io.github.yagogefaell.asaltamontes.push.service.PushTarget;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;

/**
 * T42b: what WebPushSender sends and how it reacts to the push service, against a fake one on a local socket. The
 * address it connects to and the name resolution are injected, so nothing here touches the network.
 */
class WebPushSenderTest {

    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/abc123";
    private static final InetAddress PUBLIC_IP = ip(142, 250, 185, 14);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PushMessage message = new PushMessage("Ana", "Hola", "/messages?conversation=c1", "chat:c1", "message", null,
            Urgency.HIGH, Duration.ofHours(4));

    private KeyPair vapid;
    private KeyPair subscription;
    private PushTarget target;
    private FakePushService service;
    private final List<String> openedFor = new CopyOnWriteArrayList<>();
    private final List<InetAddress> connectedTo = new CopyOnWriteArrayList<>();
    private final AtomicReference<InetAddress[]> dns = new AtomicReference<>(new InetAddress[] {PUBLIC_IP});

    @BeforeEach
    void setUp() throws Exception {
        vapid = keyPair();
        subscription = keyPair();
        service = new FakePushService();
        target = new PushTarget(PushChannel.WEB_PUSH, ENDPOINT, key(subscription), B64.encodeToString(new byte[16]));
    }

    @AfterEach
    void tearDown() throws Exception {
        service.close();
    }

    @Test
    void sendsAnEncryptedMessageSignedWithVapid() throws Exception {
        service.respond(201);

        Result result = sender(3000).send(target, message);

        assertThat(result).isEqualTo(Result.DELIVERED);
        FakePushService.Request request = service.requests.get(0);
        assertThat(request.requestLine).isEqualTo("POST /fcm/send/abc123 HTTP/1.1");
        assertThat(request.header("host")).isEqualTo("fcm.googleapis.com");
        assertThat(request.header("content-encoding")).isEqualTo("aes128gcm");
        assertThat(request.header("content-type")).isEqualTo("application/octet-stream");
        assertThat(request.header("ttl")).isEqualTo("14400");
        assertThat(request.header("urgency")).isEqualTo("high");
        assertThat(request.header("topic")).hasSize(24).matches("[A-Za-z0-9_-]+");
        // Encrypted body: salt, record size, key id (65 bytes) and ciphertext; the text is not in clear
        assertThat(new String(request.body, StandardCharsets.ISO_8859_1)).doesNotContain("Hola").doesNotContain("Ana");
        assertThat(request.body.length).isGreaterThan(16 + 4 + 1 + 65 + 16);
        // The connection went to the address that was checked, with the name of the push service for TLS
        assertThat(connectedTo).containsExactly(PUBLIC_IP);
        assertThat(openedFor).containsExactly("fcm.googleapis.com:443");

        String authorization = request.header("authorization");
        assertThat(authorization).startsWith("vapid t=");
        String jwt = authorization.substring("vapid t=".length(), authorization.indexOf(','));
        assertThat(authorization).endsWith(", k=" + B64.encodeToString(WebPushEncryption.encodePublic((ECPublicKey) vapid.getPublic())));
        Claims claims = Jwts.parser().verifyWith(vapid.getPublic()).build().parseSignedClaims(jwt).getPayload();
        assertThat(claims.getAudience()).containsExactly("https://fcm.googleapis.com");
        // BUG-144: push services read the raw JSON, where `aud` must be a string (jjwt's parser accepts an array too)
        var rawClaims = objectMapper.readTree(java.util.Base64.getUrlDecoder().decode(jwt.split("\\.")[1]));
        assertThat(rawClaims.get("aud").isTextual()).as("aud must be a JSON string, not an array").isTrue();
        assertThat(rawClaims.get("aud").asText()).isEqualTo("https://fcm.googleapis.com");
        assertThat(claims.getSubject()).isEqualTo("mailto:contacto@asaltamontes.test");
        assertThat(claims.getExpiration()).isAfter(new java.util.Date(System.currentTimeMillis() + Duration.ofHours(1).toMillis()))
                .isBefore(new java.util.Date(System.currentTimeMillis() + Duration.ofHours(24).toMillis()));
    }

    @Test
    void thePayloadCarriesTheBadgeWithThePendingTotal_andNullWhenThereIsNone() throws Exception {
        WebPushSender sender = sender(3000);

        var withBadge = objectMapper.readTree(sender.payload(message.withBadge(3)));
        var without = objectMapper.readTree(sender.payload(message));

        assertThat(withBadge.get("badge").asInt()).isEqualTo(3);
        assertThat(withBadge.get("title").asText()).isEqualTo("Ana");
        assertThat(without.get("badge").isNull()).isTrue();
    }

    @Test
    void aButtonGoesInThePayload_onlyWhenThePushHasOne() throws Exception {
        WebPushSender sender = sender(3000);
        var button = new io.github.yagogefaell.asaltamontes.push.service.PushMessage.Action("skip-week", "Esta semana no puedo",
                "/events/e1?week=skip");

        var with = objectMapper.readTree(sender.payload(message.withAction(button).withBadge(1)));
        var without = objectMapper.readTree(sender.payload(message));

        assertThat(with.get("actions")).hasSize(1);
        assertThat(with.get("actions").get(0).get("action").asText()).isEqualTo("skip-week");
        assertThat(with.get("actions").get(0).get("title").asText()).isEqualTo("Esta semana no puedo");
        assertThat(with.get("actions").get(0).get("url").asText()).isEqualTo("/events/e1?week=skip");
        assertThat(with.get("badge").asInt()).isEqualTo(1);
        assertThat(without.has("actions")).isFalse();
    }

    @Test
    void reusesTheVapidTokenOfAnOrigin() throws Exception {
        service.respond(201);
        service.respond(201);
        WebPushSender sender = sender(3000);

        sender.send(target, message);
        sender.send(target, message);

        String first = service.requests.get(0).header("authorization");
        assertThat(service.requests.get(1).header("authorization")).isEqualTo(first);
    }

    @Test
    void theServiceSaysTheSubscriptionIsGone_404And410() throws Exception {
        service.respond(410);
        service.respond(404);

        assertThat(sender(3000).send(target, message)).isEqualTo(Result.GONE);
        assertThat(sender(3000).send(target, message)).isEqualTo(Result.GONE);
    }

    @Test
    void otherAnswersAreFailuresAndNeverRetriedInALoop() throws Exception {
        for (int status : new int[] {400, 401, 403, 413, 429, 500, 503}) {
            service.respond(status);
        }
        for (int i = 0; i < 7; i++) {
            assertThat(sender(3000).send(target, message)).isEqualTo(Result.FAILED);
        }
        assertThat(service.requests).hasSize(7);
    }

    @Test
    void redirectsAreNotFollowed() throws Exception {
        service.respond(307);

        assertThat(sender(3000).send(target, message)).isEqualTo(Result.FAILED);
        assertThat(service.requests).hasSize(1);
        assertThat(openedFor).hasSize(1);
    }

    @Test
    void aHostThatResolvesToAnInternalAddressIsNeverContacted() throws Exception {
        for (String internal : new String[] {"127.0.0.1", "10.1.2.3", "192.168.0.7", "169.254.169.254", "::1", "fd00::5"}) {
            dns.set(new InetAddress[] {InetAddress.getByName(internal)});
            assertThat(sender(3000).send(target, message)).as(internal).isEqualTo(Result.FAILED);
        }
        // One internal record among public ones is enough to refuse it
        dns.set(new InetAddress[] {PUBLIC_IP, ip(10, 0, 0, 1)});
        assertThat(sender(3000).send(target, message)).isEqualTo(Result.FAILED);
        assertThat(openedFor).isEmpty();
    }

    @Test
    void aHostThatDoesNotResolveIsAFailureNotARemoval() throws Exception {
        WebPushSender sender = new WebPushSender(key(vapid.getPublic()), privateKey(vapid), "mailto:contacto@asaltamontes.test",
                objectMapper, transport(3000), host -> {
                    throw new java.net.UnknownHostException(host);
                });

        assertThat(sender.send(target, message)).isEqualTo(Result.FAILED);
        assertThat(openedFor).isEmpty();
    }

    /** BUG-137: a resolver that hangs costs at most the lookup timeout, not the one of the system. */
    @Test
    void aLookupThatHangsIsAFailureWithinItsTimeout() throws Exception {
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        WebPushSender sender = new WebPushSender(key(vapid.getPublic()), privateKey(vapid), "mailto:contacto@asaltamontes.test",
                objectMapper, transport(3000), host -> {
                    try {
                        release.await();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return dns.get();
                }, Duration.ofMillis(200));

        long start = System.nanoTime();
        try {
            PushSender.Outcome outcome = sender.deliver(target, message);

            assertThat(outcome.result()).isEqualTo(Result.FAILED);
            assertThat(outcome.reason()).isEqualTo("DNS");
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
            assertThat(openedFor).isEmpty();
        } finally {
            release.countDown();
        }
    }

    @Test
    void anEndpointOutsideTheAllowListIsDroppedWithoutResolvingNorConnecting() throws Exception {
        for (String endpoint : new String[] {"https://evil.example.com/push/1", "http://fcm.googleapis.com/fcm/send/1",
                "https://127.0.0.1/x", "https://fcm.googleapis.com:8443/x", "https://localhost/x"}) {
            PushTarget bad = new PushTarget(PushChannel.WEB_PUSH, endpoint, target.p256dh(), target.auth());
            assertThat(sender(3000).send(bad, message)).as(endpoint).isEqualTo(Result.GONE);
        }
        assertThat(openedFor).isEmpty();
    }

    @Test
    void subscriptionKeysThatCannotEncryptAreGone() throws Exception {
        PushTarget badKey = new PushTarget(PushChannel.WEB_PUSH, ENDPOINT, B64.encodeToString(new byte[65]), target.auth());
        PushTarget notBase64 = new PushTarget(PushChannel.WEB_PUSH, ENDPOINT, "%%%", target.auth());
        PushTarget noAuth = new PushTarget(PushChannel.WEB_PUSH, ENDPOINT, target.p256dh(), null);

        assertThat(sender(3000).send(badKey, message)).isEqualTo(Result.GONE);
        assertThat(sender(3000).send(notBase64, message)).isEqualTo(Result.GONE);
        assertThat(sender(3000).send(noAuth, message)).isEqualTo(Result.GONE);
        assertThat(openedFor).isEmpty();
    }

    @Test
    void aServiceThatDoesNotAnswerTimesOut() throws Exception {
        service.respond(-1); // reads the request and stays silent

        long start = System.nanoTime();
        Result result = sender(300).send(target, message);

        assertThat(result).isEqualTo(Result.FAILED);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
    }

    @Test
    void aServiceThatDripsBytesIsCutAtTheAbsoluteDeadline() throws Exception {
        service.respondDrip();
        PinnedHttpsTransport slow = new PinnedHttpsTransport((address, host, port) -> new Socket(InetAddress.getLoopbackAddress(), service.port()), 5_000, 700);
        WebPushSender sender = new WebPushSender(key(vapid.getPublic()), privateKey(vapid), "mailto:contacto@asaltamontes.test",
                objectMapper, slow, host -> dns.get());

        long start = System.nanoTime();
        Result result = sender.send(target, message);

        assertThat(result).isEqualTo(Result.FAILED);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    void aServiceThatSendsGarbageIsAFailure() throws Exception {
        service.respondRaw("NOT HTTP\r\n\r\n");

        assertThat(sender(3000).send(target, message)).isEqualTo(Result.FAILED);
    }

    @Test
    void withoutKeysItIsOff_withOnlyOneItRefusesToStart_andWithKeysThatAreNotAPairToo() throws Exception {
        WebPushSender off = new WebPushSender("", "", "", objectMapper);
        assertThat(off.isEnabled()).isFalse();
        assertThat(off.send(target, message)).isEqualTo(Result.FAILED);

        String subject = "mailto:contacto@asaltamontes.test";
        assertThatThrownBy(() -> new WebPushSender(key(vapid.getPublic()), "", subject, objectMapper)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new WebPushSender("", privateKey(vapid), subject, objectMapper)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new WebPushSender(key(keyPair().getPublic()), privateKey(vapid), subject, objectMapper))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("not valid");
        assertThatThrownBy(() -> new WebPushSender("not-a-key", privateKey(vapid), subject, objectMapper)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new WebPushSender(key(vapid.getPublic()), privateKey(vapid), "contacto@x.org", objectMapper))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("WEB_PUSH_SUBJECT");
        assertThat(sender(3000).isEnabled()).isTrue();
        assertThat(sender(3000).channel()).isEqualTo(PushChannel.WEB_PUSH);
    }

    @Test
    void theTopicIsShortAndStablePerTag() {
        assertThat(WebPushSender.topic("chat:1")).isEqualTo(WebPushSender.topic("chat:1")).hasSize(24);
        assertThat(WebPushSender.topic("chat:1")).isNotEqualTo(WebPushSender.topic("chat:2"));
    }

    @Test
    void theTargetDoesNotPrintItsToken() {
        assertThat(target.toString()).doesNotContain("fcm").doesNotContain(target.p256dh());
    }

    /** T49c: the status, the push service and the reason of the response reach the caller (they were lost before). */
    @Test
    void deliverReportsTheStatusTheServiceAndTheReasonOfTheBody() throws Exception {
        service.respondRaw("HTTP/1.1 403 Forbidden\r\nContent-Type: application/json\r\nContent-Length: 25\r\nConnection: close\r\n\r\n"
                + "{\"reason\":\"BadJwtToken\"}");
        service.respond(201);
        service.respondRaw("HTTP/1.1 410 Gone\r\nContent-Length: 14\r\n\r\n{\"reason\":\"Gone\"}");
        service.respond(503);
        WebPushSender sender = sender(3000);

        PushSender.Outcome rejected = sender.deliver(target, message);
        PushSender.Outcome ok = sender.deliver(target, message);
        PushSender.Outcome gone = sender.deliver(target, message);
        PushSender.Outcome down = sender.deliver(target, message);

        assertThat(rejected).isEqualTo(new PushSender.Outcome(Result.FAILED, 403, "fcm.googleapis.com", "BadJwtToken"));
        assertThat(ok).isEqualTo(new PushSender.Outcome(Result.DELIVERED, 201, "fcm.googleapis.com", null));
        assertThat(gone.result()).isEqualTo(Result.GONE);
        assertThat(gone.status()).isEqualTo(410);
        assertThat(gone.reason()).isEqualTo("Gone");
        assertThat(down.status()).isEqualTo(503);
        assertThat(down.reason()).isNull();
        // Never the full endpoint
        assertThat(rejected.toString()).doesNotContain("abc123").doesNotContain("/fcm/send");
    }

    @Test
    void failuresWithoutAnswerCarryOnlyAGenericCode_neverAnExceptionName_andOddStatusesAreRefused() throws Exception {
        service.respond(-1); // silent: times out
        service.respondRaw("HTTP/1.1 999 X\r\n\r\n");
        service.respondRaw("HTTP/1.1 99 X\r\n\r\n");

        PushSender.Outcome timeout = sender(300).deliver(target, message);
        PushSender.Outcome oddHigh = sender(3000).deliver(target, message);
        PushSender.Outcome oddLow = sender(3000).deliver(target, message);

        assertThat(timeout.reason()).isEqualTo("TIMEOUT");
        assertThat(oddHigh).isEqualTo(new PushSender.Outcome(Result.FAILED, 0, "fcm.googleapis.com", "NETWORK"));
        assertThat(oddLow.status()).isZero();
        assertThat(timeout.reason() + oddHigh.reason()).doesNotContain("Exception");
        dns.set(new InetAddress[] {ip(10, 0, 0, 1)});
        assertThat(sender(3000).deliver(target, message).reason()).isEqualTo("DNS");
    }

    @Test
    void theReasonIsBoundedAndPrintableAndAHostileSubdomainDoesNotBecomeATag() {
        assertThat(WebPushSender.reasonOf("x".repeat(500))).hasSize(200);
        assertThat(WebPushSender.reasonOf("<html>\r\n\u0007 oops\n</html>")).isEqualTo("<html> oops </html>");
        assertThat(WebPushSender.reasonOf("  ")).isNull();
        assertThat(io.github.yagogefaell.asaltamontes.push.service.PushDeviceService.pushServiceOf("https://web.push.apple.com/Qx"))
                .isEqualTo("push.apple.com");
        assertThat(io.github.yagogefaell.asaltamontes.push.service.PushDeviceService.pushServiceOf("https://attacker123.fcm.googleapis.com/x"))
                .isEqualTo("fcm.googleapis.com");
        assertThat(io.github.yagogefaell.asaltamontes.push.service.PushDeviceService.pushServiceOf("https://evil.example.com/x"))
                .isEqualTo("other");
    }

    @Test
    void theVapidSubjectMustBeAWellFormedMailtoOrHttpsUrl() {
        for (String bad : new String[] {"mailto:", "mailto:nobody", "mailto:a@b", "mailto:a b@x.org", "mailto:@x.org",
                "https://", "https:///x", "https://user@host.example.org/x", "https://localhost", "http://x.org", ""}) {
            assertThatThrownBy(() -> WebPushSender.requireValidSubject(bad)).as(bad).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("WEB_PUSH_SUBJECT");
        }
        WebPushSender.requireValidSubject("mailto:contacto@asaltamontes.org");
        WebPushSender.requireValidSubject("https://asaltamontes.org/contacto");
        // A placeholder domain starts (with a warning in the log) instead of refusing
        WebPushSender.requireValidSubject("mailto:admin@example.com");
    }

    // ---- helpers ----

    private WebPushSender sender(int readTimeoutMs) throws Exception {
        return new WebPushSender(key(vapid.getPublic()), privateKey(vapid), "mailto:contacto@asaltamontes.test", objectMapper,
                transport(readTimeoutMs), host -> dns.get());
    }

    private PinnedHttpsTransport transport(int readTimeoutMs) {
        return new PinnedHttpsTransport((address, host, port) -> {
            openedFor.add(host + ":" + port);
            connectedTo.add(address);
            return new Socket(InetAddress.getLoopbackAddress(), service.port());
        }, readTimeoutMs);
    }

    private static KeyPair keyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return generator.generateKeyPair();
    }

    private static String key(KeyPair pair) {
        return key(pair.getPublic());
    }

    private static String key(java.security.PublicKey publicKey) {
        return B64.encodeToString(WebPushEncryption.encodePublic((ECPublicKey) publicKey));
    }

    private static String privateKey(KeyPair pair) {
        byte[] raw = ((java.security.interfaces.ECPrivateKey) pair.getPrivate()).getS().toByteArray();
        byte[] fixed = new byte[32];
        System.arraycopy(raw, Math.max(0, raw.length - 32), fixed, Math.max(0, 32 - raw.length), Math.min(32, raw.length));
        return B64.encodeToString(fixed);
    }

    private static InetAddress ip(int a, int b, int c, int d) {
        try {
            return InetAddress.getByAddress(new byte[] {(byte) a, (byte) b, (byte) c, (byte) d});
        } catch (java.net.UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A push service on a local port: answers each connection with the next status it was told. */
    private static final class FakePushService implements AutoCloseable {

        record Request(String requestLine, Map<String, String> headers, byte[] body) {
            String header(String name) {
                return headers.get(name.toLowerCase());
            }
        }

        final List<Request> requests = new CopyOnWriteArrayList<>();
        private final ServerSocket server;
        private final List<String> answers = new CopyOnWriteArrayList<>();
        private final Thread thread;
        private volatile boolean closed;

        FakePushService() throws IOException {
            server = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
            thread = new Thread(this::serve, "fake-push-service");
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return server.getLocalPort();
        }

        void respond(int status) {
            answers.add(status < 0 ? "" : "HTTP/1.1 " + status + " X\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");
        }

        void respondDrip() {
            answers.add("DRIP");
        }

        void respondRaw(String raw) {
            answers.add(raw);
        }

        private void serve() {
            int served = 0;
            while (!closed) {
                try (Socket socket = server.accept()) {
                    Request request = read(socket.getInputStream());
                    requests.add(request);
                    String answer = served < answers.size() ? answers.get(served) : "HTTP/1.1 201 Created\r\n\r\n";
                    served++;
                    if (answer.isEmpty()) {
                        Thread.sleep(2_000);
                        continue;
                    }
                    OutputStream out = socket.getOutputStream();
                    if (answer.equals("DRIP")) {
                        for (int i = 0; i < 40; i++) {
                            out.write('H');
                            out.flush();
                            Thread.sleep(200);
                        }
                        continue;
                    }
                    out.write(answer.getBytes(StandardCharsets.US_ASCII));
                    out.flush();
                } catch (IOException | InterruptedException e) {
                    if (closed) {
                        return;
                    }
                }
            }
        }

        private static Request read(InputStream in) throws IOException {
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int matched = 0;
            while (matched < 4) {
                int b = in.read();
                if (b == -1) {
                    throw new IOException("closed");
                }
                head.write(b);
                matched = (b == "\r\n\r\n".charAt(matched)) ? matched + 1 : (b == '\r' ? 1 : 0);
            }
            String[] lines = head.toString(StandardCharsets.US_ASCII).split("\r\n");
            Map<String, String> headers = new java.util.HashMap<>();
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                if (colon > 0) {
                    headers.put(lines[i].substring(0, colon).trim().toLowerCase(), lines[i].substring(colon + 1).trim());
                }
            }
            int length = Integer.parseInt(headers.getOrDefault("content-length", "0"));
            byte[] body = in.readNBytes(length);
            return new Request(lines[0], headers, body);
        }

        @Override
        public void close() throws IOException {
            closed = true;
            server.close();
        }
    }
}
