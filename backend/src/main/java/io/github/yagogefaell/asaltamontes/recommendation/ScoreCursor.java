package io.github.yagogefaell.asaltamontes.recommendation;

/**
 * Position in a ranked list: "lower score, or the same score and a lower key", where key is the public id
 * (communities, posts) or the username (users). The score depends on who asks and moves over time, so between pages
 * a row can repeat or be missed and clients deduplicate. The token that travels to the client is built by
 * {@link ScoreCursorCodec} (encrypted, BUG-104).
 */
public record ScoreCursor(int score, String key) {

    public static final String COMMUNITY = "rc";
    public static final String USER = "ru";
    /** Explorar (T32d): key is the public id of the post. */
    public static final String EXPLORE = "re";
}
