package io.github.yagogefaell.asaltamontes.community.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.community.domain.ZoneRequest;
import io.github.yagogefaell.asaltamontes.community.dto.AdminZoneRequestDto;
import jakarta.persistence.LockModeType;

public interface ZoneRequestRepository extends JpaRepository<ZoneRequest, Long> {

    /** Row lock so two admins resolving the same request cannot both succeed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ZoneRequest r WHERE r.publicId = :publicId")
    Optional<ZoneRequest> lockByPublicId(@Param("publicId") UUID publicId);

    /** Pending queue, oldest first; the cursor is (createdAt, publicId) of the last row of the previous page. */
    @Query("""
        SELECT new io.github.yagogefaell.asaltamontes.community.dto.AdminZoneRequestDto(r.publicId, r.name, u.username, r.createdAt)
        FROM ZoneRequest r
        LEFT JOIN UserAccount u ON u.id = r.requestedById
        WHERE r.status = io.github.yagogefaell.asaltamontes.community.domain.ZoneRequest.Status.PENDING
          AND (r.createdAt > :at OR (r.createdAt = :at AND r.publicId > :publicId))
        ORDER BY r.createdAt ASC, r.publicId ASC
    """)
    List<AdminZoneRequestDto> pendingQueue(@Param("at") LocalDateTime at, @Param("publicId") UUID publicId, Limit limit);
}
