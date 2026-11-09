package io.github.yagogefaell.asaltamontes.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "asaltamontes.jwt")
public class JwtProperties {

    private String secretKey;
    private long expiration;
    private long refreshExpiration;
    /** Life of the token that lets a new Google user finish her sign-up (BUG-112): 15 minutes. */
    private long googleSignupExpiration = 900_000;

    public String getSecretKey() {
        return secretKey;
    }

    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    public long getExpiration() {
        return expiration;
    }

    public void setExpiration(long expiration) {
        this.expiration = expiration;
    }

    public long getRefreshExpiration() {
        return refreshExpiration;
    }

    public void setRefreshExpiration(long refreshExpiration) {
        this.refreshExpiration = refreshExpiration;
    }

    public long getGoogleSignupExpiration() {
        return googleSignupExpiration;
    }

    public void setGoogleSignupExpiration(long googleSignupExpiration) {
        this.googleSignupExpiration = googleSignupExpiration;
    }
}
