package io.github.yagogefaell.asaltamontes.community.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityMember;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityFiguresDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T69c-2 (D-061): «Cifras de la comunidad», the weekly figures of a verified community for its captains (owner and
 * moderators), over the last 12 ISO weeks in Europe/Madrid. Same definitions as the panel metrics (T69c,
 * {@code docs/ai/METRICAS.md}) restricted to the events of the community. Only counts leave this class.
 * <p>
 * Three small queries over the events of one community (index {@code events (community_id, starts_at)}), so no cache.
 */
@Service
public class CommunityFiguresService {

    static final int WEEKS = 12;
    static final MessageKey NOT_FOUND = MessageKey.of("community.notFound");
    static final MessageKey FORBIDDEN = MessageKey.of("community.figures.captainsOnly");

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final String TZ = "'Europe/Madrid'";
    /** Same end as the «¿Fuiste?» job (D-052.11) and the panel: its duration, else its end, else 3 h. */
    private static final String ENDS = "(e.starts_at + COALESCE(e.duration_min * interval '1 minute', e.ends_at - e.starts_at, interval '3 hours'))";

    private final JdbcTemplate jdbc;
    private final CommunityRepository communityRepository;
    private final CommunityMemberRepository memberRepository;
    private final Clock clock;

    @Autowired
    public CommunityFiguresService(JdbcTemplate jdbc, CommunityRepository communityRepository,
                                   CommunityMemberRepository memberRepository) {
        this(jdbc, communityRepository, memberRepository, Clock.systemDefaultZone());
    }

    CommunityFiguresService(JdbcTemplate jdbc, CommunityRepository communityRepository,
                            CommunityMemberRepository memberRepository, Clock clock) {
        this.jdbc = jdbc;
        this.communityRepository = communityRepository;
        this.memberRepository = memberRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CommunityFiguresDto figures(String slug, UserAccount user) {
        return compute(requireCaptainOfVerified(slug, user), clock.instant());
    }

    /**
     * 404 if the community does not exist (or was deleted or merged), she is banned from it (D-078) or she cannot see it
     * (private and not a member); 403 if she sees it but is not its owner or a moderator, or the community is not verified.
     */
    private Long requireCaptainOfVerified(String slug, UserAccount user) {
        Long communityId = communityRepository.findIdBySlug(slug).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        CommunityMember member = memberRepository.findByCommunityIdAndUserAccountId(communityId, user.getId()).orElse(null);
        if (member != null && member.getStatus() == MemberStatus.BANNED) {
            throw new NotFoundException(NOT_FOUND); // D-078: a banned user is out of everything of the community
        }
        if (member == null) {
            if (communityRepository.isPublic(communityId)) {
                throw new ForbiddenException(FORBIDDEN);
            }
            throw new NotFoundException(NOT_FOUND);
        }
        if (member.getRole() == CommunityRole.MEMBER || !isVerified(communityId)) {
            throw new ForbiddenException(FORBIDDEN);
        }
        return communityId;
    }

    private boolean isVerified(Long communityId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT verified_at IS NOT NULL FROM communities WHERE id = ?", Boolean.class, communityId));
    }

    private CommunityFiguresDto compute(Long communityId, Instant now) {
        LocalDate thisMonday = LocalDate.ofInstant(now, MADRID).with(DayOfWeek.MONDAY);
        List<LocalDate> weeks = new ArrayList<>();
        for (int i = WEEKS - 1; i >= 0; i--) {
            weeks.add(thisMonday.minusWeeks(i));
        }
        Timestamp from = Timestamp.from(weeks.get(0).atStartOfDay(MADRID).toInstant());
        Timestamp to = Timestamp.from(now);
        long[] attendees = new long[WEEKS];
        long[] celebrated = new long[WEEKS];
        long[] organizers = new long[WEEKS];

        // People with a confirmed attendance (D-063.4: «fue = sí»), each once per week; cancelled events never count
        jdbc.query("""
                SELECT date_trunc('week', e.starts_at AT TIME ZONE %s)::date AS week, COUNT(DISTINCT a.user_id) AS n
                FROM event_attendees a JOIN events e ON e.id = a.event_id
                WHERE e.community_id = ? AND a.attended AND e.status = 'SCHEDULED'
                  AND e.starts_at >= ? AND e.starts_at < ?
                GROUP BY 1
                """.formatted(TZ),
                rs -> { set(attendees, weeks.indexOf(rs.getObject("week", LocalDate.class)), rs.getLong("n")); },
                communityId, from, to);

        // Published events of the week that are already over
        jdbc.query("""
                SELECT date_trunc('week', e.starts_at AT TIME ZONE %s)::date AS week, COUNT(*) AS n
                FROM events e
                WHERE e.community_id = ? AND e.status = 'SCHEDULED' AND e.starts_at >= ? AND e.starts_at < ? AND %s <= ?
                GROUP BY 1
                """.formatted(TZ, ENDS),
                rs -> { set(celebrated, weeks.indexOf(rs.getObject("week", LocalDate.class)), rs.getLong("n")); },
                communityId, from, to, to);

        // Organizers of an event over in the 30 days up to the end of each week (the current one: up to now). The events
        // that can count are picked once (started before now, over after the 30 days before the first week)
        jdbc.query("""
                WITH ended AS (
                    SELECT e.organizer_id, %s AS ends FROM events e
                    WHERE e.community_id = ? AND e.status = 'SCHEDULED' AND e.starts_at < ?
                      AND %s > ?::timestamptz - interval '30 days'
                )
                SELECT w.week, COUNT(DISTINCT x.organizer_id) AS n
                FROM (SELECT d::date AS week, LEAST(((d::date + 7)::timestamp AT TIME ZONE %s), ?::timestamptz) AS upto
                      FROM generate_series(?::timestamp, ?::timestamp, interval '7 days') AS d) w
                JOIN ended x ON x.ends <= w.upto AND x.ends > w.upto - interval '30 days'
                GROUP BY w.week
                """.formatted(ENDS, ENDS, TZ),
                rs -> { set(organizers, weeks.indexOf(rs.getObject("week", LocalDate.class)), rs.getLong("n")); },
                communityId, to, from, to, weeks.get(0), weeks.get(WEEKS - 1));

        return new CommunityFiguresDto(List.copyOf(weeks), list(attendees), list(celebrated), list(organizers));
    }

    private static void set(long[] values, int index, long value) {
        if (index >= 0 && index < values.length) {
            values[index] = value;
        }
    }

    private static List<Long> list(long[] values) {
        return Arrays.stream(values).boxed().toList();
    }
}
