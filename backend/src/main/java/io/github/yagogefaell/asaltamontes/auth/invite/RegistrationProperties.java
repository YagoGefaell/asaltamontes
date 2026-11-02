package io.github.yagogefaell.asaltamontes.auth.invite;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/** asaltamontes.registration.* (env REGISTRATION_MODE). The safe default is INVITE_ONLY; tests and the dev profile use OPEN. */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "asaltamontes.registration")
public class RegistrationProperties {

    private RegistrationMode mode = RegistrationMode.INVITE_ONLY;
}
