package io.github.yagogefaell.asaltamontes.post.domain;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** {@code userId} likes the comment (T50a). Written by native statements; read through queries (count and «mine»). */
@Entity
@Getter
@NoArgsConstructor
@Table(name = "post_comment_likes")
@IdClass(PostCommentLike.Key.class)
public class PostCommentLike {

    @EqualsAndHashCode
    @NoArgsConstructor
    public static class Key implements Serializable {
        private Long commentId;
        private Long userId;
    }

    @Id
    @Column(name = "comment_id")
    private Long commentId;

    @Id
    @Column(name = "user_id")
    private Long userId;
}
