package io.github.yagogefaell.asaltamontes.push.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushDevice;

public interface PushDeviceRepository extends JpaRepository<PushDevice, Long> {

    /** At most the per-user limit of rows, so no paging is needed. */
    List<PushDevice> findByUserIdOrderByLastUsedAtDescIdDesc(Long userId);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.publicId = :publicId AND d.userId = :userId")
    int deleteOwned(@Param("publicId") UUID publicId, @Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM PushDevice d WHERE d.channel = :channel AND d.token = :token AND d.userId = :userId")
    int deleteOwnedByToken(@Param("channel") PushChannel channel, @Param("token") String token, @Param("userId") Long userId);

    // Serialises the registrations of one user until the end of the transaction, so the limit cannot be exceeded
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(:key)) t", nativeQuery = true)
    int lockUser(@Param("key") long key);

    @Modifying
    @Query(value = """
        DELETE FROM push_devices WHERE id IN (
            SELECT id FROM push_devices WHERE user_id = :userId ORDER BY last_used_at DESC, id DESC OFFSET :max)
        """, nativeQuery = true)
    int trimToLimit(@Param("userId") Long userId, @Param("max") int max);
}
