package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.event.dto.EventSummaryDto;
import io.github.yagogefaell.asaltamontes.event.dto.FeedEventDto;
import io.github.yagogefaell.asaltamontes.event.dto.FeedEventDto.Kind;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventSearchRepository.FeedCandidate;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/**
 * The event cards of the home feed (T59c, V-2): the published events of her communities and of the people she follows,
 * at the moment they were published, and once more the day before with «Mañana». Only the ones not over yet: an old card
 * with nothing to join is noise. The feed asks for the span of time its page of posts covers, so the cards are paged with
 * the posts and the cursor of the posts stays as it was.
 */
@Service
@RequiredArgsConstructor
public class FeedEventsService {

    /** At most this many cards in one page of posts: a quiet feed must not become a list of events. */
    public static final int MAX_PER_PAGE = 10;
    /** A «Mañana» card exists from the start of the day before; events starting later than this cannot have one yet. */
    private static final Duration TOMORROW_HORIZON = Duration.ofHours(50);
    private static final int TOMORROW_CANDIDATES = 50;

    private final EventRepository eventRepository;

    /**
     * Cards placed in {@code [from, before)}, newest first; {@code from} null is "from the beginning" (last page of posts)
     * and {@code before} null "up to now" (first page).
     */
    @Transactional(readOnly = true)
    public List<FeedEventDto> between(UserAccount viewer, Instant from, Instant before) {
        Instant now = Instant.now();
        List<Card> cards = new ArrayList<>();
        for (FeedCandidate c : eventRepository.inFeed(viewer.getId(), now, from, before, null, MAX_PER_PAGE)) {
            cards.add(new Card(c.id(), c.publicId(), c.publishedAt(), Kind.PUBLISHED));
        }
        for (FeedCandidate c : eventRepository.inFeed(viewer.getId(), now, null, null, now.plus(TOMORROW_HORIZON),
                TOMORROW_CANDIDATES)) {
            Instant at = dayBefore(c.startsAt(), c.timezone());
            // Published already within the day before: its own card says it, a second one right after would repeat it
            boolean shown = !at.isAfter(now) && c.publishedAt().isBefore(at)
                    && (from == null || !at.isBefore(from)) && (before == null || at.isBefore(before));
            if (shown) {
                cards.add(new Card(c.id(), c.publicId(), at, Kind.TOMORROW));
            }
        }
        if (cards.isEmpty()) {
            return List.of();
        }
        List<Card> page = cards.stream()
                .sorted(Comparator.comparing(Card::at).reversed().thenComparing(Card::kind).thenComparing(Card::id))
                .limit(MAX_PER_PAGE)
                .toList();
        Map<UUID, EventSummaryDto> summaries = eventRepository
                .summaries(page.stream().map(Card::id).distinct().toList(), viewer.getId()).stream()
                .collect(Collectors.toMap(EventSummaryDto::id, Function.identity()));
        return page.stream()
                .filter(card -> summaries.containsKey(card.publicId()))
                .map(card -> new FeedEventDto(summaries.get(card.publicId()), card.at(), card.kind()))
                .toList();
    }

    /** The start (00:00) of the day before the event, in its own zone. */
    static Instant dayBefore(Instant startsAt, String timezone) {
        ZoneId zone = ZoneId.of(timezone == null ? EventTimezones.UTC : timezone);
        return startsAt.atZone(zone).toLocalDate().minusDays(1).atStartOfDay(zone).toInstant();
    }

    private record Card(Long id, UUID publicId, Instant at, Kind kind) {}
}
