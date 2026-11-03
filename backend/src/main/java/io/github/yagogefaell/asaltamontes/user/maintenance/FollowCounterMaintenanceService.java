package io.github.yagogefaell.asaltamontes.user.maintenance;

import java.util.List;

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
        recountCountersInBatches(BATCH_SIZE);
    }

    /**
     * Walks every profile by id (keyset). Offset paging over an unordered query skipped rows: each batch updates its
     * rows, Postgres moves them in the heap and the next OFFSET page no longer lines up (BUG-92).
     */
    public void recountCountersInBatches(int batchSize) {
        long lastId = 0;
        List<Long> ids;

        while (!(ids = userProfileRepository.findUserIdsAfter(lastId, PageRequest.of(0, batchSize))).isEmpty()) {
            recountBatch(ids);
            lastId = ids.get(ids.size() - 1);
        }
    }

    /** One transaction per batch. Not {@code @Transactional}: it is called from this same bean, so the proxy would not apply (BUG-006). */
    private void recountBatch(List<Long> ids) {
        tx.executeWithoutResult(status -> {
            userProfileRepository.recountFollowersByIds(ids);
            userProfileRepository.recountFollowingByIds(ids);
        });
    }
}