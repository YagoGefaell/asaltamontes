package io.github.yagogefaell.asaltamontes.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

import io.github.yagogefaell.asaltamontes.infrastructure.security.JwtAuthFilter;
import io.github.yagogefaell.asaltamontes.infrastructure.security.SecurityProblemHandler;
import io.github.yagogefaell.asaltamontes.infrastructure.security.StaffAccessPolicy;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final AuthenticationProvider authenticationProvider;
    private final CorsConfigurationSource corsConfigurationSource;
    private final SecurityProblemHandler securityProblemHandler;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter, AuthenticationProvider authenticationProvider, CorsConfigurationSource corsConfigurationSource,
                          SecurityProblemHandler securityProblemHandler) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.authenticationProvider = authenticationProvider;
        this.corsConfigurationSource = corsConfigurationSource;
        this.securityProblemHandler = securityProblemHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        return http
                .csrf(customizer -> customizer.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/legal/versions").permitAll()
                        // T60a: a shared link of a public event works without a session (only what PublicEventDto has)
                        .requestMatchers(HttpMethod.GET, "/api/public/events/*", "/q/*").permitAll()
                        .requestMatchers("/ws-asaltamontes/**").permitAll()
                        .requestMatchers("/internal/media-auth").permitAll()
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        // Metrics (T27a): safe because the endpoint is only exposed in prod on the management port
                        // (8081, not published by docker-compose, never proxied by nginx); on the public port it does
                        // not exist. The management context goes through this chain (ActuatorIT: 401 without this rule).
                        .requestMatchers("/actuator/prometheus").permitAll()
                        // Authenticated; the hidden STAFF account (T45a) only reaches the administration panel
                        .anyRequest().access(new StaffAccessPolicy()))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(securityProblemHandler)
                        .accessDeniedHandler(securityProblemHandler))
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

}
