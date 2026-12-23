package io.github.yagogefaell.asaltamontes.post.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.auth.service.VerifiedGuard;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.domain.MemberStatus;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityMemberRepository;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;
import io.github.yagogefaell.asaltamontes.media.dto.MediaUrlsDto;
import io.github.yagogefaell.asaltamontes.media.service.MediaCleanupService;
import io.github.yagogefaell.asaltamontes.media.service.MediaReferenceService;
import io.github.yagogefaell.asaltamontes.media.service.MediaUrlSigner;
import io.github.yagogefaell.asaltamontes.media.storage.MediaStorage;
import io.github.yagogefaell.asaltamontes.post.domain.Post;
import io.github.yagogefaell.asaltamontes.post.domain.PostComment;
import io.github.yagogefaell.asaltamontes.post.dto.CommentDto;
import io.github.yagogefaell.asaltamontes.post.dto.CreateCommentDto;
import io.github.yagogefaell.asaltamontes.post.dto.LikeStateDto;
import io.github.yagogefaell.asaltamontes.post.repository.PostCommentRepository;
import io.github.yagogefaell.asaltamontes.post.repository.PostQueryRepository.CommentRow;
import io.github.yagogefaell.asaltamontes.post.domain.PostMedia;
import io.github.yagogefaell.asaltamontes.post.dto.CreatePostDto;
import io.github.yagogefaell.asaltamontes.post.dto.PostDto;
import io.github.yagogefaell.asaltamontes.post.repository.PostMediaRepository;
import io.github.yagogefaell.asaltamontes.post.repository.PostQueryRepository;
import io.github.yagogefaell.asaltamontes.post.repository.PostQueryRepository.MediaRow;
import io.github.yagogefaell.asaltamontes.post.repository.PostQueryRepository.PostRow;
import io.github.yagogefaell.asaltamontes.post.repository.PostQueryRepository.Scope;
import io.github.yagogefaell.asaltamontes.post.repository.PostRepository;
import io.github.yagogefaell.asaltamontes.recommendation.ExploreRecommendationRepository;
import io.github.yagogefaell.asaltamontes.recommendation.ScoreCursor;
import io.github.yagogefaell.asaltamontes.recommendation.ScoreCursorCodec;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.repository.UserBlockRepository;
import lombok.RequiredArgsConstructor;

/**
 * Publications (T22a1): create, read, list and delete. Who sees what is decided by the query
 * ({@link PostQueryRepository}); anything the viewer may not see answers the same 404 as a post that does not exist.
 * In a community only the owner and the moderators post (D-025); anybody posts on her own profile.
 */
@Service
@RequiredArgsConstructor
public class PostService {

    public static final int DEFAULT_PAGE = 20;
    public static final int MAX_PAGE = 50;
    public static final int MAX_MEDIA = 4;
    public static final int MAX_COMMENT = 1000;

    private static final MessageKey POST_NOT_FOUND = MessageKey.of("post.notFound");
    private static final MessageKey COMMUNITY_NOT_FOUND = MessageKey.of("community.notFound");
    private static final MessageKey COMMENT_NOT_FOUND = MessageKey.of("post.comment.notFound");
    private static final MessageKey USER_NOT_FOUND = MessageKey.of("user.notFound");

    private final PostRepository postRepository;
    private final PostMediaRepository postMediaRepository;
    private final PostQueryRepository queries;
    private final CommunityRepository communityRepository;
    private final CommunityMemberRepository memberRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserBlockRepository blockRepository;
    private final MediaReferenceService mediaReferences;
    private final MediaCleanupService mediaCleanup;
    private final MediaStorage storage;
    private final MediaUrlSigner urlSigner;
    private final UserActionLimiter limiter;
    private final VerifiedGuard verifiedGuard;
    private final PostCommentRepository commentRepository;
    private final ApplicationEventPublisher events;
    private final ExploreRecommendationRepository exploreRecommendations;
    private final ScoreCursorCodec scoreCursors;

