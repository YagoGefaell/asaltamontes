package io.github.yagogefaell.asaltamontes.message.domain;

import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import java.time.LocalDateTime;

@Entity
// Bulk statements (last message, unread counters) change columns behind the entity: write only what it changed
@org.hibernate.annotations.DynamicUpdate
@NoArgsConstructor
@Getter
@Setter
@Table(
    name = "conversation_participants",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_conversation_user", 
            columnNames = {"conversation_id", "user_id"}
        )
    }
)
public class ConversationParticipant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ParticipantRole role = ParticipantRole.MEMBER;

    @Column(name = "unread_count", nullable = false)
    private int unreadCount = 0;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private LocalDateTime joinedAt = OpaqueCursor.truncate(LocalDateTime.now());

    // T55c (D-049): muted until this moment (9999-12-31 = for good); null or past = not muted
    @Column(name = "muted_until")
    private java.time.Instant mutedUntil;

    // T130a (D-083): her side of a private chat a stranger opened; null = an ordinary chat
    @Enumerated(EnumType.STRING)
    @Column(name = "request_state", length = 10)
    private RequestState requestState;

    // When the request started (PENDING) or when she deleted it (DELETED); null with no request
    @Column(name = "request_at")
    private LocalDateTime requestAt;

    // T130a: whoever sent this PENDING request already used her one message (deleting it does not give it back)
    @Column(name = "request_message_sent", nullable = false)
    private boolean requestMessageSent = false;
}
