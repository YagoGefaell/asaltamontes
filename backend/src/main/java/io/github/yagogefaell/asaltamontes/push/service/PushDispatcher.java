package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;
import java.time.Instant;
import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.notification.domain.NotificationType;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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

    /** Devices read per page: a large chat or community is walked page by page, in id order (BUG-136). */
    static final int DEVICE_PAGE = 500;
    /** Deliveries in flight at once in a dispatch: a slow push service does not hold back the rest (BUG-136). */
    static final int PARALLEL_SENDS = 8;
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
    private final int pageSize;

    @Autowired
    public PushDispatcher(PushDeviceRepository devices, List<PushSender> pushSenders, PushContentFactory content,
                          PushThrottle throttle, BlockService blockService, AppPresence presence,
                          JdbcTemplate jdbc, MeterRegistry meters, PendingCounter pending) {
        this(devices, pushSenders, content, throttle, blockService, presence, jdbc, meters, pending, DEVICE_PAGE);
    }

    PushDispatcher(PushDeviceRepository devices, List<PushSender> pushSenders, PushContentFactory content,
                   PushThrottle throttle, BlockService blockService, AppPresence presence,
                   JdbcTemplate jdbc, MeterRegistry meters, PendingCounter pending, int pageSize) {
        this.devices = devices;
        this.pageSize = pageSize;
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
        safely("chat message", () -> dispatchChatMessage(event.message(), event.senderId()));
    }

    @Async(AsyncConfig.PUSH_EXECUTOR)
    @EventListener
    public void onNotificationsDelivered(NotificationsDelivered event) {
        safely("notifications", () -> dispatchNotifications(event.deliveries()));
    }

    // ---- the work (synchronous, so tests can call it) ----

    /**
     * A message of a user to the other participants of its chat. System messages never push. The author goes by her
     * internal id, taken when the message was saved: her username may change before this runs (BUG-135).
     */
    public void dispatchChatMessage(MessageDto message, Long senderId) {
        if (message.type() != MessageType.USER || senderId == null) {
            return;
        }
        if (senders.isEmpty()) {
            telemetry.skipped(Skip.DISABLED, 1);
            return;
        }
        List<Map<String, Object>> chat = jdbc.queryForList(
                "SELECT chat_type, group_name, managed_by FROM conversations WHERE public_id = ?", message.conversationId());
        if (chat.isEmpty()) {
            return;
        }
        boolean group = "GROUP".equals(chat.get(0).get("chat_type"));
        boolean community = "COMMUNITY".equals(chat.get(0).get("managed_by"));

        String name = blank(message.senderFullName()) ? message.senderUsername() : message.senderFullName();
        String groupName = group ? (String) chat.get(0).get("group_name") : null;
        String chatName = group && groupName == null ? "" : groupName;
        // T131c: in the language of each recipient, built once per language and preview setting
        Map<String, PushMessage> built = new HashMap<>();
        Map<Long, Locale> locales = new HashMap<>();

        // Decided once per recipient, the first time one of her devices shows up: her devices may span two pages
        Map<Long, Boolean> pushes = new HashMap<>();
        Map<Long, Boolean> showPreview = new HashMap<>();
        Run run = new Run();
        boolean anyDevice = false;
        long after = 0;
        while (true) {
            List<PushDevice> page = devices.findEligibleByConversation(message.conversationId(), senderId, after, pageSize);
            if (page.isEmpty()) {
                break;
            }
            anyDevice = true;
            Set<Long> fresh = page.stream().map(PushDevice::getUserId).filter(id -> !pushes.containsKey(id))
                    .collect(Collectors.toCollection(HashSet::new));
            if (!fresh.isEmpty()) {
                decideChatRecipients(fresh, senderId, message.conversationId(), community, pushes, showPreview);
                loadLocales(fresh, locales);
            }
            List<Outgoing> outgoing = new ArrayList<>();
            for (PushDevice device : page) {
                if (pushes.get(device.getUserId())) {
                    boolean preview = showPreview.getOrDefault(device.getUserId(), true);
                    Locale locale = locales.getOrDefault(device.getUserId(), ServerMessages.DEFAULT);
                    outgoing.add(new Outgoing(device, built.computeIfAbsent(locale.toLanguageTag() + "|" + preview,
                            k -> content.forChatMessage(message.conversationId(), chatName, name, message.content(), preview, locale))));
                }
            }
            send(outgoing, "chat", run);
            if (!nextPage(page, after, run)) {
                break;
            }
            after = page.get(page.size() - 1).getId();
        }
        if (!anyDevice) {
            telemetry.skipped(Skip.NO_DEVICES, 1);
        }
    }

    /** T131c: the language saved by each of them; without one (null), Spanish. */
    private void loadLocales(Set<Long> userIds, Map<Long, Locale> locales) {
        for (Map<String, Object> row : jdbc.queryForList(
                "SELECT user_id, locale FROM user_profiles WHERE locale IS NOT NULL AND user_id = ANY(?)",
                (Object) userIds.toArray(Long[]::new))) {
            locales.put(((Number) row.get("user_id")).longValue(), ServerMessages.locale((String) row.get("locale")));
        }
    }

    /** The filters of a chat push, for recipients seen for the first time in this dispatch. */
    private void decideChatRecipients(Set<Long> fresh, Long senderId, UUID conversationId, boolean community,
                                      Map<Long, Boolean> pushes, Map<Long, Boolean> showPreview) {
        Set<Long> recipients = new HashSet<>(fresh);
        // T13: a block works both ways
        recipients.removeAll(blockService.blockedEitherWayAmong(senderId, recipients));
        // D-048 (replaces D-046.3): not when she has any visible session, even on another screen: the app shows the
        // message as a banner over the WebSocket (T55b), and no device of hers gets a push
        int before = recipients.size();
        recipients.removeIf(presence::isVisible);
        telemetry.skipped(Skip.PRESENCE, before - recipients.size());
        // T42d: her own switches. Only push: the chat message already reached her inside the app
        if (!recipients.isEmpty()) {
            for (Map<String, Object> row : jdbc.queryForList(
                    "SELECT user_id, chat_messages, show_preview FROM push_preferences WHERE user_id = ANY(?)",
                    (Object) recipients.toArray(Long[]::new))) {
                Long userId = ((Number) row.get("user_id")).longValue();
                if (Boolean.FALSE.equals(row.get("chat_messages")) && recipients.remove(userId)) {
                    telemetry.skipped(Skip.PREFS, 1);
                }
                showPreview.put(userId, !Boolean.FALSE.equals(row.get("show_preview")));
            }
        }
        if (community) {
            Instant now = Instant.now();
            int beforeThrottle = recipients.size();
            recipients.removeIf(userId -> !throttle.tryAcquire(userId, conversationId, now));
            telemetry.skipped(Skip.THROTTLE, beforeThrottle - recipients.size());
        }
        for (Long userId : fresh) {
            pushes.put(userId, recipients.contains(userId));
        }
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
        Set<Long> withDevices = new HashSet<>();
        // D-044: hiding the preview is global, not only for chats
        Set<Long> hidePreview = new HashSet<>();
        Map<Long, Boolean> visible = new HashMap<>();
        Map<Long, Locale> locales = new HashMap<>();
        // T55e: the hourly limit of like pushes is decided once per user and target, not once per device
        Map<String, Boolean> likesAllowed = new HashMap<>();
        Run run = new Run();
        long after = 0;
        while (true) {
            List<PushDevice> page = devices.findEligibleByUserIds(byUser.keySet(), after, pageSize);
            if (page.isEmpty()) {
                break;
            }
            Set<Long> fresh = page.stream().map(PushDevice::getUserId).filter(withDevices::add).collect(Collectors.toSet());
            if (!fresh.isEmpty()) {
                hidePreview.addAll(jdbc.queryForList(
                        "SELECT user_id FROM push_preferences WHERE show_preview = false AND user_id = ANY(?)", Long.class,
                        (Object) fresh.toArray(Long[]::new)));
                loadLocales(fresh, locales);
            }
            List<Outgoing> outgoing = new ArrayList<>();
            for (PushDevice device : page) {
                if (visible.computeIfAbsent(device.getUserId(), presence::isVisible)) {
                    continue;
                }
                boolean showPreview = !hidePreview.contains(device.getUserId());
                Locale locale = locales.getOrDefault(device.getUserId(), ServerMessages.DEFAULT);
                for (NotificationDto notification : allowedFor(device.getUserId(), byUser.get(device.getUserId()), likesAllowed)) {
                    outgoing.add(new Outgoing(device, content.forNotification(notification, showPreview, locale)));
                }
            }
            send(outgoing, "notification", run);
            if (!nextPage(page, after, run)) {
                break;
            }
            after = page.get(page.size() - 1).getId();
        }
        telemetry.skipped(Skip.NO_DEVICES, (int) byUser.keySet().stream().filter(id -> !withDevices.contains(id)).count());
        telemetry.skipped(Skip.PRESENCE, (int) visible.values().stream().filter(Boolean::booleanValue).count());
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

    /**
     * What one dispatch carries from page to page: the time left for sending (only the sending counts, not the
     * queries between pages) and the badge of each recipient, counted once even if her devices span two pages.
     */
    private static final class Run {
        private long remainingNanos = SEND_BUDGET.toNanos();
        private final Map<Long, Integer> badges = new HashMap<>();

        boolean exhausted() {
            return remainingNanos <= 0;
        }
    }

    /** Whether there may be another page: this one was full, ids went forward and there is time left to send. */
    private boolean nextPage(List<PushDevice> page, long after, Run run) {
        if (page.size() < pageSize || run.exhausted()) {
            return false;
        }
        Long last = page.get(page.size() - 1).getId();
        return last != null && last > after;
    }

    private void send(List<Outgoing> outgoing, String type, Run run) {
        // T49b: the badges first, one count per recipient (a null, "could not count", is kept too), and outside the
        // time budget of the sending: a slow database must not eat the seconds meant for the push services
        Map<Long, Integer> badges = run.badges;
        for (Outgoing item : outgoing) {
            Long userId = item.device().getUserId();
            if (senders.containsKey(item.device().getChannel()) && !badges.containsKey(userId)) {
                badges.put(userId, pending.forUser(userId));
            }
        }
        long start = System.nanoTime();
        long deadline = start + run.remainingNanos;
        int skipped = 0;
        // BUG-136: a few deliveries at once, each on its own virtual thread; closing the executor waits for them all
        Semaphore slots = new Semaphore(PARALLEL_SENDS);
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Outgoing item : outgoing) {
                PushSender sender = senders.get(item.device().getChannel());
                if (sender == null) {
                    continue; // a channel without sender (Expo until T43): nothing to do
                }
                if (!acquireBefore(slots, deadline)) {
                    skipped++;
                    continue;
                }
                Integer badge = badges.get(item.device().getUserId());
                pool.execute(() -> {
                    try {
                        deliver(sender, item, badge, type);
                    } finally {
                        slots.release();
                    }
                });
            }
        }
        run.remainingNanos -= System.nanoTime() - start;
        if (skipped > 0) {
            log.warn("Push: time budget exhausted, {} deliveries dropped", skipped);
            meters.counter("asaltamontes.push.failed", "channel", "BUDGET", "status", "0", "host", "none").increment(skipped);
        }
    }

    /** A free sending slot before the deadline; false when the time is up (or the worker is being stopped). */
    private static boolean acquireBefore(Semaphore slots, long deadline) {
        long left = deadline - System.nanoTime();
        if (left <= 0) {
            return false;
        }
        try {
            return slots.tryAcquire(left, TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private void deliver(PushSender sender, Outgoing item, Integer badge, String type) {
        PushDevice device = item.device();
        PushSender.Outcome outcome;
        try {
            outcome = sender.deliver(new PushTarget(device.getChannel(), device.getToken(), device.getP256dh(), device.getAuth()),
                    item.message().withBadge(badge));
        } catch (RuntimeException e) {
            log.warn("Push sender failed ({})", e.getClass().getSimpleName());
            outcome = PushSender.Outcome.of(PushSender.Result.FAILED);
        }
        try {
            telemetry.delivery(device.getChannel(), outcome, type);
            if (outcome.result() == PushSender.Result.GONE) {
                log.info("Web Push: device removed after HTTP {} from the push service", outcome.status());
                devices.deleteGone(device.getId(), device.getToken());
            }
        } catch (RuntimeException e) {
            log.warn("Push: could not record the outcome of a delivery ({})", e.getClass().getSimpleName());
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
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