    @Transactional
    public PostDto create(UserAccount user, CreatePostDto dto) {
        verifiedGuard.require(user);
        // Every attempt counts, also the ones that end in an error
        limiter.postCreate(user.getId());
        String body = dto.body() == null ? "" : dto.body().strip();
        if (body.isEmpty()) {
            throw new BadRequestException(MessageKey.of("post.content.required"));
        }
        if (body.length() > 2000) {
            throw new BadRequestException(MessageKey.of("post.content.size"));
        }
        List<UUID> mediaIds = dto.mediaIds() == null ? List.of() : dto.mediaIds();
        if (mediaIds.size() > MAX_MEDIA || mediaIds.stream().anyMatch(java.util.Objects::isNull)
                || new HashSet<>(mediaIds).size() != mediaIds.size()) {
            throw new BadRequestException(MessageKey.of("post.media.max", String.valueOf(MAX_MEDIA)));
        }

        Long communityId = null;
        if (dto.communitySlug() != null && !dto.communitySlug().isBlank()) {
            // Shared lock (BUG-161): a merge or a delete in progress holds the row; once it commits the community is not found
            communityId = communityRepository.findForShareBySlug(dto.communitySlug())
                    .orElseThrow(() -> new NotFoundException(COMMUNITY_NOT_FOUND)).getId();
            // Only the owner and the moderators publish in a community (D-025)
            if (!memberRepository.isModerator(communityId, user.getId())) {
                // Whoever cannot even see the community gets its 404; the rest, a 403
                requireVisible(communityId, user.getId());
                throw new ForbiddenException(MessageKey.of("post.community.staffOnly"));
            }
        }

        // Links inside this transaction: the media rows stay share-locked until the post is committed
        List<UUID> linked = new ArrayList<>();
        for (UUID mediaId : mediaIds) {
            linked.add(mediaReferences.link(mediaId, null, MediaPurpose.POST_IMAGE, user.getId(), null).mediaId());
        }

        Post post = postRepository.saveAndFlush(new Post(user.getId(), communityId, body));
        for (int i = 0; i < linked.size(); i++) {
            postMediaRepository.save(new PostMedia(post.getId(), i, linked.get(i)));
        }
        postMediaRepository.flush();
        return get(user, post.getPublicId());
    }

    @Transactional(readOnly = true)
    public PostDto get(UserAccount viewer, UUID publicId) {
        PostRow row = queries.one(viewer.getId(), publicId, true).orElseThrow(() -> new NotFoundException(POST_NOT_FOUND));
        return assemble(List.of(row), viewer).get(0);
    }

    @Transactional(readOnly = true)
    public CursorPageDto<PostDto> feed(UserAccount viewer, String before, Integer limit) {
        return page(Scope.FEED, viewer, null, before, limit);
    }

    @Transactional(readOnly = true)
    public CursorPageDto<PostDto> ofCommunity(UserAccount viewer, String slug, String before, Integer limit) {
        Long communityId = communityRepository.findIdBySlug(slug).orElseThrow(() -> new NotFoundException(COMMUNITY_NOT_FOUND));
        // Public: any user with a session; private: members only. Banned users get the 404 of a missing community
        requireVisible(communityId, viewer.getId());
        return page(Scope.COMMUNITY, viewer, communityId, before, limit);
    }

    /** Posts on the profile of {@code username}; who may see them is decided in {@link PostQueryRepository} (D-025). */
    @Transactional(readOnly = true)
    public CursorPageDto<PostDto> ofUser(UserAccount viewer, String username, String before, Integer limit) {
        UserAccount author = userAccountRepository.findVisibleByUsernameIgnoreCase(username)
                .orElseThrow(() -> new NotFoundException(USER_NOT_FOUND));
        if (!author.getId().equals(viewer.getId()) && blockRepository.existsEitherWay(viewer.getId(), author.getId())) {
            throw new NotFoundException(USER_NOT_FOUND);
        }
        return page(Scope.PROFILE, viewer, author.getId(), before, limit);
    }

    /** The author, or the owner or a moderator of the community for a community post. */
    @Transactional
    public void delete(UserAccount user, UUID publicId) {
        PostRow row = queries.one(user.getId(), publicId, true).orElseThrow(() -> new NotFoundException(POST_NOT_FOUND));
        if (!row.canDelete()) {
            throw new ForbiddenException(MessageKey.of("post.delete.forbidden"));
        }
        List<UUID> mediaIds = postRepository.findMediaIds(row.postId());
        if (postRepository.markDeleted(row.postId(), Instant.now()) == 0) {
            throw new NotFoundException(POST_NOT_FOUND);
        }
        // The photos are released; whatever nothing else references is deleted (files after the commit)
        postRepository.deleteMedia(row.postId());
        mediaIds.forEach(id -> mediaCleanup.deleteIfUnreferenced(id, null));
    }

