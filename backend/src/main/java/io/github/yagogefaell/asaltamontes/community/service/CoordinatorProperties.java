package io.github.yagogefaell.asaltamontes.community.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import lombok.Getter;
import lombok.Setter;

/** T76 (D-061.4): the association's own account, which may own a verified community without being designated. */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "asaltamontes.coordinators")
public class CoordinatorProperties {

    private String associationUsername = "asaltamontesfemale";

    public boolean isAssociation(String username) {
        return username != null && associationUsername != null && !associationUsername.isBlank()
                && associationUsername.trim().equalsIgnoreCase(username);
    }
}
