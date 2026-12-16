package io.github.yagogefaell.asaltamontes.media.domain;

/** What an uploaded image is for. {@link #pathSegment()} is the folder it is stored under and appears in public URLs. */
public enum MediaPurpose {
    AVATAR("avatar"),
    COMMUNITY_COVER("community-cover"),
    GROUP_IMAGE("group-image"),
    EVENT_IMAGE("event-image"),
    POST_IMAGE("post-image"),
    // T89a: photos of an event, seen only by those who went: served signed, like post photos
    EVENT_PHOTO("event-photo");

    private final String pathSegment;

    MediaPurpose(String pathSegment) {
        this.pathSegment = pathSegment;
    }

    public String pathSegment() {
        return pathSegment;
    }
}
