package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;

/**
 * What the user sees and where it leads. {@code url} is an in-app route made of public ids, slugs and usernames
 * (D-021); {@code tag} groups the notifications of one conversation or target so the system replaces the previous one
 * instead of stacking them; {@code badge} is her total of pending items (T49b); {@code kind} is {@code message} or {@code notification}, {@code type} the notification type.
 * {@code action} (T80c): a button of the notification, or null; where the system has no buttons (Safari on iPhone) only
 * {@code url} is used.
 */
public record PushMessage(String title, String body, String url, String tag, String kind, String type,
                          Urgency urgency, Duration ttl, Integer badge, Action action) {

    public PushMessage(String title, String body, String url, String tag, String kind, String type,
                       Urgency urgency, Duration ttl) {
        this(title, body, url, tag, kind, type, urgency, ttl, null, null);
    }

    public PushMessage(String title, String body, String url, String tag, String kind, String type,
                       Urgency urgency, Duration ttl, Integer badge) {
        this(title, body, url, tag, kind, type, urgency, ttl, badge, null);
    }

    /** Same push with the recipient's total of pending items (T49b); null leaves the badge of the icon alone. */
    public PushMessage withBadge(Integer pending) {
        return new PushMessage(title, body, url, tag, kind, type, urgency, ttl, pending, action);
    }

    /** Same push with a button. */
    public PushMessage withAction(Action button) {
        return new PushMessage(title, body, url, tag, kind, type, urgency, ttl, badge, button);
    }

    /** A button: {@code id} names what it does (the service worker knows it), {@code url} is the in-app route it opens. */
    public record Action(String id, String title, String url) {}

    public enum Urgency {
        HIGH, NORMAL;

        public String headerValue() {
            return this == HIGH ? "high" : "normal";
        }
    }
}
