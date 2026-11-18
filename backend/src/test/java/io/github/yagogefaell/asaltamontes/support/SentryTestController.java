package io.github.yagogefaell.asaltamontes.support;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;

/** Endpoints that fail on purpose, to check what reaches Sentry (T27b). Only exist in the test context. */
@TestComponent
@RestController
public class SentryTestController {

    @GetMapping("/api/test-support/boom")
    public String boom(@RequestParam String who) {
        throw new IllegalStateException("could not process the request of " + who + " token=abc123");
    }

    @GetMapping("/api/test-support/not-found")
    public String notFound() {
        throw new NotFoundException("nothing here");
    }

    @GetMapping("/api/test-support/conflict")
    public String conflict() {
        throw new ConflictException("already exists");
    }

    @GetMapping("/api/test-support/denied")
    public String denied() {
        throw new AccessDeniedException("no");
    }
}
