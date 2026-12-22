package io.github.yagogefaell.asaltamontes.event.repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.support.PageableExecutionUtils;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityMember;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.event.domain.AttendeeStatus;
import io.github.yagogefaell.asaltamontes.event.domain.Event;
import io.github.yagogefaell.asaltamontes.event.domain.EventAttendee;
import io.github.yagogefaell.asaltamontes.event.domain.EventSchedule;
import io.github.yagogefaell.asaltamontes.event.domain.EventStatus;
import io.github.yagogefaell.asaltamontes.event.domain.EventLevel;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.domain.Tag;
import io.github.yagogefaell.asaltamontes.event.dto.TagDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventAttendeePreviewDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventFilter;
import io.github.yagogefaell.asaltamontes.event.dto.EventSummaryDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserBlock;
import io.github.yagogefaell.asaltamontes.user.domain.UserFollow;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Built with the Criteria API: only the filters that were given end up in the SQL, so each one can use its
 * index (a "param IS NULL OR ..." query cannot, and PostgreSQL cannot even infer the type of those params).
 */
public class EventSearchRepositoryImpl implements EventSearchRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<EventSummaryDto> search(Long userId, Instant from, EventFilter filter, Pageable pageable) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            // setFirstResult takes an int: past it there is nothing to show (BUG-125)
            return Page.empty(pageable);
        }
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();

        CriteriaQuery<EventSummaryDto> query = cb.createQuery(EventSummaryDto.class);
        Root<Event> e = query.from(Event.class);
        Join<Object, Object> community = e.join("community", JoinType.LEFT);
        selectSummary(cb, query, e, community);
        query.where(predicates(cb, query, e, community, userId, from, filter).toArray(Predicate[]::new));
        query.orderBy(cb.asc(e.get("startsAt")), cb.asc(e.get("id")));
        TypedQuery<EventSummaryDto> typed = entityManager.createQuery(query)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize());
        List<EventSummaryDto> content = withAttendeePreviews(typed.getResultList(), userId);

        return PageableExecutionUtils.getPage(content, pageable, () -> {
            CriteriaQuery<Long> count = cb.createQuery(Long.class);
            Root<Event> ce = count.from(Event.class);
            Join<Object, Object> cc = ce.join("community", JoinType.LEFT);
            count.select(cb.count(ce));
            count.where(predicates(cb, count, ce, cc, userId, from, filter).toArray(Predicate[]::new));
            return entityManager.createQuery(count).getSingleResult();
        });
    }

    @Override
    public Page<EventSummaryDto> drafts(Long userId, Pageable pageable) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            return Page.empty(pageable);
        }
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<EventSummaryDto> query = cb.createQuery(EventSummaryDto.class);
        Root<Event> e = query.from(Event.class);
        Join<Object, Object> community = e.join("community", JoinType.LEFT);
        selectSummary(cb, query, e, community);
        query.where(draftsOf(cb, query, e, community, userId).toArray(Predicate[]::new));
        query.orderBy(cb.asc(e.get("startsAt")), cb.asc(e.get("id")));
        List<EventSummaryDto> content = withTags(entityManager.createQuery(query)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList());
        return PageableExecutionUtils.getPage(content, pageable, () -> {
            CriteriaQuery<Long> count = cb.createQuery(Long.class);
            Root<Event> ce = count.from(Event.class);
            Join<Object, Object> cc = ce.join("community", JoinType.LEFT);
            count.select(cb.count(ce));
            count.where(draftsOf(cb, count, ce, cc, userId).toArray(Predicate[]::new));
            return entityManager.createQuery(count).getSingleResult();
        });
    }

    /** Mean radius of the Earth; the same number is written in the haversine of {@link #upcomingNear}. */
    static final double EARTH_RADIUS_KM = 6371.0;

    /**
     * Two steps (no N+1): the ids in native SQL, then the summaries of only those ids with the usual projection and
     * previews. The time window (at most 14 days) is what the indexes narrow down; inside it, the distance is a haversine
     * behind the bounding box of the circle (D-005: no PostGIS), so the trigonometry only runs for events in the box.
     */
    @Override
    @SuppressWarnings("unchecked")
    public List<EventSummaryDto> upcomingNear(Long userId, Instant now, Instant until, Around around, int limit) {
        // The window first, materialized, each half on its own index (they cannot overlap: ends_at set or null). Left to
        // itself, with 14 days the planner walked idx_events_starts_at from the oldest event to get the order: 95 ms with
        // 300k events, growing with the history. Like this, 3.5 ms (measured in T59a).
        StringBuilder sql = new StringBuilder("""
                WITH e AS MATERIALIZED (
                    SELECT id, starts_at, organizer_id, community_id, visibility, latitude, longitude FROM events
                    WHERE status = 'SCHEDULED' AND ends_at >= :now AND starts_at <= :until
                    UNION ALL
                    SELECT id, starts_at, organizer_id, community_id, visibility, latitude, longitude FROM events
                    WHERE status = 'SCHEDULED' AND ends_at IS NULL AND starts_at >= :startedSince AND starts_at <= :until
                )
                SELECT e.id FROM e
                JOIN users o ON o.id = e.organizer_id
                WHERE o.deletion_requested_at IS NULL
                  -- BUG-192: nor of one suspended right now (as the public link)
                  AND NOT o.suspended_permanently AND (o.suspended_until IS NULL OR o.suspended_until <= now())
                  -- BUG-160 (D-078): nothing of a community that expelled her, the public ones included
                  AND (e.community_id IS NULL OR e.community_id NOT IN (
                          SELECT mb.community_id FROM community_members mb
                          WHERE mb.user_account_id = :me AND mb.status = 'BANNED'))
                  AND NOT EXISTS (
                      SELECT 1 FROM user_blocks b
                      WHERE (b.blocker_id = :me AND b.blocked_id = e.organizer_id)
                         OR (b.blocked_id = :me AND b.blocker_id = e.organizer_id))
                  AND (EXISTS (
                          SELECT 1 FROM community_members m
                          WHERE m.community_id = e.community_id AND m.user_account_id = :me AND m.status <> 'BANNED')
                       -- T72: the FRIENDS ones of her friends (or hers), and (T94) the restricted ones she is in, come in
                       -- like those of her communities, whatever the distance. Written as IN over her own small sets
                       -- (hashed once): as correlated EXISTS the estimated cost crossed the JIT optimization threshold and
                       -- the query went from 15 ms to 500+ ms compiling (measured with 300k events)
                       OR (e.visibility <> 'PUBLIC'
                           AND (e.id IN (SELECT a.event_id FROM event_attendees a
                                         WHERE a.user_id = :me AND a.status <> 'CANCELLED')
                                OR (e.visibility = 'FRIENDS'
                                    AND (e.organizer_id = :me
                                         OR e.organizer_id IN (SELECT f.following_id FROM user_follow f
                                                               JOIN user_follow back ON back.follower_id = f.following_id
                                                                                    AND back.following_id = :me
                                                               WHERE f.follower_id = :me)))
                                -- T94: her followers
                                OR (e.visibility = 'FOLLOWERS'
                                    AND (e.organizer_id = :me
                                         OR e.organizer_id IN (SELECT f.following_id FROM user_follow f
                                                               WHERE f.follower_id = :me)))))
                """);
        double[] box = around == null ? null : boundingBox(around);
        if (around != null) {
            sql.append("""
                       OR (e.visibility = 'PUBLIC'
                           AND e.latitude BETWEEN :minLat AND :maxLat AND e.longitude BETWEEN :minLng AND :maxLng
                           AND 2 * 6371.0 * asin(least(1.0, sqrt(
                                   power(sin(radians(e.latitude - :lat) / 2), 2)
                                   + cos(radians(:lat)) * cos(radians(e.latitude))
                                     * power(sin(radians(e.longitude - :lng) / 2), 2)))) <= :radius)
                    """);
        }
        sql.append("""
                  )
                ORDER BY e.starts_at, e.id
                LIMIT :limit
                """);
        Query ids = entityManager.createNativeQuery(sql.toString())
                .setParameter("now", now)
                .setParameter("startedSince", now.minus(EventSchedule.DEFAULT_DURATION))
                .setParameter("until", until)
                .setParameter("me", userId)
                .setParameter("limit", limit);
        if (around != null) {
            ids.setParameter("minLat", box[0]).setParameter("maxLat", box[1])
                    .setParameter("minLng", box[2]).setParameter("maxLng", box[3])
                    .setParameter("lat", around.latitude()).setParameter("lng", around.longitude())
                    .setParameter("radius", around.radiusKm());
        }
        List<Long> found = ((List<Number>) ids.getResultList()).stream().map(Number::longValue).toList();
        if (found.isEmpty()) {
            return List.of();
        }
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<EventSummaryDto> query = cb.createQuery(EventSummaryDto.class);
        Root<Event> e = query.from(Event.class);
        Join<Object, Object> community = e.join("community", JoinType.LEFT);
        selectSummary(cb, query, e, community);
        query.where(e.get("id").in(found));
        query.orderBy(cb.asc(e.get("startsAt")), cb.asc(e.get("id")));
        return withAttendeePreviews(entityManager.createQuery(query).getResultList(), userId);
    }

    /** How many events of the box and the window are looked at before the distance is checked (T78). */
    private static final int SIMILAR_CANDIDATES = 50;

    /**
     * The usual visibility predicates of {@link #search} and the box of the circle in SQL; the exact distance and the order
     * by closeness in time in Java, over a handful of rows (a 2 km box and a window of a couple of hours).
     */
    @Override
    public List<EventSummaryDto> similar(Long userId, Instant now, Instant from, Instant to, Around around, int limit) {
        double[] box = boundingBox(around);
        EventFilter inBox = new EventFilter(null, to, null, null, null, null, null, box[0], box[1], box[2], box[3],
                false, false, null, false, null);
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<EventSummaryDto> query = cb.createQuery(EventSummaryDto.class);
        Root<Event> e = query.from(Event.class);
        Join<Object, Object> community = e.join("community", JoinType.LEFT);
        selectSummary(cb, query, e, community);
        List<Predicate> where = predicates(cb, query, e, community, userId, now, inBox);
        where.add(cb.greaterThan(e.get("startsAt"), now));
        where.add(cb.greaterThanOrEqualTo(e.get("startsAt"), from));
        query.where(where.toArray(Predicate[]::new));
        query.orderBy(cb.asc(e.get("startsAt")), cb.asc(e.get("id")));
        Instant centre = from.plus(java.time.Duration.between(from, to).dividedBy(2));
        List<EventSummaryDto> near = entityManager.createQuery(query).setMaxResults(SIMILAR_CANDIDATES).getResultList().stream()
                .filter(s -> s.latitude() != null && s.longitude() != null
                        && distanceKm(around.latitude(), around.longitude(), s.latitude(), s.longitude()) <= around.radiusKm())
                .sorted(java.util.Comparator.comparing(s -> java.time.Duration.between(centre, s.startsAt()).abs()))
                .limit(limit)
                .toList();
        return withAttendeePreviews(near, userId);
    }

    /** The haversine of {@link #upcomingNear}, in Java. */
    static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }

    /**
     * {minLat, maxLat, minLng, maxLng} of the smallest box that holds the circle (on a sphere, like the haversine).
     * Near a pole or across the antimeridian the longitude is not narrowed: the haversine alone decides there.
     */
    static double[] boundingBox(Around around) {
        double angular = around.radiusKm() / EARTH_RADIUS_KM;
        double dLat = Math.toDegrees(angular);
        double minLat = around.latitude() - dLat;
        double maxLat = around.latitude() + dLat;
        if (minLat <= -90 || maxLat >= 90) {
            return new double[] {Math.max(minLat, -90), Math.min(maxLat, 90), -180, 180};
        }
        double dLng = Math.toDegrees(Math.asin(Math.sin(angular) / Math.cos(Math.toRadians(around.latitude()))));
        double minLng = around.longitude() - dLng;
        double maxLng = around.longitude() + dLng;
        if (minLng < -180 || maxLng > 180) {
            return new double[] {minLat, maxLat, -180, 180};
        }
        return new double[] {minLat, maxLat, minLng, maxLng};
    }

    /**
     * Her drafts that she can still publish (security review of T57b): the ones signed by a community only while she is
     * its staff; the ones in a community only while she is an active member (expelled, they are cancelled anyway).
     */
    private static List<Predicate> draftsOf(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Event> e,
            Join<Object, Object> community, Long userId) {
        Subquery<Integer> staff = query.subquery(Integer.class);
        Root<CommunityMember> s = staff.from(CommunityMember.class);
        staff.select(cb.literal(1)).where(
                cb.equal(s.get("community"), community),
                cb.equal(s.get("userAccount").get("id"), userId),
                cb.notEqual(s.get("status"), MemberStatus.BANNED),
                s.get("role").in(CommunityRole.OWNER, CommunityRole.MODERATOR));
        Subquery<Integer> active = query.subquery(Integer.class);
        Root<CommunityMember> a = active.from(CommunityMember.class);
        active.select(cb.literal(1)).where(
                cb.equal(a.get("community"), community),
                cb.equal(a.get("userAccount").get("id"), userId),
                cb.equal(a.get("status"), MemberStatus.ACTIVE));
        return List.of(
                cb.equal(e.get("organizer").get("id"), userId),
                cb.equal(e.get("status"), EventStatus.DRAFT),
                cb.or(
                        cb.and(cb.isTrue(e.get("hostedByCommunity")), cb.exists(staff)),
                        cb.and(cb.isFalse(e.get("hostedByCommunity")), cb.or(cb.isNull(e.get("community")), cb.exists(active)))));
    }

    private static void selectSummary(CriteriaBuilder cb, CriteriaQuery<EventSummaryDto> query, Root<Event> e,
            Join<Object, Object> community) {
        Join<Object, Object> organizer = e.join("organizer");
        Instant now = Instant.now();
        query.select(cb.construct(EventSummaryDto.class,
                e.get("publicId"), e.get("title"), e.get("type"), e.get("startsAt"), e.get("timezone"),
                e.get("meetingPointName"), e.get("city"), e.get("distanceKm"), e.get("elevationGainM"),
                e.get("capacity"), e.get("attendeeCount"),
                // A deleted community (BUG-152) is not shown
                cb.<String>selectCase().when(cb.isNull(community.get("deletedAt")), community.<String>get("slug")).otherwise(cb.nullLiteral(String.class)),
                cb.<String>selectCase().when(cb.isNull(community.get("deletedAt")), community.<String>get("name")).otherwise(cb.nullLiteral(String.class)),
                cb.<Boolean>selectCase().when(cb.isNotNull(community.get("verifiedAt")), true).otherwise(false),
                organizer.get("username"),
                cb.<Boolean>selectCase().when(cb.isNotNull(organizer.get("verifiedAt")), true).otherwise(false),
                e.get("imageUrl"),
                e.get("latitude"), e.get("longitude"), inProgress(cb, e, now), finished(cb, e, now),
                e.get("level"), e.get("terrain"), e.get("paceMinSPerKm"), e.get("paceMaxSPerKm"),
                e.get("noOneLeftBehind"), e.get("hostedByCommunity")));
    }

    /**
     * Not over at {@code instant} (BUG-128): its end, or its start plus the default duration when it has none, is not before
     * it. Written without arithmetic on the column so idx_events_starts_at serves the no-end branch.
     */
    private static Predicate endsAtOrAfter(CriteriaBuilder cb, Root<Event> e, Instant instant) {
        return cb.or(
                cb.greaterThanOrEqualTo(e.get("endsAt"), instant),
                cb.and(cb.isNull(e.get("endsAt")),
                        cb.greaterThanOrEqualTo(e.get("startsAt"), instant.minus(EventSchedule.DEFAULT_DURATION))));
    }

    private static Expression<Boolean> inProgress(CriteriaBuilder cb, Root<Event> e, Instant now) {
        return cb.<Boolean>selectCase()
                .when(cb.and(cb.lessThanOrEqualTo(e.get("startsAt"), now), endsAtOrAfter(cb, e, now)), true)
                .otherwise(false);
    }

    /** Over at {@code now} (BUG-231), as {@link EventSchedule#isOver}: its end, or its start plus the default duration, is before it. */
    private static Expression<Boolean> finished(CriteriaBuilder cb, Root<Event> e, Instant now) {
        return cb.<Boolean>selectCase()
                .when(cb.or(
                        cb.lessThan(e.get("endsAt"), now),
                        cb.and(cb.isNull(e.get("endsAt")),
                                cb.lessThan(e.get("startsAt"), now.minus(EventSchedule.DEFAULT_DURATION)))), true)
                .otherwise(false);
    }

    private static final String ACCENTED = "áàäâãåéèëêíìïîóòöôõúùüûñç";
    private static final String PLAIN = "aaaaaaeeeeiiiiooooouuuunc";

    // lower + translate stands in for unaccent, which would need an extension in the database
    private static Expression<String> folded(CriteriaBuilder cb, Expression<String> text) {
        return cb.function("translate", String.class, cb.lower(text), cb.literal(ACCENTED), cb.literal(PLAIN));
    }

    /** Same folding as {@link #folded} for the text typed by her. */
    static String fold(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(lower.length());
        for (char c : lower.toCharArray()) {
            int i = ACCENTED.indexOf(c);
            out.append(i >= 0 ? PLAIN.charAt(i) : c);
        }
        return out.toString();
    }

    /**
     * Up to 3 people going per event of the page, in ONE extra query whatever the page size (no N+1). Blocked
     * users in either direction (D-022) and inactive accounts (same rule as the attendee list, BUG-126) are left out.
     */
    @SuppressWarnings("unchecked")
    private List<EventSummaryDto> withAttendeePreviews(List<EventSummaryDto> page, Long userId) {
        if (page.isEmpty()) {
            return page;
        }
        List<Object[]> rows = entityManager.createNativeQuery("""
                SELECT t.event_public_id, t.username, t.full_name, t.profile_picture_url, t.avatar_media_id
                FROM (
                    SELECT e.public_id AS event_public_id, u.username, p.full_name, p.profile_picture_url,
                           p.avatar_media_id,
                           row_number() OVER (PARTITION BY a.event_id ORDER BY a.joined_at, a.id) AS rn
                    FROM event_attendees a
                    JOIN events e ON e.id = a.event_id
                    JOIN users u ON u.id = a.user_id
                    LEFT JOIN user_profiles p ON p.user_id = u.id
                    WHERE e.public_id IN (:ids) AND a.status = 'GOING' AND u.deletion_requested_at IS NULL
                      AND u.deleted_at IS NULL AND u.suspended_permanently = false
                      AND (u.suspended_until IS NULL OR u.suspended_until <= now())
                      AND (u.id = :me OR NOT EXISTS (
                          SELECT 1 FROM user_blocks bl
                          WHERE (bl.blocker_id = :me AND bl.blocked_id = u.id)
                             OR (bl.blocked_id = :me AND bl.blocker_id = u.id)))
                ) t
                WHERE t.rn <= 3
                ORDER BY t.event_public_id, t.rn
                """)
                .setParameter("ids", page.stream().map(EventSummaryDto::id).toList())
                .setParameter("me", userId)
                .getResultList();
        Map<UUID, List<EventAttendeePreviewDto>> byEvent = new LinkedHashMap<>();
        for (Object[] r : rows) {
            String picture = (String) r[3];
            String thumb = picture == null || picture.isBlank() ? null
                    : r[4] != null ? picture.replaceFirst("/medium\\.jpg$", "/thumb.jpg") : picture;
            byEvent.computeIfAbsent((UUID) r[0], k -> new ArrayList<>()).add(new EventAttendeePreviewDto(
                    (String) r[1], (String) r[2], thumb == null ? null : new EventAttendeePreviewDto.Avatar(thumb)));
        }
        // T56b: her own place in each event of the page, in one more query whatever the page size
        Map<UUID, String> mine = new HashMap<>();
        for (Object[] r : (List<Object[]>) entityManager.createNativeQuery("""
                SELECT e.public_id, a.status FROM event_attendees a
                JOIN events e ON e.id = a.event_id
                WHERE e.public_id IN (:ids) AND a.user_id = :me AND a.status IN ('GOING', 'WAITLIST', 'MAYBE')
                """)
                .setParameter("ids", page.stream().map(EventSummaryDto::id).toList())
                .setParameter("me", userId)
                .getResultList()) {
            mine.put((UUID) r[0], (String) r[1]);
        }
        return withTags(page.stream()
                .map(s -> s.withAttendeePreview(byEvent.getOrDefault(s.id(), List.of())).withMyStatus(mine.get(s.id())))
                .toList());
    }

    /** T84: the active tags of each event of the page, in ONE extra query whatever the page size (no N+1). */
    @SuppressWarnings("unchecked")
    private List<EventSummaryDto> withTags(List<EventSummaryDto> page) {
        if (page.isEmpty()) {
            return page;
        }
        Map<UUID, List<TagDto>> byEvent = new HashMap<>();
        for (Object[] r : (List<Object[]>) entityManager.createNativeQuery("""
                SELECT e.public_id, t.slug, t.name FROM event_tags et
                JOIN events e ON e.id = et.event_id
                JOIN tags t ON t.id = et.tag_id
                WHERE e.public_id IN (:ids) AND t.active
                ORDER BY e.public_id, t.position, t.name
                """)
                .setParameter("ids", page.stream().map(EventSummaryDto::id).toList())
                .getResultList()) {
            byEvent.computeIfAbsent((UUID) r[0], k -> new ArrayList<>()).add(new TagDto((String) r[1], (String) r[2]));
        }
        return page.stream().map(s -> s.withTags(byEvent.getOrDefault(s.id(), List.of()))).toList();
    }

    /** T72 (D-059): a FRIENDS event is seen by her friends (they follow each other), a FOLLOWERS one by her followers, and any event by whoever is in it (T94). */
    private static Predicate insideOrFriend(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Event> e, Long userId) {
        Subquery<Integer> inside = query.subquery(Integer.class);
        Root<EventAttendee> a = inside.from(EventAttendee.class);
        inside.select(cb.literal(1)).where(
                cb.equal(a.get("event"), e),
                cb.equal(a.get("user").get("id"), userId),
                cb.notEqual(a.get("status"), AttendeeStatus.CANCELLED));
        Subquery<Integer> followsHer = query.subquery(Integer.class);
        Root<UserFollow> f1 = followsHer.from(UserFollow.class);
        followsHer.select(cb.literal(1)).where(
                cb.equal(f1.get("follower").get("id"), userId),
                cb.equal(f1.get("following"), e.get("organizer")));
        Subquery<Integer> followedByHer = query.subquery(Integer.class);
        Root<UserFollow> f2 = followedByHer.from(UserFollow.class);
        followedByHer.select(cb.literal(1)).where(
                cb.equal(f2.get("follower"), e.get("organizer")),
                cb.equal(f2.get("following").get("id"), userId));
        Subquery<Integer> follower = query.subquery(Integer.class);
        Root<UserFollow> f3 = follower.from(UserFollow.class);
        follower.select(cb.literal(1)).where(
                cb.equal(f3.get("follower").get("id"), userId),
                cb.equal(f3.get("following"), e.get("organizer")));
        // T94: being in it counts for any visibility (a community may close its events after she joined); an expulsion
        // hides it anyway (BUG-074, BUG-160: in predicates)
        return cb.or(cb.exists(inside),
                cb.and(cb.equal(e.get("visibility"), EventVisibility.FRIENDS), cb.exists(followsHer), cb.exists(followedByHer)),
                // T94: her followers (she follows the organizer, accepted)
                cb.and(cb.equal(e.get("visibility"), EventVisibility.FOLLOWERS), cb.exists(follower)));
    }

    private List<Predicate> predicates(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Event> e,
            Join<Object, Object> community, Long userId, Instant from, EventFilter f) {
        List<Predicate> where = new ArrayList<>();
        where.add(endsAtOrAfter(cb, e, from));
        where.add(cb.equal(e.get("status"), EventStatus.SCHEDULED));
        where.addAll(visibleTo(cb, query, e, community, userId));
        filters(cb, query, e, community, userId, f, where);
        return where;
    }

    /** Whether the user may see the event, whatever its date: the same rules as the detail page (EventService.canView). */
    private static List<Predicate> visibleTo(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Event> e,
            Join<Object, Object> community, Long userId) {
        List<Predicate> where = new ArrayList<>();
        // Visible: public, her own, of a community she belongs to (not banned), (T72) a FRIENDS one of a friend, or (T72,
        // T94) one she is already in
        Subquery<Integer> member = query.subquery(Integer.class);
        Root<CommunityMember> m = member.from(CommunityMember.class);
        member.select(cb.literal(1)).where(
                cb.equal(m.get("community"), community),
                cb.equal(m.get("userAccount").get("id"), userId),
                cb.notEqual(m.get("status"), MemberStatus.BANNED));
        where.add(cb.or(
                cb.equal(e.get("visibility"), EventVisibility.PUBLIC),
                cb.and(cb.equal(e.get("organizer").get("id"), userId), cb.isNull(e.get("community"))),
                cb.exists(member),
                insideOrFriend(cb, query, e, userId)));

        // BUG-160 (D-078): none of a community that expelled her, the public ones included
        Subquery<Integer> banned = query.subquery(Integer.class);
        Root<CommunityMember> mb = banned.from(CommunityMember.class);
        banned.select(cb.literal(1)).where(
                cb.equal(mb.get("community"), community),
                cb.equal(mb.get("userAccount").get("id"), userId),
                cb.equal(mb.get("status"), MemberStatus.BANNED));
        where.add(cb.not(cb.exists(banned)));

        // T24c: the events of an account that asked to be deleted are hidden until she recovers it (or they are cancelled by the purge)
        where.add(cb.isNull(e.get("organizer").get("deletionRequestedAt")));
        // BUG-192: and those of one suspended right now, while it lasts (as the public link, PublicEventService)
        where.add(cb.isFalse(e.get("organizer").get("suspendedPermanently")));
        where.add(cb.or(cb.isNull(e.get("organizer").get("suspendedUntil")),
                cb.lessThanOrEqualTo(e.get("organizer").<LocalDateTime>get("suspendedUntil"), cb.localDateTime())));

        // D-022: no events of users blocked in either direction (one NOT EXISTS on the PK-indexed user_blocks)
        Subquery<Integer> blocked = query.subquery(Integer.class);
        Root<UserBlock> block = blocked.from(UserBlock.class);
        blocked.select(cb.literal(1)).where(cb.or(
                cb.and(cb.equal(block.get("blocker").get("id"), userId),
                        cb.equal(block.get("blocked"), e.get("organizer"))),
                cb.and(cb.equal(block.get("blocked").get("id"), userId),
                        cb.equal(block.get("blocker"), e.get("organizer")))));
        where.add(cb.not(cb.exists(blocked)));
        return where;
    }

    private static void filters(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Event> e,
            Join<Object, Object> community, Long userId, EventFilter f, List<Predicate> where) {
        if (f.to() != null) {
            where.add(cb.lessThanOrEqualTo(e.get("startsAt"), f.to()));
        }
        if (f.type() != null) {
            where.add(cb.equal(e.get("type"), f.type()));
        }
        if (f.communityId() != null) {
            where.add(cb.equal(community.get("publicId"), f.communityId()));
        }
        if (f.city() != null && !f.city().isBlank()) {
            where.add(cb.equal(cb.lower(e.get("city")), f.city().strip().toLowerCase()));
        }
        if (f.q() != null) {
            // Case and accent insensitive, % and _ typed by her are searched literally
            String pattern = "%" + fold(f.q()).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            where.add(cb.or(
                    cb.like(folded(cb, e.get("title")), pattern, '\\'),
                    cb.like(folded(cb, e.get("city")), pattern, '\\'),
                    cb.like(folded(cb, e.get("meetingPointName")), pattern, '\\')));
        }
        if (f.minDistance() != null) {
            where.add(cb.greaterThanOrEqualTo(e.get("distanceKm"), f.minDistance()));
        }
        if (f.maxDistance() != null) {
            where.add(cb.lessThanOrEqualTo(e.get("distanceKm"), f.maxDistance()));
        }
        if (f.minLat() != null) { // the service guarantees the box is complete
            where.add(cb.between(e.get("latitude"), f.minLat(), f.maxLat()));
            where.add(cb.between(e.get("longitude"), f.minLng(), f.maxLng()));
        }
        if (f.organizerMe()) {
            where.add(cb.equal(e.get("organizer").get("id"), userId));
        }
        if (f.attendingMe()) {
            Subquery<Integer> attending = query.subquery(Integer.class);
            Root<EventAttendee> a = attending.from(EventAttendee.class);
            attending.select(cb.literal(1)).where(
                    cb.equal(a.get("event"), e),
                    cb.equal(a.get("user").get("id"), userId),
                    a.get("status").in(AttendeeStatus.GOING, AttendeeStatus.WAITLIST));
            where.add(cb.exists(attending));
        }
        if (f.organizerKey() != null) {
            where.add(cb.equal(e.get("organizer").get("id"), f.organizerKey()));
        }
        if (f.traits() != null) {
            traits(cb, query, e, f.traits(), where);
        }
        if (f.followedByMe()) {
            Subquery<Integer> followed = query.subquery(Integer.class);
            Root<UserFollow> follow = followed.from(UserFollow.class);
            followed.select(cb.literal(1)).where(
                    cb.equal(follow.get("follower").get("id"), userId),
                    cb.equal(follow.get("following"), e.get("organizer")));
            where.add(cb.exists(followed));
        }
    }

    /** T84: see {@link EventFilter.Traits}. */
    private static void traits(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Event> e, EventFilter.Traits t,
            List<Predicate> where) {
        if (t.level() == EventLevel.ALL) {
            where.add(cb.or(cb.isNull(e.get("level")), cb.equal(e.get("level"), EventLevel.ALL)));
        } else if (t.level() != null) {
            where.add(cb.or(cb.isNull(e.get("level")), e.get("level").in(t.level(), EventLevel.ALL)));
        }
        if (t.terrain() != null) {
            where.add(cb.equal(e.get("terrain"), t.terrain()));
        }
        if (t.paceSPerKm() != null) {
            // Without pace, for every pace (D-066.2); paceMin is the fastest (fewer seconds per km)
            Expression<Integer> min = e.get("paceMinSPerKm");
            Expression<Integer> max = e.get("paceMaxSPerKm");
            where.add(cb.and(
                    cb.or(cb.isNull(min), cb.lessThanOrEqualTo(min, t.paceSPerKm())),
                    cb.or(cb.isNull(max), cb.greaterThanOrEqualTo(max, t.paceSPerKm()))));
        }
        if (t.tag() != null) {
            // One EXISTS on the PK of event_tags; an inactive tag filters nothing in (it is not shown either)
            Subquery<Integer> tagged = query.subquery(Integer.class);
            Root<Event> te = tagged.correlate(e);
            Join<Event, Tag> tag = te.join("tags");
            tagged.select(cb.literal(1)).where(cb.equal(tag.get("slug"), t.tag()), cb.isTrue(tag.get("active")));
            where.add(cb.exists(tagged));
        }
        if (t.timeOfDay() != null) {
            // Hour of the start in the time zone of the event (timestamptz → local timestamp)
            Expression<Integer> hour = cb.function("date_part", Double.class, cb.literal("hour"),
                    cb.function("timezone", java.time.LocalDateTime.class, e.get("timezone"), e.get("startsAt")))
                    .as(Integer.class);
            EventFilter.TimeOfDay d = t.timeOfDay();
            where.add(d.fromHour < d.toHour
                    ? cb.and(cb.greaterThanOrEqualTo(hour, d.fromHour), cb.lessThan(hour, d.toHour))
                    : cb.or(cb.greaterThanOrEqualTo(hour, d.fromHour), cb.lessThan(hour, d.toHour)));
        }
    }

    @Override
    public Page<EventSummaryDto> attended(Long viewerId, Long attendeeId, Pageable pageable) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            return Page.empty(pageable);
        }
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<EventSummaryDto> query = cb.createQuery(EventSummaryDto.class);
        Root<Event> e = query.from(Event.class);
        Join<Object, Object> community = e.join("community", JoinType.LEFT);
        selectSummary(cb, query, e, community);
        query.where(attendedBy(cb, query, e, community, viewerId, attendeeId).toArray(Predicate[]::new));
        query.orderBy(cb.desc(e.get("startsAt")), cb.desc(e.get("id")));
        List<EventSummaryDto> content = withAttendeePreviews(entityManager.createQuery(query)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList(), viewerId);
        return PageableExecutionUtils.getPage(content, pageable, () -> {
            CriteriaQuery<Long> count = cb.createQuery(Long.class);
            Root<Event> ce = count.from(Event.class);
            Join<Object, Object> cc = ce.join("community", JoinType.LEFT);
            count.select(cb.count(ce));
            count.where(attendedBy(cb, count, ce, cc, viewerId, attendeeId).toArray(Predicate[]::new));
            return entityManager.createQuery(count).getSingleResult();
        });
    }

    @Override
    public Page<EventSummaryDto> pastOfCommunity(Long userId, UUID communityId, Instant now, Pageable pageable) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            return Page.empty(pageable);
        }
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<EventSummaryDto> query = cb.createQuery(EventSummaryDto.class);
        Root<Event> e = query.from(Event.class);
        Join<Object, Object> community = e.join("community", JoinType.LEFT);
        selectSummary(cb, query, e, community);
        query.where(pastOf(cb, query, e, community, userId, communityId, now).toArray(Predicate[]::new));
        query.orderBy(cb.desc(e.get("startsAt")), cb.desc(e.get("id")));
        List<EventSummaryDto> content = withAttendeePreviews(entityManager.createQuery(query)
                .setFirstResult((int) pageable.getOffset())
                .setMaxResults(pageable.getPageSize())
                .getResultList(), userId);
        return PageableExecutionUtils.getPage(content, pageable, () -> {
            CriteriaQuery<Long> count = cb.createQuery(Long.class);
            Root<Event> ce = count.from(Event.class);
            Join<Object, Object> cc = ce.join("community", JoinType.LEFT);
            count.select(cb.count(ce));
            count.where(pastOf(cb, count, ce, cc, userId, communityId, now).toArray(Predicate[]::new));
            return entityManager.createQuery(count).getSingleResult();
        });
    }

    /** Published, of the community, over at {@code now} (the complement of the upcoming list) and visible to her. */
    private static List<Predicate> pastOf(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Event> e,
            Join<Object, Object> community, Long userId, UUID communityId, Instant now) {
        List<Predicate> where = new ArrayList<>();
        where.add(cb.equal(community.get("publicId"), communityId));
        where.add(cb.equal(e.get("status"), EventStatus.SCHEDULED));
        // Not NOT(endsAtOrAfter): with ends_at null its first half is NULL and the negation would drop the row
        where.add(cb.or(
                cb.lessThan(e.get("endsAt"), now),
                cb.and(cb.isNull(e.get("endsAt")),
                        cb.lessThan(e.get("startsAt"), now.minus(EventSchedule.DEFAULT_DURATION)))));
        where.addAll(visibleTo(cb, query, e, community, userId));
        return where;
    }

    /**
     * T90: published events where she is going and her attendance is confirmed (the number of her profile), that the
     * viewer may also see: a friend outside a members-only community does not learn of its events through her.
     */
    private static List<Predicate> attendedBy(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Event> e,
            Join<Object, Object> community, Long viewerId, Long attendeeId) {
        Subquery<Integer> went = query.subquery(Integer.class);
        Root<EventAttendee> a = went.from(EventAttendee.class);
        went.select(cb.literal(1)).where(
                cb.equal(a.get("event"), e),
                cb.equal(a.get("user").get("id"), attendeeId),
                cb.equal(a.get("status"), AttendeeStatus.GOING),
                cb.isTrue(a.get("attended")));
        List<Predicate> where = new ArrayList<>();
        where.add(cb.exists(went));
        where.add(cb.equal(e.get("status"), EventStatus.SCHEDULED));
        where.addAll(visibleTo(cb, query, e, community, viewerId));
        return where;
    }
}
