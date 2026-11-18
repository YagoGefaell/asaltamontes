package io.github.yagogefaell.asaltamontes.infrastructure.sentry;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.ModelAndView;

import io.sentry.NoOpScopes;
import io.sentry.SentryOptions;
import io.sentry.spring.jakarta.SentryExceptionResolver;
import io.sentry.spring.jakarta.tracing.SpringMvcTransactionNameProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Sentry wiring (T27b, D-043). Active only with a non-blank {@code sentry.dsn}; without it nothing here exists
 * (see {@link SentryDisabledWithoutDsn}).
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnExpression("!'${sentry.dsn:}'.isBlank()")
public class SentryConfig {

    @Bean
    SentryOptions.BeforeSendCallback sentryEventScrubber() {
        return new SentryEventScrubber();
    }

    /**
     * Replaces the starter's resolver, which reports EVERY exception thrown by a controller, 4xx included (a 404, a
     * validation error, an access denied). Only unexpected errors are reported, explicitly, from
     * {@code GlobalExceptionHandler.handleGeneric}.
     */
    @Bean
    SentryExceptionResolver sentryExceptionResolver() {
        return new SentryExceptionResolver(NoOpScopes.getInstance(), new SpringMvcTransactionNameProvider(), 0) {
            @Override
            public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
                                                 Object handler, Exception ex) {
                return null;
            }
        };
    }
}
