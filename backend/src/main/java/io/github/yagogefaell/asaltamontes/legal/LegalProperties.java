package io.github.yagogefaell.asaltamontes.legal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/**
 * asaltamontes.legal.* (T25c). {@code termsVersion} is the version of the legal texts in force; it must match the
 * {@code VERSION} in {@code frontend/src/features/legal}. Raise both together whenever a text changes.
 * {@code requireAcceptance} is true by default (fail closed); only the test profile turns it off.
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "asaltamontes.legal")
public class LegalProperties {

    private String termsVersion = "2026-11-17";
    private boolean requireAcceptance = true;
}
