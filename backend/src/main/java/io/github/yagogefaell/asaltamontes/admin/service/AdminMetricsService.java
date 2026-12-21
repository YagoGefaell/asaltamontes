package io.github.yagogefaell.asaltamontes.admin.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminMetricsDto;

/**
 * The product metrics of the panel (T69c, {@code docs/ai/METRICAS.md}). Like {@link AdminStatsService}: a handful of
 * aggregate queries over the last 12 weeks (the event, attendee and user indexes by date), cached in memory for
 * {@link #CACHE_TTL}, one computation at a time. Nothing personal leaves this class: only counts.
 * <p>
 * Weeks are ISO weeks in Europe/Madrid, whatever the zone of the server. {@code users.created_at} and
 * {@code posts.created_at} are {@code timestamp} columns written in the zone of the JVM (like everything Hibernate
 * writes there), so they are read in it; events and attendees are {@code timestamptz}.
 */
@Service
public class AdminMetricsService {

    static final Duration CACHE_TTL = Duration.ofMinutes(5);
    static final int WEEKS = 12;
    static final int MONTHS = 3;
    /** More cities than this and the rest are left out of the list (the total still has them). */
    static final int MAX_ZONES = 15;
    /** Gate A: confirmed attendees at the official weekly event of Vigo, and weeks in a row (D-074.5). */
    static final int GATE_A_ATTENDEES = 3;
    static final int GATE_A_WEEKS = 4;
    static final String GATE_A_ZONE = "vigo";
    /** How far back the streak of gate A is looked for. */
    private static final int GATE_A_LOOKBACK_WEEKS = 52;
    /** An event with 3 or more confirmed attendees is an active one (METRICAS.md). */
    static final int ACTIVE_EVENT_ATTENDEES = 3;

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final String TZ = "'Europe/Madrid'";

    /** Same end as the «¿Fuiste?» job (D-052.11): its duration, else its end, else 3 h. */
    private static final String ENDS = "(e.starts_at + COALESCE(e.duration_min * interval '1 minute', e.ends_at - e.starts_at, interval '3 hours'))";
    /**
     * The city of an event: the zone of its community, else its own city (blank = none). It is grouped without case
     * (the city of an event is free text, BUG-217) and shown by the name of the zone if there is one, else by one of
     * the names written, capitalized first.
     */
    private static final String CITY = """
            lower(COALESCE(z.name, NULLIF(btrim(e.city), ''))) AS city, z.name AS zone_name,
            CASE WHEN z.name IS NULL THEN NULLIF(btrim(e.city), '') END AS own_name""";
    /** The names a city is shown by, aggregated next to {@link #CITY}. */
    private static final String NAMES = "MIN(zone_name) AS zone_name, MIN(own_name COLLATE \"C\") AS own_name";
    private static final String PLACE = """
            LEFT JOIN communities c ON c.id = e.community_id
            LEFT JOIN zones z ON z.id = c.zone_id
            """;
    /** A confirmed attendance (D-063): «fue = sí», by her or by the organizer. Cancelled events never count. */
    private static final String CONFIRMED = "a.attended AND e.status = 'SCHEDULED'";

    private final JdbcTemplate jdbc;
    private final Clock clock;

    private AdminMetricsDto cached;
    private Instant cachedAt;

    @Autowired
    public AdminMetricsService(JdbcTemplate jdbc) {
        this(jdbc, Clock.systemDefaultZone());
    }

    AdminMetricsService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public synchronized AdminMetricsDto metrics() {
        Instant now = clock.instant();
        if (cached == null || Duration.between(cachedAt, now).compareTo(CACHE_TTL) >= 0) {
            cached = compute(now);
            cachedAt = now;
        }
        return cached;
    }

