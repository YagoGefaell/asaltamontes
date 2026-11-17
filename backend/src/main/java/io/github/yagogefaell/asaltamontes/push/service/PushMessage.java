package io.github.yagogefaell.asaltamontes.push.service;

import java.time.Duration;

/**
 * What the user sees and where it leads. {@code url} is an in-app route made of public ids, slugs and usernames
 * (D-021); {@code tag} groups the notifications of one conversation or target so the system replaces the previous one
 * instead of stacking them; {@code kind} is {@code message} or {@code notification}, {@code type} the notification type.
 */
public record PushMessage(String title, String body, String url, String tag, String kind, String type,
                          Urgency urgency, Duration ttl) {

    public enum Urgency {
        HIGH, NORMAL;

        public String headerValue() {
            return this == HIGH ? "high" : "normal";
        }
    }
}
