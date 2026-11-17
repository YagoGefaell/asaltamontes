package io.github.yagogefaell.asaltamontes.notification.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.notification.domain.PushPreference;

public interface PushPreferenceRepository extends JpaRepository<PushPreference, Long> {

    /** A null value leaves that switch as it is (D-020); with no row yet, it starts on. */
    @Modifying
    @Query(value = """
        INSERT INTO push_preferences (user_id, chat_messages, show_preview)
        VALUES (:userId, COALESCE(CAST(:chatMessages AS boolean), true), COALESCE(CAST(:showPreview AS boolean), true))
        ON CONFLICT (user_id) DO UPDATE SET
            chat_messages = COALESCE(CAST(:chatMessages AS boolean), push_preferences.chat_messages),
            show_preview = COALESCE(CAST(:showPreview AS boolean), push_preferences.show_preview)
        """, nativeQuery = true)
    void upsert(@Param("userId") Long userId, @Param("chatMessages") Boolean chatMessages,
                @Param("showPreview") Boolean showPreview);
}
