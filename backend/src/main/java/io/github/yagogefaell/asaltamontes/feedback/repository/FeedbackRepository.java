package io.github.yagogefaell.asaltamontes.feedback.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.feedback.domain.Feedback;
import io.github.yagogefaell.asaltamontes.feedback.domain.FeedbackStatus;
import io.github.yagogefaell.asaltamontes.feedback.dto.AdminFeedbackDto;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    String ROW = """
            select new io.github.yagogefaell.asaltamontes.feedback.dto.AdminFeedbackDto(f.publicId, f.category, f.message,
                f.pageUrl, f.userAgent, f.status, f.createdAt, u.username)
            from Feedback f left join UserAccount u on u.id = f.userId
            where f.status in :statuses
            """;

    @Query(ROW + " order by f.createdAt desc, f.publicId desc")
    List<AdminFeedbackDto> firstPage(@Param("statuses") Collection<FeedbackStatus> statuses, Limit limit);

    @Query(ROW + " and (f.createdAt < :at or (f.createdAt = :at and f.publicId < :after)) order by f.createdAt desc, f.publicId desc")
    List<AdminFeedbackDto> pageBefore(@Param("statuses") Collection<FeedbackStatus> statuses, @Param("at") Instant at,
                                      @Param("after") UUID after, Limit limit);

    /** Idempotent: marking as seen something already seen is fine. Returns 0 only when it does not exist. */
    @Modifying
    @Query("update Feedback f set f.status = io.github.yagogefaell.asaltamontes.feedback.domain.FeedbackStatus.SEEN where f.publicId = :id")
    int markSeen(@Param("id") UUID id);
}
