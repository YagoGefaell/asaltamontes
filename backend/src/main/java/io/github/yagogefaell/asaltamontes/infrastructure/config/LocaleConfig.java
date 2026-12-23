package io.github.yagogefaell.asaltamontes.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;

import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;

/**
 * The language of a request (T131c, D-084): its {@code Accept-Language} among the supported ones, Spanish otherwise. Spring
 * MVC uses it for the Bean Validation messages; the rest of the texts go through {@link ServerMessages} with the same rule.
 */
@Configuration
public class LocaleConfig {

    /** The name replaces Spring Boot's own resolver. */
    @Bean(name = "localeResolver")
    public LocaleResolver localeResolver() {
        return ServerMessages.localeResolver();
    }
}
