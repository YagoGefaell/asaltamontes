package io.github.yagogefaell.asaltamontes.post.dto;

import java.util.List;

import io.github.yagogefaell.asaltamontes.event.dto.FeedEventDto;

/**
 * A page of the home feed: its posts, newest first, and (T59c) the event cards placed in the span of time those posts
 * cover ({@code events[].at}), for the app to interleave. {@code nextBefore} is the opaque cursor of the posts, the same as
 * before T59c: the next page brings the cards of the next span.
 */
public record FeedPageDto(List<PostDto> items, List<FeedEventDto> events, String nextBefore) {
}
