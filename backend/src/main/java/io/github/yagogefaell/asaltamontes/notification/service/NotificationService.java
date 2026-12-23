package io.github.yagogefaell.asaltamontes.notification.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.identifier.UuidV7;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.notification.domain.Notification;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationPreference;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationTargetType;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import io.github.yagogefaell.asaltamontes.notification.domain.PushPreference;
import io.github.yagogefaell.asaltamontes.notification.dto.ActorDto;
import io.github.yagogefaell.asaltamontes.notification.dto.MarkReadRequest;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationDto;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationPageDto;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationPreferencesDto;
import io.github.yagogefaell.asaltamontes.notification.dto.TargetDto;
import io.github.yagogefaell.asaltamontes.notification.dto.UpdatePreferencesRequest;
import io.github.yagogefaell.asaltamontes.notification.repository.ActorRow;
import io.github.yagogefaell.asaltamontes.notification.repository.BlockPair;
import io.github.yagogefaell.asaltamontes.notification.repository.NotificationPreferenceRepository;
import io.github.yagogefaell.asaltamontes.notification.repository.NotificationRepository;
import io.github.yagogefaell.asaltamontes.notification.repository.NotificationRow;
import io.github.yagogefaell.asaltamontes.notification.repository.PushPreferenceRepository;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import lombok.RequiredArgsConstructor;

