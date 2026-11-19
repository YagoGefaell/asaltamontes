package io.github.yagogefaell.asaltamontes.post.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import io.github.yagogefaell.asaltamontes.post.domain.PostComment;

public interface PostCommentRepository extends JpaRepository<PostComment, Long> {

    /** A live comment of that post. */
    @Query("SELECT c FROM PostComment c WHERE c.publicId = :publicId AND c.postId = :postId AND c.deletedAt IS NULL")
    Optional<PostComment> findLive(@Param("publicId") UUID publicId, @Param("postId") Long postId);

    /** A live comment by its public id (reports, T23b). */
    @Query("SELECT c FROM PostComment c WHERE c.publicId = :publicId AND c.deletedAt IS NULL")
    Optional<PostComment> findLiveByPublicId(@Param("publicId") UUID publicId);

    /** Only the request that flips the row gets 1, so the counter goes down once however many requests race. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE PostComment c SET c.deletedAt = :now WHERE c.id = :id AND c.deletedAt IS NULL")
    int markDeleted(@Param("id") Long id, @Param("now") Instant now);

    /**
     * T50a: likes a comment that is alive, on a post that is alive. Returns 1 only when the like is new (idempotent:
     * a repeated like changes nothing). Access to the post and blocks are checked before, by the service.
     */
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
        INSERT INTO post_comment_likes (comment_id, user_id, created_at)
        SELECT c.id, :userId, now() FROM post_comments c JOIN posts p ON p.id = c.post_id
        WHERE c.id = :commentId AND c.deleted_at IS NULL AND p.deleted_at IS NULL
        ON CONFLICT (comment_id, user_id) DO NOTHING
        """, nativeQuery = true)
    int insertLike(@Param("commentId") Long commentId, @Param("userId") Long userId);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "DELETE FROM post_comment_likes WHERE comment_id = :commentId AND user_id = :userId", nativeQuery = true)
    int deleteLike(@Param("commentId") Long commentId, @Param("userId") Long userId);

    /** Likes that count: not from accounts that asked to be deleted (like everything else they did, T24c). */
    @Query("""
        SELECT COUNT(l) FROM PostCommentLike l JOIN UserAccount u ON u.id = l.userId
        WHERE l.commentId = :commentId AND u.deletionRequestedAt IS NULL
        """)
    long likeCountOf(@Param("commentId") Long commentId);

    @Query("SELECT COUNT(l) > 0 FROM PostCommentLike l WHERE l.commentId = :commentId AND l.userId = :userId")
    boolean isLikedBy(@Param("commentId") Long commentId, @Param("userId") Long userId);
}
