package io.github.yagogefaell.asaltamontes.event.service;

import io.github.yagogefaell.asaltamontes.event.domain.EventNoticeTemplate;

/** T88: the organizer sent a quick notice; the people going get it as a notification and a push, even with the chat muted. */
public record EventNoticeSent(Long eventId, Long actorId, EventNoticeTemplate template, String note) {}
