package io.github.yagogefaell.asaltamontes.community.service;

import java.time.Duration;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityCreationRuleDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountType;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;

/**
 * T83a (D-064.1): creating a community needs {@code minAccountDays} days of account and {@code minAttended} events she
 * went to (confirmed, T79). The administration and the verified accounts (T77) are exempt. She is told what is missing,
 * not just «no».
 */
@Component
public class CommunityCreationRule {

    private static final long DAY_SECONDS = Duration.ofDays(1).toSeconds();

    private final UserProfileRepository userProfileRepository;
    // Not final: CommunityCreationRuleIT sets them on the shared test context, where the rule is off for the other ITs
    private int minAccountDays;
    private int minAttended;

    public CommunityCreationRule(UserProfileRepository userProfileRepository,
            @Value("${asaltamontes.communities.create.min-account-days:28}") int minAccountDays,
            @Value("${asaltamontes.communities.create.min-attended:2}") int minAttended) {
        this.userProfileRepository = userProfileRepository;
        this.minAccountDays = minAccountDays;
        this.minAttended = minAttended;
    }

    /** What she still needs to create a community; {@code allowed} when nothing. */
    public CommunityCreationRuleDto check(UserAccount user) {
        if (isExempt(user)) {
            return new CommunityCreationRuleDto(true, 0, 0, null);
        }
        int daysLeft = daysLeft(user.getCreatedAt(), LocalDateTime.now());
        int attendedMissing = minAttended <= 0 ? 0
                : (int) Math.max(0, minAttended - userProfileRepository.countAttendedEvents(user.getId()));
        if (daysLeft == 0 && attendedMissing == 0) {
            return new CommunityCreationRuleDto(true, 0, 0, null);
        }
        return new CommunityCreationRuleDto(false, daysLeft, attendedMissing, reason(daysLeft, attendedMissing));
    }

    /** Throws with what is missing when she cannot create a community yet. */
    public void require(UserAccount user) {
        CommunityCreationRuleDto rule = check(user);
        if (!rule.allowed()) {
            throw new ForbiddenException(rule.reason());
        }
    }

    private static boolean isExempt(UserAccount user) {
        return user.getRole() == UserAccountRole.ADMIN
                || user.getAccountType() == UserAccountType.STAFF
                || user.getVerifiedAt() != null;
    }

    /** Whole days until the account is {@code minAccountDays} old, rounded up: 1 hour left is «1 día». */
    private int daysLeft(LocalDateTime createdAt, LocalDateTime now) {
        if (minAccountDays <= 0 || createdAt == null) {
            return 0;
        }
        long seconds = Duration.between(now, createdAt.plusDays(minAccountDays)).toSeconds();
        return seconds <= 0 ? 0 : (int) ((seconds + DAY_SECONDS - 1) / DAY_SECONDS);
    }

    static String reason(int daysLeft, int attendedMissing) {
        String days = daysLeft == 1 ? "dentro de 1 día" : "dentro de " + daysLeft + " días";
        String events = attendedMissing == 1
                ? "cuando confirmes que has ido a 1 quedada más"
                : "cuando confirmes que has ido a " + attendedMissing + " quedadas más";
        if (attendedMissing == 0) {
            return "Podrás crear una comunidad " + days;
        }
        if (daysLeft == 0) {
            return "Podrás crear una comunidad " + events;
        }
        return "Podrás crear una comunidad " + days + " y " + events;
    }
}
