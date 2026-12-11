package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.common.exceptions.OpenEventsLimitException;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;

/**
 * T78 (D-062): anyone can organize, but at most {@code max} published events still to come at a time. Drafts do not count,
 * nor the events signed by a verified community; the captains of a verified community have no limit.
 */
@Component
public class OpenEventsLimit {

    private final EventRepository eventRepository;
    private final CommunityMemberRepository communityMemberRepository;
    private final UserAccountRepository userAccountRepository;
    private final io.github.yagogefaell.asaltamontes.event.repository.EventSeriesRepository seriesRepository;
    // Not final: OpenEventsLimitIT sets it on the shared test context, where it is off for the other ITs
    private int max;

    public OpenEventsLimit(EventRepository eventRepository, CommunityMemberRepository communityMemberRepository,
            UserAccountRepository userAccountRepository,
            io.github.yagogefaell.asaltamontes.event.repository.EventSeriesRepository seriesRepository,
            @Value("${asaltamontes.events.max-open-per-user:3}") int max) {
        this.eventRepository = eventRepository;
        this.communityMemberRepository = communityMemberRepository;
        this.userAccountRepository = userAccountRepository;
        this.seriesRepository = seriesRepository;
        this.max = max;
    }

    /**
     * Called inside the transaction that publishes the event, before it is saved as published. Whoever publishes the same
     * organizer's events at the same moment waits for the lock on her row, then counts what the first one committed.
     *
     * @param organizerId the organizer of the event, who the limit is for
     * @param community   the community of the event, or null
     * @param hosted      whether it is signed by that community
     * @param actorId     who publishes it: a captain publishing someone else's draft is told it is its organizer's limit
     */
    public void check(Long organizerId, Community community, boolean hosted, Long actorId) {
        if (hosted && community != null && community.getVerifiedAt() != null && community.getDeletedAt() == null
                && community.getMergedIntoId() == null) {
            return;
        }
        if (communityMemberRepository.isCaptainOfVerifiedCommunity(organizerId)) {
            return;
        }
        userAccountRepository.lockToPublishEvents(organizerId);
        Instant now = Instant.now();
        long open = eventRepository.countOpenTowardsLimit(organizerId, now)
                + seriesRepository.countActiveTowardsLimit(organizerId, now.atZone(java.time.ZoneOffset.UTC).toLocalDate());
        if (open >= max) {
            throw new OpenEventsLimitException(max, organizerId.equals(actorId));
        }
    }
}
