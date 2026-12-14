package io.github.yagogefaell.asaltamontes.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import io.github.yagogefaell.asaltamontes.event.service.EventAttendeeJoined;
import io.github.yagogefaell.asaltamontes.event.service.EventNotificationSource;
import io.github.yagogefaell.asaltamontes.event.service.EventNotificationSource.EventInfo;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationListener;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService;
import io.github.yagogefaell.asaltamontes.notification.service.NotificationService.NewNotification;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.service.UserFollowed;

class NotificationListenerTest {

    private final NotificationService service = mock(NotificationService.class);
    private final EventNotificationSource source = mock(EventNotificationSource.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final SimpMessagingTemplate messaging = mock(SimpMessagingTemplate.class);
    private final NotificationListener listener = new NotificationListener(service, source, users, messaging, mock(ApplicationEventPublisher.class));

    @Test
    void aFailureWhileCreatingIsSwallowed_neverPropagatedToTheAction() {
        when(users.findById(1L)).thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> listener.onUserFollowed(new UserFollowed(1L, 2L))).doesNotThrowAnyException();
        verify(messaging, never()).convertAndSendToUser(any(), any(), any(Object.class));
    }

    @Test
    void aFailureWhileSending_isSwallowedToo() {
        when(source.find(5L)).thenReturn(Optional.of(new EventInfo(UUID.randomUUID(), "Trail", Instant.now(), "Asia/Tokyo", 9L)));
        when(service.create(any(), any())).thenThrow(new IllegalStateException("boom"));

        assertThatCode(() -> listener.onEventAttendeeJoined(new EventAttendeeJoined(5L, 3L, false))).doesNotThrowAnyException();
    }

    @Test
    void eventCancelled_byADeactivatedAccount_isStillSent_butWithoutPointingAtHer() {
        UUID id = UUID.randomUUID();
        when(source.find(5L)).thenReturn(Optional.of(new EventInfo(id, "Trail", Instant.now(), "Europe/Madrid", 9L)));
        when(source.attendeeUserIds(any(), any())).thenReturn(List.of(3L, 7L)); // the organizer is an attendee of her own event
        var gone = mock(io.github.yagogefaell.asaltamontes.user.domain.UserAccount.class);
        when(gone.isDeactivated()).thenReturn(true);
        when(users.findById(3L)).thenReturn(Optional.of(gone));
        when(service.create(any(), any())).thenReturn(List.of());

        listener.onEventCancelled(new io.github.yagogefaell.asaltamontes.event.service.EventCancelled(5L, "x", 3L));

        var captor = org.mockito.ArgumentCaptor.forClass(NewNotification.class);
        verify(service).create(captor.capture(), org.mockito.ArgumentMatchers.eq(List.of(7L)));
        assertThat(captor.getValue().actorId()).isNull();
    }

    @Test
    void eventPayload_carriesTitle_utcInstant_andTheEventsIanaZone() {
        Instant start = Instant.parse("2026-11-01T22:30:00Z");
        UUID id = UUID.randomUUID();
        when(source.find(5L)).thenReturn(Optional.of(new EventInfo(id, "Trail nocturno", start, "Pacific/Auckland", 9L)));
        when(service.create(any(), any())).thenReturn(List.of());

        listener.onEventAttendeeJoined(new EventAttendeeJoined(5L, 3L, true));

        var captor = org.mockito.ArgumentCaptor.forClass(NewNotification.class);
        verify(service).create(captor.capture(), org.mockito.ArgumentMatchers.eq(List.of(9L)));
        assertThat(captor.getValue().payload())
                .containsEntry("title", "Trail nocturno")
                .containsEntry("startsAt", "2026-11-01T22:30:00Z")
                .containsEntry("timeZone", "Pacific/Auckland")
                .containsEntry("waitlisted", true);
        assertThat(captor.getValue().targetRef()).isEqualTo(id.toString());
        assertThat(captor.getValue().actorId()).isEqualTo(3L);
    }

    @Test
    void theDayBeforeReminderOfAnOccurrence_offersThisWeekNot_toAllButItsOrganizer() {
        UUID id = UUID.randomUUID();
        when(source.find(5L)).thenReturn(Optional.of(new EventInfo(id, "Martes", Instant.now(), "Europe/Madrid", 9L, true)));
        when(source.attendeeUserIds(any(), any())).thenReturn(List.of(9L, 3L, 7L));
        when(service.create(any(), any())).thenReturn(List.of());

        listener.onEventReminder(new io.github.yagogefaell.asaltamontes.event.service.EventReminder(5L, 24));

        var captor = org.mockito.ArgumentCaptor.forClass(NewNotification.class);
        verify(service).create(captor.capture(), org.mockito.ArgumentMatchers.eq(List.of(3L, 7L)));
        assertThat(captor.getValue().payload()).containsEntry("skipWeek", true);
        verify(service).create(captor.capture(), org.mockito.ArgumentMatchers.eq(List.of(9L)));
        assertThat(captor.getValue().payload()).doesNotContainKey("skipWeek");

        // Two hours before, or a single event: one plain reminder for all
        org.mockito.Mockito.clearInvocations(service);
        listener.onEventReminder(new io.github.yagogefaell.asaltamontes.event.service.EventReminder(5L, 2));
        verify(service).create(captor.capture(), org.mockito.ArgumentMatchers.eq(List.of(9L, 3L, 7L)));
        assertThat(captor.getValue().payload()).doesNotContainKey("skipWeek");
    }
}
