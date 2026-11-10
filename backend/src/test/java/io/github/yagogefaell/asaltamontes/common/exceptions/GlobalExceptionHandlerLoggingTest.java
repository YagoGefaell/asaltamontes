package io.github.yagogefaell.asaltamontes.common.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class GlobalExceptionHandlerLoggingTest {

    @Test
    void integrityViolationLogsConstraintNameButNotRowValues() {
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            SQLException driver = new SQLException(
                    "duplicate key value violates unique constraint \"uq_users_username\"\n"
                            + "  Detail: Key (username)=(secretname) already exists.");
            var cause = new ConstraintViolationException("could not execute statement", driver, "uq_users_username");
            var ex = new DataIntegrityViolationException("could not execute statement", cause);

            ProblemDetail problem = new GlobalExceptionHandler()
                    .handleDataIntegrityViolation(ex, new MockHttpServletRequest("POST", "/auth/register"));

            assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
            String logged = appender.list.stream().map(ILoggingEvent::getFormattedMessage)
                    .reduce("", (a, b) -> a + b);
            assertThat(logged).contains("uq_users_username").doesNotContain("secretname");
        } finally {
            logger.detachAppender(appender);
        }
    }
}