    /**
     * Removal by the moderation panel (T23c), after the permission check of the panel. Same effect as the author deleting
     * it. Returns false if it was already gone.
     */
    @Transactional
    public boolean removeForModeration(Long postId) {
        List<UUID> mediaIds = postRepository.findMediaIds(postId);
        if (postRepository.markDeleted(postId, Instant.now()) == 0) {
            return false;
        }
        postRepository.deleteMedia(postId);
        mediaIds.forEach(id -> mediaCleanup.deleteIfUnreferenced(id, null));
        return true;
    }

    /** Removal of a comment by the moderation panel (T23c). Returns false if it was already gone. */
    @Transactional
    public boolean removeCommentForModeration(Long commentId) {
        PostComment comment = commentRepository.findById(commentId).orElse(null);
        if (comment == null || comment.getDeletedAt() != null) {
            return false;
        }
        Long postId = comment.getPostId();
        if (commentRepository.markDeleted(commentId, Instant.now()) == 0) {
            return false;
        }
        postRepository.addToCommentCount(postId, -1);
        return true;
    }

    /**
     * Posts with a photo from public communities and profiles that are not already in her home feed (T22a2), best first
     * for her (T32d): the score orders them and the usual query loads them, so visibility stays decided in one place.
     * The cursor carries the score (it moves with time, so a post may repeat or be missed between pages).
     */
    @Transactional(readOnly = true)
    public CursorPageDto<PostDto> explore(UserAccount viewer, String before, Integer limit) {
        int size = limit == null ? DEFAULT_PAGE : Math.clamp(limit, 1, MAX_PAGE);
        ScoreCursor cursor = scoreCursors.decode(before, ScoreCursor.EXPLORE);
        List<ExploreRecommendationRepository.Scored> ranked = exploreRecommendations.recommend(viewer.getId(), cursor, size + 1);
        boolean hasMore = ranked.size() > size;
        List<ExploreRecommendationRepository.Scored> page = ranked.subList(0, Math.min(size, ranked.size()));
        Map<Long, PostRow> rows = new LinkedHashMap<>();
        queries.exploreRows(viewer.getId(), page.stream().map(ExploreRecommendationRepository.Scored::postId).toList())
                .forEach(row -> rows.put(row.postId(), row));
        List<PostRow> ordered = page.stream().map(s -> rows.get(s.postId())).filter(java.util.Objects::nonNull).toList();
        String next = null;
        if (hasMore) {
            ExploreRecommendationRepository.Scored last = page.get(page.size() - 1);
            next = scoreCursors.encode(ScoreCursor.EXPLORE, last.score(), last.publicId());
        }
        return new CursorPageDto<>(assemble(ordered, viewer), next);
    }

    // ---------------------------------------------------------------- likes (T22a2)

    private static final int LIKE_RETRIES = 3;

    /**
     * Idempotent. Members of the community (muted ones too) like; non-members only look (403). On a profile post,
     * whoever can see it. The counter moves only when the like row was really inserted, in the same transaction.
     */
    @Transactional
    public LikeStateDto like(UserAccount user, UUID publicId) {
        limiter.postLike(user.getId());
        PostRow row = interactable(user, publicId);
        requireMember(row, user, false);
        // ON CONFLICT DO NOTHING answers 0 both for "already liked" and for "refused". Under READ COMMITTED a racing
        // unlike can commit between the insert and the check, so "not liked now" does not mean "refused": insert again
        // (the statement itself re-checks that the post is alive and she is not banned) before answering 404.
        for (int attempt = 0; ; attempt++) {
            if (postRepository.insertLike(row.postId(), user.getId()) == 1) {
                postRepository.addToLikeCount(row.postId(), 1);
                // T55e: only a like really added notifies (a repeated one is idempotent and silent)
                events.publishEvent(new PostLiked(row.publicId(), row.authorId(), user.getId()));
                break;
            }
            if (postRepository.isLikedBy(row.postId(), user.getId())) {
                break;
            }
            if (attempt >= LIKE_RETRIES) {
                // Not a duplicate: the statement refused it (she was banned a moment ago, or the post was just deleted)
                throw new NotFoundException(POST_NOT_FOUND);
            }
        }
        return new LikeStateDto(true, postRepository.likeCountOf(row.postId()));
    }

