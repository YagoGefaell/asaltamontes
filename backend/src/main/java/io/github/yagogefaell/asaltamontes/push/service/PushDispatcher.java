package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;
import java.time.Instant;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import io.github.yagogefaell.asaltamontes.infrastructure.config.AsyncConfig;
import io.github.yagogefaell.asaltamontes.message.domain.MessageType;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageSentEvent;
import io.github.yagogefaell.asaltamontes.notification.dto.NotificationDto;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.Delivery;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationsDelivered;
import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.domain.PushDevice;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.user.service.BlockService;
import io.github.yagogefaell.asaltamontes.push.service.PushTelemetry.Skip;
import io.micrometer.core.instrument.MeterRegistry;

/**
 * Turns what happens in the app into push notifications for the devices of the people it concerns (T42b, D-040). It runs
 * after the commit of the action (chat messages) or after the notifications were created (T18), on its own thread pool:
 * a failure is logged and never reaches the action that caused it.
 *
 * <p>Who does not get a push: the author of a message; whoever has a block with her in either direction; accounts that
 * asked to be deleted or are suspended; whoever has the app in front of her (D-046, D-048: a visible session of hers on
 * any screen; she sees notifications in the bell and chat messages as a banner or in the chat; a hidden or dead session
 * does not count, see {@link AppPresence}); whoever muted the chat (T55c); and, in community chats, whoever was already pushed about that chat
 * in the last 5 minutes. Notifications arrive here already filtered by the preferences of T18 and
 * by blocks. Without any enabled sender (no VAPID keys) nothing is done, not even a query.
 */
