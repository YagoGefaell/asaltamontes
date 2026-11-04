package io.github.yagogefaell.asaltamontes.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.yagogefaell.asaltamontes.auth.domain.AccountTokenPurpose;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-084: concurrent issue() for the same user and purpose must not fail on the unique constraint. */
class AccountTokenServiceIT extends AbstractIntegrationTest {

    @Autowired private AccountTokenService tokens;

    @Test
    void concurrentIssues_neverFail_andLeaveExactlyOneLiveToken() throws Exception {
        UserAccount ana = testData.createUser();
        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<String> task = () -> {
                    go.await();
                    return tokens.issue(ana, AccountTokenPurpose.VERIFY_EMAIL, Duration.ofHours(1));
                };
                results.add(pool.submit(task));
            }
            go.countDown();

            List<String> issued = new ArrayList<>();
            for (Future<String> f : results) {
                issued.add(f.get()); // rethrows any DataIntegrityViolationException
            }

            // Exactly one of them is still valid: the last one to commit replaced the rest
            long valid = issued.stream().filter(t -> tokens.consume(t, AccountTokenPurpose.VERIFY_EMAIL).isPresent()).count();
            assertThat(valid).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