    /** Idempotent; whoever can still see the post may withdraw her like. */
    @Transactional
    public LikeStateDto unlike(UserAccount user, UUID publicId) {
        limiter.postLike(user.getId());
        PostRow row = interactable(user, publicId);
        if (postRepository.deleteLike(row.postId(), user.getId()) == 1) {
            postRepository.addToLikeCount(row.postId(), -1);
        }
        return new LikeStateDto(false, postRepository.likeCountOf(row.postId()));
    }

    // ---------------------------------------------------------------- comment likes (T50a)

    /**
     * Likes a comment of a post she can interact with (same rules as liking the post: visible, member of its community
     * if it has one). Never across a block with the author of the comment (D-022). Idempotent; only a like really added
     * notifies the author of the comment (T55e, D-050).
     */
    @Transactional
    public LikeStateDto likeComment(UserAccount user, UUID postPublicId, UUID commentPublicId) {
        limiter.postLike(user.getId());
        PostRow row = interactable(user, postPublicId);
        requireMember(row, user, false);
        PostComment comment = likableComment(user, row, commentPublicId);
        if (commentRepository.insertLike(comment.getId(), user.getId()) == 1) {
            events.publishEvent(new CommentLiked(comment.getPublicId(), row.publicId(), comment.getAuthorId(), user.getId(),
                    excerpt(comment.getBody())));
        } else if (!commentRepository.isLikedBy(comment.getId(), user.getId())) {
            // Not a duplicate: the comment or the post was deleted a moment ago
            throw new NotFoundException(COMMENT_NOT_FOUND);
        }
        return new LikeStateDto(true, commentRepository.likeCountOf(comment.getId()));
    }

    /** Idempotent; whoever can still see the post may withdraw her like. */
    @Transactional
    public LikeStateDto unlikeComment(UserAccount user, UUID postPublicId, UUID commentPublicId) {
        limiter.postLike(user.getId());
        PostRow row = interactable(user, postPublicId);
        PostComment comment = commentRepository.findLive(commentPublicId, row.postId())
                .orElseThrow(() -> new NotFoundException(COMMENT_NOT_FOUND));
        commentRepository.deleteLike(comment.getId(), user.getId());
        return new LikeStateDto(false, commentRepository.likeCountOf(comment.getId()));
    }

    /** The first 80 characters of a comment, for its notifications. */
    private static String excerpt(String text) {
        return text.length() > 80 ? text.substring(0, 80) + "…" : text;
    }

    /** The comment must be of this post and alive, and not across a block with its author. */
    private PostComment likableComment(UserAccount user, PostRow row, UUID commentPublicId) {
        PostComment comment = commentRepository.findLive(commentPublicId, row.postId())
                .orElseThrow(() -> new NotFoundException(COMMENT_NOT_FOUND));
        if (!comment.getAuthorId().equals(user.getId()) && blockRepository.existsEitherWay(user.getId(), comment.getAuthorId())) {
            throw new NotFoundException(COMMENT_NOT_FOUND);
        }
        return comment;
    }

    // ---------------------------------------------------------------- comments (T22a2)

    /** Oldest first. The owner and the moderators of the community also see the comments a block would hide (D-026). */
    @Transactional(readOnly = true)
    public CursorPageDto<CommentDto> comments(UserAccount viewer, UUID publicId, String after, Integer limit) {
        PostRow row = queries.one(viewer.getId(), publicId, true).orElseThrow(() -> new NotFoundException(POST_NOT_FOUND));
        int size = limit == null ? DEFAULT_PAGE : Math.clamp(limit, 1, MAX_PAGE);
        OpaqueCursor cursor = OpaqueCursor.decode(after, OpaqueCursor.COMMENT);
        if (cursor != null && cursor.order() == null) {
            throw new BadRequestException(MessageKey.of("error.cursor.invalid"));
        }
        List<CommentRow> rows = queries.comments(row.postId(), viewer.getId(), row.staff(), isProfileOwner(row, viewer), cursor, size + 1);
        boolean hasMore = rows.size() > size;
        List<CommentRow> items = rows.subList(0, Math.min(size, rows.size()));
        String next = null;
        if (hasMore) {
            CommentRow last = items.get(items.size() - 1);
            next = OpaqueCursor.encode(OpaqueCursor.COMMENT, LocalDateTime.ofInstant(last.createdAt(), ZoneOffset.UTC), last.publicId());
        }
        return new CursorPageDto<>(items.stream().map(PostService::toDto).toList(), next);
    }

