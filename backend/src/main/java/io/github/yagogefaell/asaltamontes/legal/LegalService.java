package io.github.yagogefaell.asaltamontes.legal;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;

import io.github.yagogefaell.asaltamontes.common.exceptions.TermsNotAcceptedException;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/** Acceptance of the terms at sign-up (T25c): checks the version sent against the one in force and stamps the account. */
@Service
@RequiredArgsConstructor
public class LegalService {

    private final LegalProperties properties;

    public String currentVersion() {
        return properties.getTermsVersion();
    }

    /** Throws when acceptance is required and {@code acceptedVersion} is missing or is not the version in force. */
    public void requireCurrent(String acceptedVersion) {
        if (!properties.isRequireAcceptance()) {
            return;
        }
        if (acceptedVersion == null || !acceptedVersion.trim().equals(properties.getTermsVersion())) {
            throw new TermsNotAcceptedException();
        }
    }

    /** Records what she accepted on the account being created, inside the same transaction. */
    public void stamp(UserAccount user, String acceptedVersion) {
        if (acceptedVersion == null || acceptedVersion.isBlank()) {
            return; // acceptance not required (test profile) and none sent: nothing to record
        }
        user.setTermsVersion(acceptedVersion.trim());
        user.setTermsAcceptedAt(LocalDateTime.now());
    }
}
