package io.github.yagogefaell.asaltamontes.user.deletion;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.auth.service.AccountDeletionProperties;
import lombok.RequiredArgsConstructor;

/**
 * Hourly job that purges the accounts whose deletion grace period is over (T24c). Each account is its own transaction: one
 * that fails is logged and retried on the next run, and does not hold back the others. Not scheduled in tests (they call
 * {@link #purgeDue()}).
 */
@Component
@RequiredArgsConstructor
public class AccountPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(AccountPurgeJob.class);

    private final AccountPurgeService purgeService;
    private final AccountDeletionProperties properties;

    @Scheduled(cron = "${asaltamontes.account-deletion.purge-cron:0 20 * * * *}")
    public void run() {
        purgeDue();
    }

    /** One run; returns how many accounts were purged. */
    public int purgeDue() {
        int purged = 0;
        for (Long id : purgeService.due(properties.getPurgeBatchSize())) {
            try {
                if (purgeService.purge(id)) {
                    purged++;
                }
            } catch (RuntimeException e) {
                // The account stays pending and is tried again next run; nothing personal in the message
                log.error("Could not purge account {}", id, e);
            }
        }
        return purged;
    }
}