/**
 * Creates, lists and marks notifications (T18). Creation is for the listener (after the originating transaction
 * committed); the rest backs {@code /api/notifications}.
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    public static final int DEFAULT_PAGE = 20;
    public static final int MAX_PAGE = 50;
    public static final int MAX_READ_IDS = 50;

    static final MessageKey NOT_FOUND = MessageKey.of("notification.notFound");
    private static final int INSERT_BATCH = 500;
    private static final java.time.Duration FOLLOW_COOLDOWN = java.time.Duration.ofHours(24);

    /** One notification to send to many recipients. */
    public record NewNotification(NotificationType type, Long actorId, NotificationTargetType targetType,
                                  String targetRef, Map<String, Object> payload) {
    }

    /** A created notification and who gets it over WebSocket (sessions are identified by user id). */
    public record Delivery(Long recipientId, NotificationDto notification) {
    }

    private record Slot(UUID publicId, Long recipientId) {
    }

    /** Internal ids of the latest actors of a group, in {@code payload}; stripped before anything leaves the API. */
    static final String RECENT_ACTORS = "recentActorIds";
    private static final int RECENT_KEPT = 3;

    /** The predicate and the list of types are those of {@code uk_notifications_group_unread} (V34, V45, V62). */
    private static final String GROUP_UPSERT = """
            WITH up AS (
            INSERT INTO notifications (public_id, recipient_id, actor_id, type, target_type, target_ref, payload, created_at, actor_count)
            SELECT t.public_id, t.recipient_id, ?, ?, ?, ?, ?::jsonb, ?, 1
            FROM unnest(?::uuid[], ?::bigint[]) AS t(public_id, recipient_id)
            ON CONFLICT (recipient_id, type, target_ref)
                WHERE read_at IS NULL
                  AND type IN ('EVENT_JOINED', 'POST_COMMENT', 'COMMUNITY_JOIN_REQUEST', 'NEW_FOLLOWER', 'POST_LIKED', 'COMMENT_LIKED',
                               'EVENT_FIRST_TIMER')
            DO UPDATE SET
                created_at = EXCLUDED.created_at,
                actor_id = EXCLUDED.actor_id,
                actor_count = notifications.actor_count + 1,
                payload = jsonb_set(notifications.payload || EXCLUDED.payload, '{recentActorIds}',
                    jsonb_build_array(EXCLUDED.actor_id) || (
                        SELECT COALESCE(jsonb_agg(e.v ORDER BY e.i), '[]'::jsonb) FROM (
                            SELECT v, i FROM jsonb_array_elements(COALESCE(notifications.payload->'recentActorIds', '[]'::jsonb))
                                WITH ORDINALITY AS o(v, i) ORDER BY i LIMIT 2) AS e))
            -- Someone already in the group never counts again while it is unread: checked against every actor of the
            -- group (notification_actors), not only the latest 3, or a few accounts taking turns at like/unlike would
            -- inflate the count and push the row up the bell (T55e, security-reviewer)
            WHERE NOT (COALESCE(notifications.payload->'recentActorIds', '[]'::jsonb) @> to_jsonb(EXCLUDED.actor_id))
              AND NOT EXISTS (SELECT 1 FROM notification_actors na
                              WHERE na.notification_id = notifications.id AND na.actor_id = EXCLUDED.actor_id)
            RETURNING id, public_id
            ), members AS (
                INSERT INTO notification_actors (notification_id, actor_id) SELECT id, ? FROM up ON CONFLICT DO NOTHING
            )
            SELECT public_id FROM up
            """;

    /** T117: the day of «the same day» is the one of the community, whatever the zone of the server. */
    private static final ZoneId DAY_ZONE = ZoneId.of("Europe/Madrid");

    /**
     * T117: a group she already read whose last action was today opens again (unread) when someone else does the same,
     * so the upsert that follows adds to it instead of starting a new row: one «Ana y 3 más…» a day, not one per visit
     * to the bell. Only her latest read group of the key; never if there is an unread one already (the upsert adds to
     * that) nor if the actor is already in it (unlike and like again must not make it unread with nothing new).
     * {@code n.read_at IS NOT NULL} on the outer row is rechecked after a concurrent reopen, which then skips it.
     */
    private static final String REOPEN_TODAY = """
            UPDATE notifications n SET read_at = NULL
            WHERE n.recipient_id = ANY(?::bigint[]) AND n.type = ? AND n.target_ref = ? AND n.read_at IS NOT NULL
              AND n.created_at >= ?
              AND n.id = (SELECT r.id FROM notifications r
                          WHERE r.recipient_id = n.recipient_id AND r.type = n.type AND r.target_ref = n.target_ref
                            AND r.read_at IS NOT NULL
                          ORDER BY r.created_at DESC, r.id DESC LIMIT 1)
              AND NOT EXISTS (SELECT 1 FROM notifications u
                              WHERE u.recipient_id = n.recipient_id AND u.type = n.type AND u.target_ref = n.target_ref
                                AND u.read_at IS NULL)
              AND NOT (COALESCE(n.payload->'recentActorIds', '[]'::jsonb) @> to_jsonb(?::bigint))
              AND NOT EXISTS (SELECT 1 FROM notification_actors na WHERE na.notification_id = n.id AND na.actor_id = ?)
            """;

    /** T117: recipients whose group read today already has the actor: nothing new to tell them today. */
    private static final String ALREADY_TOLD_TODAY = """
            SELECT DISTINCT n.recipient_id FROM notifications n
            WHERE n.recipient_id = ANY(?::bigint[]) AND n.type = ? AND n.target_ref = ? AND n.read_at IS NOT NULL
              AND n.created_at >= ?
              AND (COALESCE(n.payload->'recentActorIds', '[]'::jsonb) @> to_jsonb(?::bigint)
                   OR EXISTS (SELECT 1 FROM notification_actors na WHERE na.notification_id = n.id AND na.actor_id = ?))
            """;

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final PushPreferenceRepository pushPreferenceRepository;
    private final BlockService blockService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    /**
     * Inserts one row per recipient in batches, in its own transaction (after the commit of the action there is
     * none left). Leaves out: the actor herself, anyone with a block either way with the actor, a purged account (its
     * community posts stay, T38c, and nobody would ever read it), anyone who switched the type off, and what the
     * dedupe indexes reject (a second unread NEW_FOLLOWER from the same person).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<Delivery> create(NewNotification notification, Collection<Long> recipientIds) {
        Set<Long> recipients = new LinkedHashSet<>(recipientIds);
        if (notification.actorId() != null) {
            recipients.remove(notification.actorId());
            // T13: a block works both ways; the other side is never told, so nothing is created
            recipients.removeAll(blockService.blockedEitherWayAmong(notification.actorId(), recipients));
        }
        if (!recipients.isEmpty()) {
            // An account in its grace period may come back, so it still gets them; a purged one never will
            recipients.removeAll(jdbcTemplate.queryForList("SELECT id FROM users WHERE deleted_at IS NOT NULL AND id = ANY(?)",
                    Long.class, (Object) recipients.toArray(Long[]::new)));
        }
        if (!recipients.isEmpty()) {
            recipients.removeAll(preferenceRepository.findUserIdsWithTypeDisabled(notification.type(), recipients));
        }
        if ((notification.type() == NotificationType.NEW_FOLLOWER || notification.type() == NotificationType.FOLLOW_REQUEST)
                && notification.actorId() != null && !recipients.isEmpty()) {
            // Follow, read, unfollow, follow again must not become a way to ping someone over and over
            recipients.removeAll(notificationRepository.findRecipientsNotifiedBy(notification.actorId(),
                    notification.type(), recipients, Instant.now().minus(FOLLOW_COOLDOWN)));
        }
        if (recipients.isEmpty()) {
            return List.of();
        }
        if (notification.type() == NotificationType.EVENT_UPDATED) {
            // One unread "this event changed" per person and event: the newest replaces the previous
            notificationRepository.deleteUnread(notification.type(), notification.targetRef(), recipients);
        }
        if (notification.type() == NotificationType.COMMUNITY_EVENT_PUBLISHED
                && notification.payload() != null && notification.payload().get("communitySlug") instanceof String slug) {
            // T59d: a community that publishes several in a row leaves one unread notice per person, the newest
            notificationRepository.deleteUnreadCommunityEvent(slug, recipients);
        }

        Timestamp now = Timestamp.from(Instant.now().truncatedTo(ChronoUnit.MICROS));
        // Ascending ids: two concurrent batches lock the rows they share in the same order
        List<Slot> slots = new ArrayList<>(recipients.size());
        recipients.stream().sorted().forEach(r -> slots.add(new Slot(UuidV7.next(), r)));

        boolean grouped = notification.type().isGrouped() && notification.actorId() != null && notification.targetRef() != null;
        List<UUID> affected = grouped ? upsertGrouped(notification, slots, now) : insertPlain(notification, slots, now);
        if (affected.isEmpty()) {
            return List.of();
        }
        return toDtos(notificationRepository.findRowsByPublicIds(affected)).stream()
                .map(dto -> new Delivery(dto.recipientId(), dto.dto()))
                .toList();
    }

    /** ON CONFLICT DO NOTHING: the unique partial indexes are the dedupe; the update count says what was inserted. */
    private List<UUID> insertPlain(NewNotification notification, List<Slot> slots, Timestamp now) {
        String payload = json(notification.payload());
        int[][] counts = jdbcTemplate.batchUpdate("""
                INSERT INTO notifications (public_id, recipient_id, actor_id, type, target_type, target_ref, payload, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, ?)
                ON CONFLICT DO NOTHING
                """, slots, INSERT_BATCH, (statement, slot) -> {
                    statement.setObject(1, slot.publicId());
                    statement.setLong(2, slot.recipientId());
                    statement.setObject(3, notification.actorId());
                    statement.setString(4, notification.type().name());
                    statement.setString(5, notification.targetType() == null ? null : notification.targetType().name());
                    statement.setString(6, notification.targetRef());
                    statement.setString(7, payload);
                    statement.setTimestamp(8, now);
                });
        List<UUID> inserted = new ArrayList<>();
        int index = 0;
        for (int[] chunk : counts) {
            for (int count : chunk) {
                if (count > 0 || count == java.sql.Statement.SUCCESS_NO_INFO) {
                    inserted.add(slots.get(index).publicId());
                }
                index++;
            }
        }
        return inserted;
    }

    /**
     * T40c: one statement per chunk and no query per recipient. A recipient without an unread group gets a new row;
     * one with it gets {@code created_at} raised, the count incremented and the latest actors rotated (newest first,
     * at most 3), keeping the row's id. If the actor is already among the latest ones nothing changes (follow, unfollow,
     * follow again; the same person commenting twice). A group read today opens again first (T117, {@link #REOPEN_TODAY}).
     * Returns the public ids of the rows inserted or updated.
     */
    private List<UUID> upsertGrouped(NewNotification notification, List<Slot> slots, Timestamp now) {
        Map<String, Object> payloadMap = new LinkedHashMap<>(notification.payload() == null ? Map.of() : notification.payload());
        payloadMap.put(RECENT_ACTORS, List.of(notification.actorId()));
        String payload = json(payloadMap);
        Timestamp startOfToday = Timestamp.from(ZonedDateTime.ofInstant(now.toInstant(), DAY_ZONE).truncatedTo(ChronoUnit.DAYS).toInstant());
        // Unlike and like again after reading it the same day: no new row and no new ping
        Set<Long> toldToday = new LinkedHashSet<>(jdbcTemplate.queryForList(ALREADY_TOLD_TODAY, Long.class,
                (Object) slots.stream().map(Slot::recipientId).toArray(Long[]::new), notification.type().name(),
                notification.targetRef(), startOfToday, notification.actorId(), notification.actorId()));
        if (!toldToday.isEmpty()) {
            slots = slots.stream().filter(slot -> !toldToday.contains(slot.recipientId())).toList();
        }
        List<UUID> affected = new ArrayList<>();
        for (int from = 0; from < slots.size(); from += INSERT_BATCH) {
            List<Slot> chunk = slots.subList(from, Math.min(slots.size(), from + INSERT_BATCH));
            jdbcTemplate.update(connection -> {
                var statement = connection.prepareStatement(REOPEN_TODAY);
                statement.setArray(1, connection.createArrayOf("bigint", chunk.stream().map(Slot::recipientId).toArray()));
                statement.setString(2, notification.type().name());
                statement.setString(3, notification.targetRef());
                statement.setTimestamp(4, startOfToday);
                statement.setLong(5, notification.actorId());
                statement.setLong(6, notification.actorId());
                return statement;
            });
            affected.addAll(jdbcTemplate.query(connection -> {
                var statement = connection.prepareStatement(GROUP_UPSERT);
                statement.setLong(1, notification.actorId());
                statement.setString(2, notification.type().name());
                statement.setString(3, notification.targetType() == null ? null : notification.targetType().name());
                statement.setString(4, notification.targetRef());
                statement.setString(5, payload);
                statement.setTimestamp(6, now);
                statement.setArray(7, connection.createArrayOf("uuid", chunk.stream().map(Slot::publicId).toArray()));
                statement.setArray(8, connection.createArrayOf("bigint", chunk.stream().map(Slot::recipientId).toArray()));
                statement.setLong(9, notification.actorId());
                return statement;
            }, (rs, i) -> rs.getObject(1, UUID.class)));
        }
        return affected;
    }

    /** Newest first. {@code before} is an opaque cursor naming one of her own notifications (400 otherwise). */
    @Transactional(readOnly = true)
    public NotificationPageDto list(Long userId, String before, int limit) {
        int pageSize = Math.clamp(limit, 1, MAX_PAGE);
        OpaqueCursor cursor = OpaqueCursor.decode(before, OpaqueCursor.NOTIFICATION);
        List<UUID> ids;
        if (cursor == null) {
            ids = notificationRepository.findFirstPageIds(userId, pageSize + 1);
        } else {
            // The position comes from her own row, not from the token, which only names it
            Notification at = notificationRepository.findByPublicIdAndRecipientId(cursor.publicId(), userId)
                    .orElseThrow(() -> new BadRequestException(MessageKey.of("error.cursor.invalid")));
            ids = notificationRepository.findPageBeforeIds(userId, at.getCreatedAt(), at.getId(), pageSize + 1);
        }
        boolean hasMore = ids.size() > pageSize;
        List<UUID> pageIds = ids.subList(0, Math.min(pageSize, ids.size()));
        Map<UUID, NotificationRow> byId = new LinkedHashMap<>();
        if (!pageIds.isEmpty()) {
            notificationRepository.findRowsByPublicIds(pageIds).forEach(row -> byId.put(row.publicId(), row));
        }
        List<NotificationRow> page = pageIds.stream().map(byId::get).filter(java.util.Objects::nonNull).toList();
        NotificationRow last = hasMore && !page.isEmpty() ? page.get(page.size() - 1) : null;
        return new NotificationPageDto(
                toDtos(page).stream().map(DtoWithRecipient::dto).toList(),
                hasMore,
                last == null ? null : OpaqueCursor.encode(OpaqueCursor.NOTIFICATION,
                        LocalDateTime.ofInstant(last.createdAt(), ZoneOffset.UTC), last.publicId()));
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return notificationRepository.countUnread(userId);
    }

    /**
     * Marks the given notifications, or all of hers, as read. Idempotent. If any id is missing or someone else's
     * the answer is the same 404 and nothing is marked.
     */
    @Transactional
    public void markRead(Long userId, MarkReadRequest request) {
        boolean all = Boolean.TRUE.equals(request.all());
        boolean hasIds = request.ids() != null && !request.ids().isEmpty();
        if (all == hasIds) {
            throw new BadRequestException(MessageKey.of("notification.read.idsOrAll"));
        }
        Instant now = Instant.now();
        if (all) {
            notificationRepository.markAllRead(userId, now);
            return;
        }
        if (request.ids().size() > MAX_READ_IDS) {
            throw new BadRequestException(MessageKey.of("notification.read.max", String.valueOf(MAX_READ_IDS)));
        }
        if (request.ids().contains(null)) {
            throw new BadRequestException(MessageKey.of("notification.id.invalid"));
        }
        Set<UUID> ids = new LinkedHashSet<>(request.ids());
        if (notificationRepository.countByRecipientIdAndPublicIdIn(userId, ids) != ids.size()) {
            throw new NotFoundException(NOT_FOUND);
        }
        notificationRepository.markRead(userId, ids, now);
    }

    @Transactional(readOnly = true)
    public NotificationPreferencesDto preferences(Long userId) {
        Map<String, Boolean> types = new LinkedHashMap<>();
        for (NotificationType type : NotificationType.values()) {
            types.put(type.name(), true);
        }
        for (NotificationPreference preference : preferenceRepository.findByUserId(userId)) {
            types.put(preference.getType().name(), preference.isEnabled());
        }
        // No row: both push switches are on
        PushPreference push = pushPreferenceRepository.findById(userId).orElse(null);
        return new NotificationPreferencesDto(types, push == null || push.isChatMessages(), push == null || push.isShowPreview());
    }

    /** Only the types present change (D-020); a null value or an unknown type is a 400 and nothing changes. */
    @Transactional
    public NotificationPreferencesDto updatePreferences(Long userId, UpdatePreferencesRequest request) {
        if (request.types() == null && request.chatMessages() == null && request.pushPreview() == null) {
            throw new BadRequestException(MessageKey.of("error.nothingToChange"));
        }
        Map<NotificationType, Boolean> changes = new LinkedHashMap<>();
        Map<String, Boolean> requested = request.types() == null ? Map.of() : request.types();
        for (Map.Entry<String, Boolean> entry : requested.entrySet()) {
            NotificationType type = parseType(entry.getKey());
            if (entry.getValue() == null) {
                throw new BadRequestException(MessageKey.of("notification.preference.boolean", entry.getKey()));
            }
            changes.put(type, entry.getValue());
        }
        changes.forEach((type, enabled) -> preferenceRepository.upsert(userId, type.name(), enabled));
        if (request.chatMessages() != null || request.pushPreview() != null) {
            pushPreferenceRepository.upsert(userId, request.chatMessages(), request.pushPreview());
        }
        return preferences(userId);
    }

    private static NotificationType parseType(String name) {
        try {
            return NotificationType.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadRequestException(MessageKey.of("notification.type.unknown"));
        }
    }

    private record DtoWithRecipient(Long recipientId, NotificationDto dto) {
    }

    /**
     * Builds the DTOs of a set of rows. For grouped ones (T40c) the latest actors are resolved and the ones the
     * recipient blocked are left out of the list and of the total; a group left with nobody visible is dropped.
     * The internal ids in the payload never go out.
     */
    private List<DtoWithRecipient> toDtos(List<NotificationRow> rows) {
        Set<Long> recipientIds = new LinkedHashSet<>();
        Set<Long> actorIds = new LinkedHashSet<>();
        Set<UUID> groupIds = new LinkedHashSet<>();
        for (NotificationRow row : rows) {
            List<Long> recent = recentActorIds(row);
            if (recent != null) {
                groupIds.add(row.publicId());
                recipientIds.add(row.recipientId());
                actorIds.addAll(recent);
            }
        }
        Map<Long, ActorRow> actors = new java.util.HashMap<>();
        Set<BlockPair> blocks = new java.util.HashSet<>();
        Map<UUID, Long> blockedInGroup = new java.util.HashMap<>();
        if (!actorIds.isEmpty()) {
            notificationRepository.countBlockedActorsByGroup(groupIds).forEach(c -> blockedInGroup.put(c.getPublicId(), c.getBlocked()));
            notificationRepository.findActors(actorIds).forEach(a -> actors.put(a.id(), a));
            blocks.addAll(notificationRepository.findBlocks(recipientIds, actorIds));
        }
        List<DtoWithRecipient> result = new ArrayList<>(rows.size());
        for (NotificationRow row : rows) {
            List<Long> recent = recentActorIds(row);
            TargetDto target = row.targetType() == null ? null : new TargetDto(row.targetType(), row.targetRef());
            Map<String, Object> payload = new LinkedHashMap<>(row.payload() == null ? Map.of() : row.payload());
            payload.remove(RECENT_ACTORS);
            if (recent == null) {
                ActorDto actor = row.actorUsername() == null ? null
                        : new ActorDto(row.actorUsername(), row.actorFullName(), row.actorPicture(),
                                row.actorFollowedByRecipient(), row.actorRequestedByRecipient(), row.actorPrivate());
                result.add(new DtoWithRecipient(row.recipientId(), new NotificationDto(row.publicId(), row.type(), actor,
                        target, payload, Math.max(1, row.actorCount()), actor == null ? List.of() : List.of(actor),
                        row.readAt(), row.createdAt())));
                continue;
            }
            // Every actor of the group counts here, not just the latest ones (BUG-109)
            long blocked = blockedInGroup.getOrDefault(row.publicId(), 0L);
            List<ActorDto> visible = new ArrayList<>();
            for (int i = 0; i < recent.size(); i++) {
                Long id = recent.get(i);
                ActorRow actor = actors.get(id);
                if (actor == null || isBlocked(blocks, row.recipientId(), id)) {
                    continue;
                }
                // The follow flags were computed for the row's latest actor only
                visible.add(i == 0
                        ? new ActorDto(actor.username(), actor.fullName(), actor.picture(), row.actorFollowedByRecipient(),
                                row.actorRequestedByRecipient(), actor.privateProfile())
                        : new ActorDto(actor.username(), actor.fullName(), actor.picture(), false, false, actor.privateProfile()));
            }
            if (visible.isEmpty()) {
                continue;
            }
            int count = (int) Math.max(visible.size(), row.actorCount() - blocked);
            result.add(new DtoWithRecipient(row.recipientId(), new NotificationDto(row.publicId(), row.type(), visible.get(0),
                    target, payload, count, visible, row.readAt(), row.createdAt())));
        }
        return result;
    }

    /** A block in either direction hides the actor (D-022). */
    private static boolean isBlocked(Set<BlockPair> blocks, Long recipientId, Long actorId) {
        return blocks.contains(new BlockPair(recipientId, actorId)) || blocks.contains(new BlockPair(actorId, recipientId));
    }

    /** The latest actors of a grouped row, newest first; null for rows that are not groups (or predate them). */
    private static List<Long> recentActorIds(NotificationRow row) {
        Object value = row.payload() == null ? null : row.payload().get(RECENT_ACTORS);
        if (!(value instanceof List<?> list)) {
            return null;
        }
        return list.stream().filter(java.util.Objects::nonNull).map(o -> ((Number) o).longValue()).limit(RECENT_KEPT).toList();
    }

    private String json(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload == null ? Map.of() : payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Payload de notificación no serializable", e);
        }
    }
}
