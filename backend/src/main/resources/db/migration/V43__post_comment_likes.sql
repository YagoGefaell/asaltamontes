-- T50a: «me gusta» on the comments of posts. New table only; nothing existing is touched.
-- The primary key (comment_id first) serves the count per comment; the user index serves her own likes and the purge.
CREATE TABLE post_comment_likes (
    comment_id bigint       NOT NULL,
    user_id    bigint       NOT NULL,
    created_at timestamp(6) NOT NULL DEFAULT now(),
    CONSTRAINT pk_post_comment_likes PRIMARY KEY (comment_id, user_id),
    CONSTRAINT fk_post_comment_likes_comment FOREIGN KEY (comment_id) REFERENCES post_comments (id) ON DELETE CASCADE,
    CONSTRAINT fk_post_comment_likes_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_post_comment_likes_user ON post_comment_likes (user_id);
