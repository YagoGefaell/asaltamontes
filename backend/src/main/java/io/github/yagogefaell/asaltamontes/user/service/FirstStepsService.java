package io.github.yagogefaell.asaltamontes.user.service;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.UserNotFoundException;
import io.github.yagogefaell.asaltamontes.user.dto.FirstStepsDto;
import io.github.yagogefaell.asaltamontes.user.repository.FirstStepsRow;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;
import lombok.RequiredArgsConstructor;

/**
 * «Primeros pasos» on her profile (T86a, T101, D-069): put a photo, write a bio, put your zone, join a community, sign up
 * to an event. Only for new users (no event yet, or an account younger than {@link #NEW_ACCOUNT_DAYS} days); it goes
 * away for good when she has done the 5 steps or closed it, on every device.
 */
@Service
@RequiredArgsConstructor
public class FirstStepsService {

    static final int NEW_ACCOUNT_DAYS = 30;

    private final UserProfileRepository userProfileRepository;

    @Transactional(readOnly = true)
    public FirstStepsDto get(long userId) {
        FirstStepsRow row = userProfileRepository.findFirstSteps(userId, LocalDateTime.now().minusDays(NEW_ACCOUNT_DAYS))
                .orElseThrow(() -> new UserNotFoundException(userId));
        boolean allDone = row.getPhoto() && row.getBio() && row.getZone() && row.getCommunity() && row.getEvent();
        boolean isNew = !row.getEvent() || row.getRecent();
        boolean visible = !row.getDismissed() && !allDone && isNew;
        return new FirstStepsDto(visible, row.getPhoto(), row.getBio(), row.getZone(), row.getCommunity(), row.getEvent());
    }

    /** She closed the card: it does not come back. Closing it again keeps the first date. */
    @Transactional
    public void dismiss(long userId) {
        userProfileRepository.dismissFirstSteps(userId);
    }
}
