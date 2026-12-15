package io.github.yagogefaell.asaltamontes.event.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import io.github.yagogefaell.asaltamontes.event.dto.EventFilter;
import io.github.yagogefaell.asaltamontes.event.dto.EventSummaryDto;

/** Event listing with optional filters (T15c). Implemented by {@link EventSearchRepositoryImpl}. */
public interface EventSearchRepository {

    /**
     * Scheduled events starting at or after {@code from} that the user can see, soonest first. The COMMUNITY
     * visibility rule is always part of the query, whatever the filters are.
     */
    Page<EventSummaryDto> search(Long userId, Instant from, EventFilter filter, Pageable pageable);

    /** Her drafts (T57b), soonest first. Only the ones she organizes. */
    Page<EventSummaryDto> drafts(Long userId, Pageable pageable);

    /**
     * «Próximas cerca de ti» (T59a): published events not over at {@code now} and starting before {@code until}, of her
     * communities or, with {@code around}, public within its radius. Soonest first, at most {@code limit}. Same blocks
     * and hidden organizers as {@link #search}.
     */
    List<EventSummaryDto> upcomingNear(Long userId, Instant now, Instant until, Around around, int limit);

    /**
     * T78: published events she can see (the rules of {@link #search}) that start after {@code now}, between {@code from}
     * and {@code to}, inside {@code around}. The closest in time first, at most {@code limit}.
     */
    List<EventSummaryDto> similar(Long userId, Instant now, Instant from, Instant to, Around around, int limit);

    /**
     * T90 (D-072): the events {@code attendeeId} went to (confirmed attendance, D-063) that the viewer can see, the most
     * recent first. Who may ask for them is checked by the caller.
     */
    Page<EventSummaryDto> attended(Long viewerId, Long attendeeId, Pageable pageable);

    /**
     * T65b (D-053.5): published events of the community already over at {@code now} that the user can see (the rules of
     * {@link #search}), the most recent first. They go in the wall of the community page, after the upcoming ones.
     */
    Page<EventSummaryDto> pastOfCommunity(Long userId, UUID communityId, Instant now, Pageable pageable);

    /**
     * T59c (V-2): published events of her home feed, not over at {@code now}: of a community she is in (not banned) or
     * organized by someone she follows, that she may see (the rules of {@link #search}). With {@code publishedFrom}
     * (inclusive) and {@code publishedBefore} (exclusive) only the ones published in that span; with {@code startsBefore}
     * only the ones not started yet that start before it. The most recently published first, at most {@code limit}.
     */
    List<FeedCandidate> inFeed(Long userId, Instant now, Instant publishedFrom, Instant publishedBefore, Instant startsBefore,
            int limit);

    /** The summaries (with the faces of who goes and her status) of these events, in no particular order. */
    List<EventSummaryDto> summaries(List<Long> ids, Long userId);

    /** An event of her home feed before it becomes a card: {@code id} is internal and never leaves the server. */
    record FeedCandidate(Long id, UUID publicId, Instant publishedAt, Instant startsAt, String timezone) {}

    /** A circle on the map: the centre of her zone and how far to look from it. */
    record Around(double latitude, double longitude, double radiusKm) {}
}
