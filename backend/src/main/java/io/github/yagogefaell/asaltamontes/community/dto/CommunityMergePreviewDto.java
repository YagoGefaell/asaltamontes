package io.github.yagogefaell.asaltamontes.community.dto;

/**
 * T66: what a merge would move, in numbers, for the admin to confirm. Members are counted without the expelled ones:
 * {@code membersJoining} come in, {@code membersInBoth} were already in, {@code membersExcluded} stay out because the
 * kept community expelled them. {@code memberCountAfter} is the kept community's count once merged.
 */
public record CommunityMergePreviewDto(
        Side keep,
        Side from,
        long membersJoining,
        long membersInBoth,
        long membersExcluded,
        long events,
        long upcomingEvents,
        long posts,
        long joinRequests,
        long memberCountAfter) {

    public record Side(String slug, String name, long memberCount, boolean verified) {}
}
