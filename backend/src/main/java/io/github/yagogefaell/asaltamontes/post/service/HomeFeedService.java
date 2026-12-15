package io.github.yagogefaell.asaltamontes.post.service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.event.dto.FeedEventDto;
import io.github.yagogefaell.asaltamontes.event.service.FeedEventsService;
import io.github.yagogefaell.asaltamontes.post.dto.FeedPageDto;
import io.github.yagogefaell.asaltamontes.post.dto.PostDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/**
 * Home (T22c, T59c): a page of posts and the event cards of the span of time it covers. Page n covers from its last post
 * (inclusive) to the cursor it was asked with (exclusive); the first page has no upper bound and the last one no lower
 * bound, so every card falls in exactly one page and the cursor stays the one of the posts.
 */
@Service
@RequiredArgsConstructor
public class HomeFeedService {

    private final PostService postService;
    private final FeedEventsService feedEvents;

    @Transactional(readOnly = true)
    public FeedPageDto feed(UserAccount viewer, String before, Integer limit) {
        CursorPageDto<PostDto> posts = postService.feed(viewer, before, limit);
        OpaqueCursor cursor = OpaqueCursor.decode(before, OpaqueCursor.POST);
        Instant upper = cursor == null ? null : cursor.order().toInstant(ZoneOffset.UTC);
        Instant lower = posts.nextBefore() == null || posts.items().isEmpty()
                ? null
                : posts.items().get(posts.items().size() - 1).createdAt();
        List<FeedEventDto> events = feedEvents.between(viewer, lower, upper);
        return new FeedPageDto(posts.items(), events, posts.nextBefore());
    }
}
