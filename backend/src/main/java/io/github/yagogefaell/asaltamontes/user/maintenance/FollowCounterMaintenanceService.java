package io.github.yagogefaell.asaltamontes.user.maintenance;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;

@Service
public class FollowCounterMaintenanceService {

    private static final int BATCH_SIZE = 1000;

    private final UserProfileRepository userProfileRepository;

    private final TransactionTemplate tx;

    public FollowCounterMaintenanceService(UserProfileRepository userProfileRepository, TransactionTemplate tx) {
        this.userProfileRepository = userProfileRepository;
        this.tx = tx;
    }

    @Scheduled(cron = "0 0 4 * * *")
    public void recountCountersInBatches() {

        int page = 0;
        Page<Long> ids;

        do {
            ids = userProfileRepository.findUserIds(PageRequest.of(page++, BATCH_SIZE));

            if (!ids.isEmpty()) {
                recountBatch(ids.getContent());
            }

        } while (!ids.isEmpty());
    }

    /** One transaction per batch. Not {@code @Transactional}: it is called from this same bean, so the proxy would not apply (BUG-006). */
    private void recountBatch(List<Long> ids) {
        tx.executeWithoutResult(status -> {
            userProfileRepository.recountFollowersByIds(ids);
            userProfileRepository.recountFollowingByIds(ids);
        });
    }
}