    /**
     * Members of the community comment (the owner and moderators included); a muted member and a non-member get 403.
     * On a profile post, whoever can see it. Notifies the author of the post after the commit (POST_COMMENT).
     */
    @Transactional
    public CommentDto comment(UserAccount user, UUID publicId, CreateCommentDto dto) {
        limiter.postComment(user.getId());
        String text = dto == null || dto.body() == null ? "" : dto.body().strip();
        if (text.isEmpty()) {
            throw new BadRequestException(MessageKey.of("post.comment.required"));
        }
        if (text.length() > MAX_COMMENT) {
            throw new BadRequestException(MessageKey.of("post.comment.tooLong", String.valueOf(MAX_COMMENT)));
        }
        PostRow row = interactable(user, publicId);
        requireMember(row, user, true);
        PostComment saved = commentRepository.saveAndFlush(new PostComment(row.postId(), user.getId(), text));
        postRepository.addToCommentCount(row.postId(), 1);
        events.publishEvent(new PostCommented(row.publicId(), row.authorId(), user.getId(), excerpt(text)));
        return toDto(queries.comment(saved.getPublicId(), user.getId(), false, isProfileOwner(row, user)));
    }

    /** She wrote a post on her own profile (no community): she may delete any comment on it (D-027, blocks still hide). */
    private static boolean isProfileOwner(PostRow row, UserAccount user) {
        return row.communityId() == null && row.authorId().equals(user.getId());
    }

    /**
     * The author of the comment, or the owner or a moderator of the community of the post (D-026: also through
     * blocks), or the author of a profile post (D-027: not through blocks).
     */
    @Transactional
    public void deleteComment(UserAccount user, UUID publicId, UUID commentId) {
        PostRow row = queries.one(user.getId(), publicId, true).orElseThrow(() -> new NotFoundException(POST_NOT_FOUND));
        PostComment comment = commentRepository.findLive(commentId, row.postId())
                .orElseThrow(() -> new NotFoundException(COMMENT_NOT_FOUND));
        if (!comment.getAuthorId().equals(user.getId()) && !row.staff()) {
            // A comment hidden from her by a block answers like one that does not exist
            if (blockRepository.existsEitherWay(user.getId(), comment.getAuthorId())) {
                throw new NotFoundException(COMMENT_NOT_FOUND);
            }
            if (isProfileOwner(row, user)) {
                // D-027: the author of the profile post removes any visible comment on it
                markCommentDeleted(row, comment);
                return;
            }
            throw new ForbiddenException(MessageKey.of("post.comment.delete.forbidden"));
        }
        markCommentDeleted(row, comment);
    }

    private void markCommentDeleted(PostRow row, PostComment comment) {
        // Only the request that flips the row moves the counter
        if (commentRepository.markDeleted(comment.getId(), Instant.now()) == 0) {
            throw new NotFoundException(COMMENT_NOT_FOUND);
        }
        postRepository.addToCommentCount(row.postId(), -1);
    }

    /** The post as seen when interacting: a block in either direction hides it, also from the moderators (D-026 is for moderating). */
    private PostRow interactable(UserAccount user, UUID publicId) {
        return queries.one(user.getId(), publicId, false).orElseThrow(() -> new NotFoundException(POST_NOT_FOUND));
    }

    /** Community posts: only members interact; {@code writing} also rules out the muted. Profile posts: nothing more to check. */
    private void requireMember(PostRow row, UserAccount user, boolean writing) {
        if (row.communityId() == null) {
            return;
        }
        MemberStatus status = memberRepository.findStatus(row.communityId(), user.getId())
                .orElseThrow(() -> new ForbiddenException(MessageKey.of("post.community.membersOnly")));
        if (status == MemberStatus.BANNED) {
            throw new NotFoundException(POST_NOT_FOUND);
        }
        if (writing && status == MemberStatus.MUTED) {
            throw new ForbiddenException(MessageKey.of("post.community.muted"));
        }
    }

