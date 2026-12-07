package io.github.yagogefaell.asaltamontes.community.service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.pagination.SortWhitelist;
import io.github.yagogefaell.asaltamontes.community.dto.MyCommunityDto;
import io.github.yagogefaell.asaltamontes.community.dto.PendingCommunitiesDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityJoinRequestRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository.MyCommunityRow;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository.NextEventRow;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/** The "Comunidades" tab (T29i/T31c): her communities with their next meetup, and what is waiting for her. */
@Service
@RequiredArgsConstructor
public class MyCommunitiesService {

    private static final int MAX_PAGE = 50;
    /** Pending lists are not paginated: nobody moderates or requests more than this many at once. */
    static final int PENDING_LIMIT = 50;
    // The last message of its chat until T65c archived the chats; now the day she joined (the key keeps its name)
    private static final String ACTIVITY = "m.joinedAt";
    private static final SortWhitelist SORT = new SortWhitelist(
            Map.of("name", "c.name", "memberCount", "c.memberCount", "createdAt", "c.createdAt", "activity", ACTIVITY),
            "activity");

    private final CommunityMemberRepository memberRepository;
    private final CommunityJoinRequestRepository joinRequestRepository;
    private final EventRepository eventRepository;

    /** Two statements whatever the page size (plus the count): the page and the next events. */
    @Transactional(readOnly = true)
    public Page<MyCommunityDto> myCommunities(UserAccount me, Pageable pageable) {
        int size = Math.min(pageable.getPageSize(), MAX_PAGE);
        Pageable page = pageable.getSort().isUnsorted()
                ? PageRequest.of(pageable.getPageNumber(), size,
                        JpaSort.unsafe(Sort.Direction.DESC, ACTIVITY).and(JpaSort.unsafe(Sort.Direction.ASC, "c.id")))
                : withStableTieBreak(SORT.apply(PageRequest.of(pageable.getPageNumber(), size, pageable.getSort())));
        Page<MyCommunityRow> rows = memberRepository.findMyCommunities(me.getId(), page);

        Map<Long, NextEventRow> nextEvents = new HashMap<>();
        if (rows.hasContent()) {
            eventRepository.findNextEventsOf(
                    rows.stream().map(MyCommunityRow::communityInternalId).toList(), Instant.now())
                    .forEach(e -> nextEvents.putIfAbsent(e.communityInternalId(), e));
        }
        return rows.map(r -> toDto(r, nextEvents.get(r.communityInternalId())));
    }

    /** Ties on name or memberCount fall back to the id, so pages do not shuffle (BUG-079). */
    private static Pageable withStableTieBreak(Pageable page) {
        return PageRequest.of(page.getPageNumber(), page.getPageSize(),
                page.getSort().and(JpaSort.unsafe(Sort.Direction.ASC, "c.id")));
    }

    private static MyCommunityDto toDto(MyCommunityRow r, NextEventRow next) {
        var nextEvent = next == null ? null
                : new MyCommunityDto.NextEvent(next.id(), next.title(), next.startsAt(), next.timezone());
        return new MyCommunityDto(r.id(), r.name(), r.slug(), r.imageUrl(), r.role(), r.memberCount(), r.visibility(),
                r.city(), r.province(), r.verified(), r.eventVisibility(), r.membersOpenEvents(), nextEvent);
    }

    @Transactional(readOnly = true)
    public PendingCommunitiesDto pending(UserAccount me) {
        return new PendingCommunitiesDto(
                joinRequestRepository.findToApprove(me.getId(), Limit.of(PENDING_LIMIT)),
                joinRequestRepository.findMine(me.getId(), Limit.of(PENDING_LIMIT)));
    }
}
