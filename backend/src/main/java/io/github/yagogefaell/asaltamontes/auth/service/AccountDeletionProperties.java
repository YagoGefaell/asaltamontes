package io.github.yagogefaell.asaltamontes.auth.service;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Getter;
import lombok.Setter;

/** Account deletion settings (asaltamontes.account-deletion.*, T24c). */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "asaltamontes.account-deletion")
public class AccountDeletionProperties {

    /** How long a deleted account waits, deactivated and hidden, before the purge; logging in again within it recovers the account (D-025). */
    private Duration gracePeriod = Duration.ofDays(14);
    /** Accounts the purge job handles per run (the rest wait for the next one). */
    private int purgeBatchSize = 20;
}
