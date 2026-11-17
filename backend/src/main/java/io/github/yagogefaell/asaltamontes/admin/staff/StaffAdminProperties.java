package io.github.yagogefaell.asaltamontes.admin.staff;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import lombok.Getter;
import lombok.Setter;

/**
 * Credentials of the hidden STAFF administration account (T45a, D-041), from the server's environment. Both empty:
 * no account is created. Deliberately not {@code @Data}: no {@code toString()} that could print the password.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "asaltamontes.staff")
public class StaffAdminProperties {

    private String adminUsername = "";
    private String adminPassword = "";

    public boolean isConfigured() {
        return !adminUsername.isBlank() || !adminPassword.isBlank();
    }
}
