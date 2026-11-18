package io.github.yagogefaell.asaltamontes.infrastructure.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import io.github.yagogefaell.asaltamontes.infrastructure.security.WebSocketJwtInterceptor;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /** Heartbeat interval asked of the client and offered to it. The nginx timeout of /ws-asaltamontes relies on it. */
    static final long HEARTBEAT_MS = 10_000;

    private final WebSocketJwtInterceptor jwtInterceptor;
    private final CorsProperties corsProperties;
    private final StompErrorHandler stompErrorHandler;
    private final TaskScheduler heartbeatScheduler;

    public WebSocketConfig(WebSocketJwtInterceptor jwtInterceptor, CorsProperties corsProperties, StompErrorHandler stompErrorHandler,
                           @Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler heartbeatScheduler) {
        this.heartbeatScheduler = heartbeatScheduler;
        this.jwtInterceptor = jwtInterceptor;
        this.corsProperties = corsProperties;
        this.stompErrorHandler = stompErrorHandler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws-asaltamontes")
                .setAllowedOrigins(corsProperties.getAllowedOrigins().toArray(String[]::new));
        registry.setErrorHandler(stompErrorHandler);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // Heartbeats both ways (T49a, BUG-143): a client that goes silent (iOS freezes a backgrounded PWA without closing
        // the socket) is dropped after three missed intervals (30-40 s) instead of an hour, so it stops counting as connected.
        registry.enableSimpleBroker("/queue", "/topic")
                .setHeartbeatValue(new long[] { HEARTBEAT_MS, HEARTBEAT_MS })
                .setTaskScheduler(heartbeatScheduler);
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(jwtInterceptor);
    }

}