    /** Forgets the cached figures; inside a transaction, once it commits (the next call recomputes them). */
    public void invalidate() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    forget();
                }
            });
        } else {
            forget();
        }
    }

    private synchronized void forget() {
        cached = null;
        cachedAt = null;
    }

    private AdminMetricsDto compute(Instant now) {
        String jvmZone = clock.getZone().getId();
        LocalDate today = LocalDate.ofInstant(now, MADRID);
        LocalDate thisMonday = today.with(DayOfWeek.MONDAY);
        List<LocalDate> weeks = new ArrayList<>();
        for (int i = WEEKS - 1; i >= 0; i--) {
            weeks.add(thisMonday.minusWeeks(i));
        }
        YearMonth thisMonth = YearMonth.from(today);
        List<YearMonth> months = new ArrayList<>();
        for (int i = MONTHS - 1; i >= 0; i--) {
            months.add(thisMonth.minusMonths(i));
        }
        Instant from = weeks.get(0).atStartOfDay(MADRID).toInstant();
        Instant monthsFrom = months.get(0).atDay(1).atStartOfDay(MADRID).toInstant();
        LocalDateTime fromLocal = LocalDateTime.ofInstant(from, clock.getZone());

        Map<String, ZoneFigures> zones = new HashMap<>();
        ZoneFigures total = new ZoneFigures(null);

        // Unique attendees per week and per month
        for (boolean monthly : new boolean[] {false, true}) {
            jdbc.query("""
                    SELECT city, bucket, GROUPING(city) = 1 AS is_total, %s, COUNT(DISTINCT user_id) AS n FROM (
                        SELECT a.user_id, %s, date_trunc('%s', e.starts_at AT TIME ZONE %s)::date AS bucket
                        FROM event_attendees a JOIN events e ON e.id = a.event_id
                        %s
                        WHERE %s AND e.starts_at >= ? AND e.starts_at < ?
                    ) x GROUP BY GROUPING SETS ((city, bucket), (bucket))
                    """.formatted(NAMES, CITY, monthly ? "month" : "week", TZ, PLACE, CONFIRMED),
                    rs -> {
                        ZoneFigures figures = figures(rs, zones, total);
                        LocalDate bucket = rs.getObject("bucket", LocalDate.class);
                        if (monthly) {
                            set(figures.monthlyAttendees, months.indexOf(YearMonth.from(bucket)), rs.getLong("n"));
                        } else {
                            set(figures.attendees, weeks.indexOf(bucket), rs.getLong("n"));
                        }
                    },
                    ts(monthly ? monthsFrom : from), ts(now));
        }

        // Events of the week that are over, and those with 3 or more confirmed attendees
        jdbc.query("""
                SELECT city, week, GROUPING(city) = 1 AS is_total, %s, COUNT(*) AS celebrated,
                       COUNT(*) FILTER (WHERE confirmed >= ?) AS active FROM (
                    SELECT %s, date_trunc('week', e.starts_at AT TIME ZONE %s)::date AS week,
                           (SELECT COUNT(*) FROM event_attendees a WHERE a.event_id = e.id AND a.attended) AS confirmed
                    FROM events e
                    %s
                    WHERE e.status = 'SCHEDULED' AND e.starts_at >= ? AND e.starts_at < ? AND %s <= ?
                ) x GROUP BY GROUPING SETS ((city, week), (week))
                """.formatted(NAMES, CITY, TZ, PLACE, ENDS),
                rs -> {
                    ZoneFigures figures = figures(rs, zones, total);
                    int index = weeks.indexOf(rs.getObject("week", LocalDate.class));
                    set(figures.celebrated, index, rs.getLong("celebrated"));
                    set(figures.active, index, rs.getLong("active"));
                },
                ACTIVE_EVENT_ATTENDEES, ts(from), ts(now), ts(now));

        // Organizers of a published event that was over in the 30 days up to the end of each week (or now)
        jdbc.query("""
                SELECT city, week, GROUPING(city) = 1 AS is_total, %s, COUNT(DISTINCT organizer_id) AS n FROM (
                    SELECT %s, w.week, e.organizer_id
                    FROM (SELECT d::date AS week,
                                 LEAST(((d::date + 7)::timestamp AT TIME ZONE %s), ?::timestamptz) AS upto
                          FROM generate_series(?::timestamp, ?::timestamp, interval '7 days') AS d) w
                    JOIN events e ON e.status = 'SCHEDULED' AND %s <= w.upto AND %s > w.upto - interval '30 days'
                    %s
                ) x GROUP BY GROUPING SETS ((city, week), (week))
                """.formatted(NAMES, CITY, TZ, ENDS, ENDS, PLACE),
                rs -> {
                    set(figures(rs, zones, total).organizers, weeks.indexOf(rs.getObject("week", LocalDate.class)), rs.getLong("n"));
                },
                ts(now), weeks.get(0), weeks.get(WEEKS - 1));

        // Cohorts by week of sign-up (the hidden STAFF account is not a person)
        long[] newUsers = new long[WEEKS];
        long[] activated = new long[WEEKS];
        long[] firstAttendance = new long[WEEKS];
        jdbc.query("""
                SELECT week, COUNT(*) AS new_users, COUNT(*) FILTER (WHERE activated) AS activated,
                       COUNT(*) FILTER (WHERE attended) AS attended FROM (
                    SELECT date_trunc('week', u.created_at AT TIME ZONE ? AT TIME ZONE %1$s)::date AS week,
                           EXISTS (SELECT 1 FROM event_attendees a
                                   WHERE a.user_id = u.id AND a.status = 'GOING'
                                     AND a.joined_at <= (u.created_at AT TIME ZONE ?) + interval '7 days') AS activated,
                           EXISTS (SELECT 1 FROM event_attendees a JOIN events e ON e.id = a.event_id
                                   WHERE a.user_id = u.id AND %2$s
                                     AND e.starts_at <= (u.created_at AT TIME ZONE ?) + interval '14 days') AS attended
                    FROM users u
                    WHERE u.account_type = 'PERSON' AND u.created_at >= ?
                ) x GROUP BY week
                """.formatted(TZ, CONFIRMED),
                rs -> {
                    int index = weeks.indexOf(rs.getObject("week", LocalDate.class));
                    set(newUsers, index, rs.getLong("new_users"));
                    set(activated, index, rs.getLong("activated"));
                    set(firstAttendance, index, rs.getLong("attended"));
                },
                jvmZone, jvmZone, jvmZone, fromLocal);

        // Repetition: by the week of her first confirmed attendance in it, did she go again in the next 30 days?
        long[] attendees = new long[WEEKS];
        long[] returned = new long[WEEKS];
        jdbc.query("""
                WITH att AS (
                    SELECT a.user_id, e.starts_at FROM event_attendees a JOIN events e ON e.id = a.event_id
                    WHERE %s AND e.starts_at >= ? AND e.starts_at < ?
                ), firsts AS (
                    SELECT date_trunc('week', starts_at AT TIME ZONE %s)::date AS week, user_id, MIN(starts_at) AS first_at
                    FROM att GROUP BY 1, 2
                )
                SELECT f.week, COUNT(*) AS attendees,
                       COUNT(*) FILTER (WHERE EXISTS (
                           SELECT 1 FROM att r WHERE r.user_id = f.user_id
                             AND r.starts_at > f.first_at AND r.starts_at <= f.first_at + interval '30 days')) AS returned
                FROM firsts f GROUP BY f.week
                """.formatted(CONFIRMED, TZ),
                rs -> {
                    int index = weeks.indexOf(rs.getObject("week", LocalDate.class));
                    set(attendees, index, rs.getLong("attendees"));
                    set(returned, index, rs.getLong("returned"));
                },
                ts(from), ts(now));

        // V-6: posts marked by hand as «Duplica una quedada», by the week they were published
        long[] duplicated = new long[WEEKS];
        jdbc.query("""
                SELECT date_trunc('week', created_at AT TIME ZONE ? AT TIME ZONE %s)::date AS week, COUNT(*) AS n
                FROM posts WHERE duplicates_event_at IS NOT NULL AND created_at >= ?
                GROUP BY 1
                """.formatted(TZ),
                rs -> {
                    set(duplicated, weeks.indexOf(rs.getObject("week", LocalDate.class)), rs.getLong("n"));
                },
                jvmZone, fromLocal);

        List<AdminMetricsDto.Zone> zoneList = zones.values().stream()
                .sorted(Comparator.comparingLong((ZoneFigures z) -> -sum(z.attendees))
                        .thenComparingLong(z -> -sum(z.celebrated))
                        .thenComparing(z -> z.name == null ? "￿" : z.name))
                .limit(MAX_ZONES)
                .map(ZoneFigures::toDto)
                .toList();

        return new AdminMetricsDto(now, weeks, months, total.toDto(), zoneList,
                new AdminMetricsDto.Cohorts(list(newUsers), list(activated), list(firstAttendance), list(attendees), list(returned)),
                list(duplicated), gateA(weeks, now));
    }

    private AdminMetricsDto.GateA gateA(List<LocalDate> weeks, Instant now) {
        LocalDate thisMonday = weeks.get(WEEKS - 1);
        Instant from = thisMonday.minusWeeks(GATE_A_LOOKBACK_WEEKS).atStartOfDay(MADRID).toInstant();
        Set<LocalDate> met = new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT week FROM (
                    SELECT date_trunc('week', e.starts_at AT TIME ZONE %s)::date AS week,
                           (SELECT COUNT(*) FROM event_attendees a WHERE a.event_id = e.id AND a.attended) AS confirmed
                    FROM events e JOIN communities c ON c.id = e.community_id JOIN zones z ON z.id = c.zone_id
                    WHERE z.slug = ? AND c.verified_at IS NOT NULL AND e.hosted_by_community
                      AND e.status = 'SCHEDULED' AND e.starts_at >= ? AND e.starts_at < ?
                ) x WHERE confirmed >= ?
                """.formatted(TZ), LocalDate.class, GATE_A_ZONE, ts(from), ts(now), GATE_A_ATTENDEES));
        // The current week is still going: it adds if met, it does not break the streak if not yet
        LocalDate week = met.contains(thisMonday) ? thisMonday : thisMonday.minusWeeks(1);
        int streak = 0;
        while (met.contains(week)) {
            streak++;
            week = week.minusWeeks(1);
        }
        return new AdminMetricsDto.GateA(streak, GATE_A_WEEKS, weeks.stream().map(met::contains).toList());
    }

    private static ZoneFigures figures(ResultSet rs, Map<String, ZoneFigures> zones, ZoneFigures total) throws SQLException {
        if (rs.getBoolean("is_total")) {
            return total;
        }
        ZoneFigures figures = zones.computeIfAbsent(rs.getString("city"), key -> new ZoneFigures(null));
        figures.offerName(rs.getString("zone_name"), rs.getString("own_name"));
        return figures;
    }

    private static java.sql.Timestamp ts(Instant instant) {
        return java.sql.Timestamp.from(instant);
    }

    /** Buckets outside the window (an event right on its edge) are ignored. */
    private static void set(long[] values, int index, long value) {
        if (index >= 0 && index < values.length) {
            values[index] = value;
        }
    }

    private static long sum(long[] values) {
        return Arrays.stream(values).sum();
    }

    private static List<Long> list(long[] values) {
        return Arrays.stream(values).boxed().toList();
    }

    /** The figures of a city while they are read. */
    private static final class ZoneFigures {
        String name;
        /** Whether {@link #name} is the name of a zone, which wins over any written by hand. */
        boolean zoneName;
        final long[] attendees = new long[WEEKS];
        final long[] monthlyAttendees = new long[MONTHS];
        final long[] celebrated = new long[WEEKS];
        final long[] active = new long[WEEKS];
        final long[] organizers = new long[WEEKS];

        ZoneFigures(String name) {
            this.name = name;
        }

        void offerName(String zone, String own) {
            if (zone != null) {
                if (!zoneName) {
                    name = zone;
                    zoneName = true;
                }
            } else if (!zoneName && own != null && (name == null || own.compareTo(name) < 0)) {
                name = own;
            }
        }

        AdminMetricsDto.Zone toDto() {
            return new AdminMetricsDto.Zone(name, list(attendees), list(monthlyAttendees), list(celebrated), list(active), list(organizers));
        }
    }
}
