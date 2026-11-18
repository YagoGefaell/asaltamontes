package io.github.yagogefaell.asaltamontes.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;

/** The push switches that are not a notification type (T42d). A missing row means both are on. Written with an upsert. */
@Entity
@Getter
@Table(name = "push_preferences")
public class PushPreference {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "chat_messages", nullable = false)
    private boolean chatMessages;

    @Column(name = "show_preview", nullable = false)
    private boolean showPreview;
}
