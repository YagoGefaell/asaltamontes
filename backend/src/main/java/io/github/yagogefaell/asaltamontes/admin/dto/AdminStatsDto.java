package io.github.yagogefaell.asaltamontes.admin.dto;

import java.time.Instant;

/**
 * Service status for the administration panel (T46a). Only aggregated figures: no user, no content. The hidden STAFF
 * account is in none of them. Everything but {@link Now} comes from a cache of a few minutes ({@code generatedAt}).
 */
public record AdminStatsDto(
        Instant generatedAt,
        Now now,
        Users users,
        Activity activity,
        Chat chat,
        Events events,
        Communities communities,
        Moderation moderation,
        Service service) {

    /** Users with the app open right now (a STOMP session), not cached. */
    public record Now(int connectedUsers) {}

    /**
     * {@code total}: people with an account, not deleted nor waiting for deletion (suspended ones included, counted
     * again in {@code suspended}).
     */
    public record Users(long total, long new7Days, long new30Days, long suspended) {}

    /** Users that connected on a given day (calendar days of the server: today, the last 7 and the last 30 including today). */
    public record Activity(long today, long last7Days, long last30Days) {}

    public record Chat(long messagesToday, long messages7Days) {}

    /** {@code seatsTaken}: places taken in the upcoming events. */
    public record Events(long upcoming, long created7Days, long seatsTaken) {}

    public record Communities(long total, long new30Days) {}

    public record Moderation(long pendingReports, long unseenFeedback, long pendingVerifications) {}

    /** {@code version}, {@code diskFreeBytes} and {@code diskTotalBytes} are null when they cannot be known. */
    public record Service(String version, Instant startedAt, Long diskFreeBytes, Long diskTotalBytes, long webPushDevices) {}
}
