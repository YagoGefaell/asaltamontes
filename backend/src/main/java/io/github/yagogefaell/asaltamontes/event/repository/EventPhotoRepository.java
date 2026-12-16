package io.github.yagogefaell.asaltamontes.event.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.event.domain.EventPhoto;
import io.github.yagogefaell.asaltamontes.user.repository.ActiveAccount;

public interface EventPhotoRepository extends JpaRepository<EventPhoto, Long> {

    /** A photo of the gallery, as the list returns it (without who uploaded it: the card never names anyone). */
    record PhotoRow(UUID mediaId, Integer width, Integer height, boolean mine, java.time.Instant createdAt) {
    }

    /**
     * The gallery of an event, newest first: photos of active accounts, and none of someone she blocked or who blocked her
     * (BUG-069, as in the list of attendees).
     */
    @Query(value = """
        SELECT new io.github.yagogefaell.asaltamontes.event.repository.EventPhotoRepository$PhotoRow(
            ph.mediaId, m.width, m.height, CASE WHEN ph.uploaderId = :viewerId THEN true ELSE false END, ph.createdAt)
        FROM EventPhoto ph JOIN Media m ON m.id = ph.mediaId JOIN UserAccount u ON u.id = ph.uploaderId
        WHERE ph.eventId = :eventId AND """ + ActiveAccount.U + """
          AND (u.id = :viewerId OR NOT EXISTS (
              SELECT 1 FROM UserBlock bl
              WHERE (bl.blocker.id = :viewerId AND bl.blocked.id = u.id)
                 OR (bl.blocked.id = :viewerId AND bl.blocker.id = u.id)
          ))
        ORDER BY ph.createdAt DESC, ph.id DESC
        """,
        countQuery = """
        SELECT COUNT(ph) FROM EventPhoto ph JOIN UserAccount u ON u.id = ph.uploaderId
        WHERE ph.eventId = :eventId AND """ + ActiveAccount.U + """
          AND (u.id = :viewerId OR NOT EXISTS (
              SELECT 1 FROM UserBlock bl
              WHERE (bl.blocker.id = :viewerId AND bl.blocked.id = u.id)
                 OR (bl.blocked.id = :viewerId AND bl.blocker.id = u.id)
          ))
        """)
    Page<PhotoRow> findGallery(@Param("eventId") Long eventId, @Param("viewerId") Long viewerId, Pageable pageable);

    long countByEventIdAndUploaderId(Long eventId, Long uploaderId);

    Optional<EventPhoto> findByMediaId(UUID mediaId);

    Optional<EventPhoto> findByEventIdAndMediaId(Long eventId, UUID mediaId);
}