@Component
public class PushDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);

    /** Devices handled per dispatch: a safety net for very large communities, never reached by a normal chat. */
    static final int MAX_DEVICES_PER_DISPATCH = 5_000;
    /** Time one dispatch may spend sending: a push service that hangs must not hold the worker for hours. */
    static final Duration SEND_BUDGET = Duration.ofSeconds(60);

    private final PushDeviceRepository devices;
    private final Map<PushChannel, PushSender> senders = new EnumMap<>(PushChannel.class);
    private final PushContentFactory content;
    private final PushThrottle throttle;
    private final BlockService blockService;
    private final AppPresence presence;
    private final JdbcTemplate jdbc;
    private final MeterRegistry meters;
    private final PushTelemetry telemetry;
    private final PendingCounter pending;

    public PushDispatcher(PushDeviceRepository devices, List<PushSender> pushSenders, PushContentFactory content,
                          PushThrottle throttle, BlockService blockService, AppPresence presence,
                          JdbcTemplate jdbc, MeterRegistry meters, PendingCounter pending) {
        this.devices = devices;
        this.content = content;
        this.throttle = throttle;
        this.blockService = blockService;
        this.presence = presence;
        this.jdbc = jdbc;
        this.meters = meters;
        this.telemetry = new PushTelemetry(meters);
        this.pending = pending;
        pushSenders.stream().filter(PushSender::isEnabled).forEach(s -> senders.put(s.channel(), s));
    }

    // ---- entry points: asynchronous, after the commit ----

    @Async(AsyncConfig.PUSH_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMessageSent(MessageSentEvent event) {
        safely("chat message", () -> dispatchChatMessage(event.message()));
    }

    @Async(AsyncConfig.PUSH_EXECUTOR)
    @EventListener
    public void onNotificationsDelivered(NotificationsDelivered event) {
        safely("notifications", () -> dispatchNotifications(event.deliveries()));
    }

    // ---- the work (synchronous, so tests can call it) ----

    /** A message of a user to the other participants of its chat. System messages never push. */
    public void dispatchChatMessage(MessageDto message) {
        if (message.type() != MessageType.USER || message.senderUsername() == null) {
            return;
        }
        if (senders.isEmpty()) {
            telemetry.skipped(Skip.DISABLED, 1);
            return;
        }
        List<Map<String, Object>> chat = jdbc.queryForList(
                "SELECT chat_type, group_name, managed_by FROM conversations WHERE public_id = ?", message.conversationId());
        List<Long> sender = jdbc.queryForList("SELECT id FROM users WHERE username = ?", Long.class, message.senderUsername());
        if (chat.isEmpty() || sender.isEmpty()) {
            return;
        }
        Long senderId = sender.get(0);
        boolean group = "GROUP".equals(chat.get(0).get("chat_type"));
        boolean community = "COMMUNITY".equals(chat.get(0).get("managed_by"));

        List<PushDevice> candidates = devices.findEligibleByConversation(message.conversationId(), senderId, MAX_DEVICES_PER_DISPATCH);
        if (candidates.isEmpty()) {
            telemetry.skipped(Skip.NO_DEVICES, 1);
            return;
        }
        warnIfCapped(candidates);
        Set<Long> recipients = candidates.stream().map(PushDevice::getUserId).collect(Collectors.toCollection(HashSet::new));
        // T13: a block works both ways
        recipients.removeAll(blockService.blockedEitherWayAmong(senderId, recipients));
        // D-048 (replaces D-046.3): not when she has any visible session, even on another screen: the app shows the
        // message as a banner over the WebSocket (T55b), and no device of hers gets a push
        int before = recipients.size();
        recipients.removeIf(presence::isVisible);
        telemetry.skipped(Skip.PRESENCE, before - recipients.size());
        // T42d: her own switches. Only push: the chat message already reached her inside the app
        Map<Long, Boolean> showPreview = new HashMap<>();
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT user_id, chat_messages, show_preview FROM push_preferences WHERE user_id = ANY(?)",
                (Object) recipients.toArray(Long[]::new))) {
            Long userId = ((Number) row.get("user_id")).longValue();
            if (Boolean.FALSE.equals(row.get("chat_messages")) && recipients.remove(userId)) {
                telemetry.skipped(Skip.PREFS, 1);
            }
            showPreview.put(userId, !Boolean.FALSE.equals(row.get("show_preview")));
        }
        if (community) {
            Instant now = Instant.now();
            int beforeThrottle = recipients.size();
            recipients.removeIf(userId -> !throttle.tryAcquire(userId, message.conversationId(), now));
            telemetry.skipped(Skip.THROTTLE, beforeThrottle - recipients.size());
        }
        if (recipients.isEmpty()) {
            return;
        }

        String name = blank(message.senderFullName()) ? message.senderUsername() : message.senderFullName();
        String groupName = group ? (String) chat.get(0).get("group_name") : null;
        String chatName = group && groupName == null ? "" : groupName;
        PushMessage withPreview = content.forChatMessage(message.conversationId(), chatName, name, message.content(), true);
        PushMessage withoutPreview = content.forChatMessage(message.conversationId(), chatName, name, message.content(), false);
        List<Outgoing> outgoing = new ArrayList<>();
        for (PushDevice device : candidates) {
            if (recipients.contains(device.getUserId())) {
                outgoing.add(new Outgoing(device, showPreview.getOrDefault(device.getUserId(), true) ? withPreview : withoutPreview));
            }
        }
        send(outgoing, "chat");
    }

    /** Notifications already created (preferences and blocks applied) to the devices of their recipients. */
    public void dispatchNotifications(List<Delivery> deliveries) {
        if (deliveries.isEmpty()) {
            return;
        }
        if (senders.isEmpty()) {
            telemetry.skipped(Skip.DISABLED, 1);
            return;
        }
        Map<Long, List<NotificationDto>> byUser = new HashMap<>();
        for (Delivery delivery : deliveries) {
            byUser.computeIfAbsent(delivery.recipientId(), id -> new ArrayList<>()).add(delivery.notification());
        }
        List<PushDevice> candidates = devices.findEligibleByUserIds(byUser.keySet(), MAX_DEVICES_PER_DISPATCH);
        warnIfCapped(candidates);
        Set<Long> withDevices = candidates.stream().map(PushDevice::getUserId).collect(Collectors.toSet());
        telemetry.skipped(Skip.NO_DEVICES, (int) byUser.keySet().stream().filter(id -> !withDevices.contains(id)).count());
        // D-044: hiding the preview is global, not only for chats
        Set<Long> hidePreview = withDevices.isEmpty() ? Set.of() : new HashSet<>(jdbc.queryForList(
                "SELECT user_id FROM push_preferences WHERE show_preview = false AND user_id = ANY(?)", Long.class,
                (Object) withDevices.toArray(Long[]::new)));
        List<Outgoing> outgoing = new ArrayList<>();
        Map<Long, Boolean> visible = new HashMap<>();
        // T55e: the hourly limit of like pushes is decided once per user and target, not once per device
        Map<String, Boolean> likesAllowed = new HashMap<>();
        for (PushDevice device : candidates) {
            if (visible.computeIfAbsent(device.getUserId(), presence::isVisible)) {
                continue;
            }
            boolean showPreview = !hidePreview.contains(device.getUserId());
            for (NotificationDto notification : allowedFor(device.getUserId(), byUser.get(device.getUserId()), likesAllowed)) {
                outgoing.add(new Outgoing(device, content.forNotification(notification, showPreview)));
            }
        }
        telemetry.skipped(Skip.PRESENCE, (int) visible.values().stream().filter(Boolean::booleanValue).count());
        send(outgoing, "notification");
    }

    /** T55e (D-050): like notifications push at most once an hour per user and post or comment. */
    private List<NotificationDto> allowedFor(Long userId, List<NotificationDto> notifications, Map<String, Boolean> likesAllowed) {
        List<NotificationDto> allowed = new ArrayList<>();
        Instant now = Instant.now();
        for (NotificationDto n : notifications) {
            if (n.type() == NotificationType.POST_LIKED || n.type() == NotificationType.COMMENT_LIKED) {
                String target = n.type() + ":" + (n.target() == null ? "" : n.target().ref());
                String key = userId + "|" + target;
                boolean first = !likesAllowed.containsKey(key);
                boolean ok = likesAllowed.computeIfAbsent(key, k -> throttle.tryAcquireLike(userId, target, now));
                if (!ok) {
                    // Counted once per recipient and target, not once per device
                    if (first) {
                        telemetry.skipped(Skip.THROTTLE, 1);
                    }
                    continue;
                }
            }
            allowed.add(n);
        }
        return allowed;
    }

    // ---- sending ----

    private record Outgoing(PushDevice device, PushMessage message) {
    }

    private void send(List<Outgoing> outgoing, String type) {
        // T49b: the badges first, one count per recipient (a null, "could not count", is kept too), and outside the
        // time budget of the sending: a slow database must not eat the seconds meant for the push services
        Map<Long, Integer> badges = new HashMap<>();
        for (Outgoing item : outgoing) {
            Long userId = item.device().getUserId();
            if (senders.containsKey(item.device().getChannel()) && !badges.containsKey(userId)) {
                badges.put(userId, pending.forUser(userId));
            }
        }
        long deadline = System.nanoTime() + SEND_BUDGET.toNanos();
        int skipped = 0;
        for (Outgoing item : outgoing) {
            PushDevice device = item.device();
            PushSender sender = senders.get(device.getChannel());
            if (sender == null) {
                continue; // a channel without sender (Expo until T43): nothing to do
            }
            if (System.nanoTime() > deadline) {
                skipped++;
                continue;
            }
            PushSender.Outcome outcome;
            try {
                outcome = sender.deliver(new PushTarget(device.getChannel(), device.getToken(), device.getP256dh(), device.getAuth()),
                        item.message().withBadge(badges.get(device.getUserId())));
            } catch (RuntimeException e) {
                log.warn("Push sender failed ({})", e.getClass().getSimpleName());
                outcome = PushSender.Outcome.of(PushSender.Result.FAILED);
            }
            telemetry.delivery(device.getChannel(), outcome, type);
            if (outcome.result() == PushSender.Result.GONE) {
                log.info("Web Push: device removed after HTTP {} from the push service", outcome.status());
                devices.deleteGone(device.getId(), device.getToken());
            }
        }
        if (skipped > 0) {
            log.warn("Push: time budget exhausted, {} deliveries dropped", skipped);
            meters.counter("asaltamontes.push.failed", "channel", "BUDGET", "status", "0", "host", "none").increment(skipped);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static void warnIfCapped(List<PushDevice> candidates) {
        if (candidates.size() >= MAX_DEVICES_PER_DISPATCH) {
            log.warn("Push: more than {} devices for one dispatch, the rest are left out", MAX_DEVICES_PER_DISPATCH);
        }
    }

    /** A push that cannot be made is logged, not thrown: it must never undo or break what caused it. */
    private void safely(String what, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            log.error("Could not push {}", what, e);
        }
    }
}