    private static CommentDto toDto(CommentRow r) {
        return new CommentDto(r.publicId(), r.body(), r.createdAt(),
                new PostDto.Author(r.authorUsername(), r.authorFullName(), r.authorPicture(), r.authorVerified()), r.canDelete(),
                r.likeCount(), r.likedByMe());
    }

    /** Public community: any user who is not banned; private: its members who are not banned. Else the 404 of a missing one. */
    private void requireVisible(Long communityId, Long userId) {
        Optional<MemberStatus> status = memberRepository.findStatus(communityId, userId);
        if (status.filter(s -> s == MemberStatus.BANNED).isPresent()
                || status.isEmpty() && !communityRepository.isPublic(communityId)) {
            throw new NotFoundException(COMMUNITY_NOT_FOUND);
        }
    }

    private CursorPageDto<PostDto> page(Scope scope, UserAccount viewer, Long scopeId, String before, Integer limit) {
        int size = limit == null ? DEFAULT_PAGE : Math.clamp(limit, 1, MAX_PAGE);
        OpaqueCursor cursor = OpaqueCursor.decode(before, OpaqueCursor.POST);
        if (cursor != null && cursor.order() == null) {
            throw new BadRequestException(MessageKey.of("error.cursor.invalid"));
        }
        List<PostRow> rows = queries.page(scope, viewer.getId(), scopeId, cursor, size + 1);
        boolean hasMore = rows.size() > size;
        List<PostRow> items = rows.subList(0, Math.min(size, rows.size()));
        String next = null;
        if (hasMore) {
            PostRow last = items.get(items.size() - 1);
            next = OpaqueCursor.encode(OpaqueCursor.POST, LocalDateTime.ofInstant(last.createdAt(), ZoneOffset.UTC), last.publicId());
        }
        return new CursorPageDto<>(assemble(items, viewer), next);
    }

    /** A size of 0 is a photo stored before its dimensions were known: better none than a wrong shape. */
    private static Integer positive(Integer value) {
        return value != null && value > 0 ? value : null;
    }

    /**
     * Adds the photos (one query for the whole page) and turns the rows into DTOs. The V-6 mark (T69c) only reaches an
     * ADMIN: for anyone else it is null.
     */
    private List<PostDto> assemble(List<PostRow> rows, UserAccount viewer) {
        Long viewerId = viewer.getId();
        boolean admin = viewer.getRole() == UserAccountRole.ADMIN;
        Map<Long, List<MediaUrlsDto>> mediaByPost = new LinkedHashMap<>();
        for (MediaRow m : queries.media(rows.stream().map(PostRow::postId).toList())) {
            String prefix = MediaPurpose.POST_IMAGE.pathSegment() + "/" + m.mediaId() + "/";
            mediaByPost.computeIfAbsent(m.postId(), k -> new ArrayList<>()).add(new MediaUrlsDto(
                    urlSigner.sign(storage.publicUrl(prefix + "thumb.jpg"), prefix + "thumb.jpg"),
                    urlSigner.sign(storage.publicUrl(prefix + "medium.jpg"), prefix + "medium.jpg"),
                    urlSigner.sign(storage.publicUrl(prefix + "large.jpg"), prefix + "large.jpg"),
                    positive(m.width()), positive(m.height())));
        }
        return rows.stream().map(r -> new PostDto(
                r.publicId(), r.body(), r.createdAt(),
                showsAuthor(r, viewerId) ? new PostDto.Author(r.authorUsername(), r.authorFullName(), r.authorPicture(), r.authorVerified()) : null,
                r.communitySlug() == null ? null
                        : new PostDto.Community(r.communitySlug(), r.communityName(), r.communityImageUrl(), r.communityVerified()),
                mediaByPost.getOrDefault(r.postId(), List.of()),
                r.likeCount(), r.commentCount(), r.likedByMe(), r.canDelete(),
                admin ? r.duplicatesEvent() : null)).toList();
    }

    /**
     * D-032: a community post is signed by the community. Who wrote it reaches only the owner and the moderators of
     * that community (and herself); profile posts always carry their author.
     */
    private static boolean showsAuthor(PostRow row, Long viewerId) {
        return row.communityId() == null || row.staff() || row.authorId().equals(viewerId);
    }
}
