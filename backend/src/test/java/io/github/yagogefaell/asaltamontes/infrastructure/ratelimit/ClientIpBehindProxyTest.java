package io.github.yagogefaell.asaltamontes.infrastructure.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.autoconfigure.web.embedded.TomcatWebServerFactoryCustomizer;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.PropertiesPropertySourceLoader;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServer;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * BUG-084 / BUG-041: with the prod settings request.getRemoteAddr() (what AuthRateLimitFilter keys on) is the client IP that
 * nginx puts in X-Forwarded-For. The peer here is loopback, a trusted proxy like the nginx container on the compose network.
 * The strategy is read from application-prod.properties, so reverting it to "framework" (which leaves the proxy's address) fails this test.
 */
class ClientIpBehindProxyTest {

    @Test
    void remoteAddrIsTheForwardedClientIp_whenThePeerIsATrustedProxy() throws Exception {
        assertThat(callAndGetRemoteAddr("203.0.113.9", null)).isEqualTo("203.0.113.9");
    }

    @Test
    void forwardedHeaderIsIgnored_whenThePeerIsNotATrustedProxy() throws Exception {
        // TRUSTED_PROXIES narrowed to an address that is not the test client (loopback): a fake X-Forwarded-For must not count
        assertThat(callAndGetRemoteAddr("203.0.113.9", "172\\.20\\.0\\.2")).isIn("127.0.0.1", "0:0:0:0:0:0:0:1");
    }

    @Test
    void remoteAddrIsThePeer_whenThereIsNoForwardedHeader() throws Exception {
        assertThat(callAndGetRemoteAddr(null, null)).isIn("127.0.0.1", "0:0:0:0:0:0:0:1");
    }

    private String callAndGetRemoteAddr(String forwardedFor, String trustedProxies) throws IOException, InterruptedException {
        StandardEnvironment env = new StandardEnvironment();
        MutablePropertySources sources = env.getPropertySources();
        new PropertiesPropertySourceLoader().load("prod", new ClassPathResource("application-prod.properties"))
                .forEach(sources::addFirst);
        if (trustedProxies != null) {
            sources.addFirst(new MapPropertySource("override", Map.of("TRUSTED_PROXIES", trustedProxies)));
        }
        ServerProperties serverProperties = new Binder(ConfigurationPropertySources.from(sources), new PropertySourcesPlaceholdersResolver(env))
                .bind("server", ServerProperties.class).get();

        TomcatServletWebServerFactory factory = new TomcatServletWebServerFactory(0);
        new TomcatWebServerFactoryCustomizer(env, serverProperties).customize(factory);

        WebServer server = factory.getWebServer(ctx -> ctx.addServlet("echo", new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
                resp.getWriter().write(req.getRemoteAddr());
            }
        }).addMapping("/*"));
        server.start();
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getPort() + "/"));
            if (forwardedFor != null) {
                request.header("X-Forwarded-For", forwardedFor);
            }
            return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString()).body();
        } finally {
            server.stop();
        }
    }
}
