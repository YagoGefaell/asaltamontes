package io.github.yagogefaell.asaltamontes.event.service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.CommunityVisibility;
import io.github.yagogefaell.asaltamontes.event.domain.Event;
import io.github.yagogefaell.asaltamontes.event.domain.EventPhoto;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.EventMemoryDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventPhotoDto;
import io.github.yagogefaell.asaltamontes.event.repository.EventAttendeeRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventPhotoRepository;
import io.github.yagogefaell.asaltamontes.event.repository.EventPhotoRepository.PhotoRow;
import io.github.yagogefaell.asaltamontes.event.repository.EventRepository;
import io.github.yagogefaell.asaltamontes.media.domain.Media;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;
import io.github.yagogefaell.asaltamontes.media.dto.MediaUrlsDto;
import io.github.yagogefaell.asaltamontes.media.repository.MediaRepository;
import io.github.yagogefaell.asaltamontes.media.service.MediaCleanupService;
import io.github.yagogefaell.asaltamontes.media.service.MediaReferenceService;
import io.github.yagogefaell.asaltamontes.media.service.MediaUrlSigner;
import io.github.yagogefaell.asaltamontes.media.storage.MediaStorage;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/**
 * T89a (P5, brief D-2): the photos of an event and the data of its «Recuerdo» card. Only who confirmed she went (her own
 * «Sí», or the mark of the organizer: {@code attended = true}) uploads, sees the gallery and gets the card. A photo is
 * removed by whoever uploaded it, or by who manages the attendance of the event (the organizer, or the captains on one
 * signed by the community), as moderation.
 */
@Service
@RequiredArgsConstructor
public class EventPhotoService {

    /** Photos per person and event: a memory, not an album. */
    static final int MAX_PHOTOS_PER_PERSON = 10;

    private static final MessageKey NOT_FOUND = MessageKey.of("event.photo.notFound");

    private final EventService eventService;
    private final EventRepository eventRepository;
    private final EventAttendeeRepository attendeeRepository;
    private final EventPhotoRepository photoRepository;
    private final MediaReferenceService mediaReferences;
    private final MediaCleanupService mediaCleanup;
    private final MediaRepository mediaRepository;
    private final MediaUrlSigner urlSigner;
    private final MediaStorage storage;

    @Transactional
    public EventPhotoDto add(UUID eventPublicId, UUID mediaId, UserAccount user) {
        Event event = findAttended(eventPublicId, user);
        // One after the other per event, so the limit cannot be passed by uploading several at once
        eventRepository.lockById(event.getId());
        if (photoRepository.countByEventIdAndUploaderId(event.getId(), user.getId()) >= MAX_PHOTOS_PER_PERSON) {
            throw new ConflictException(MessageKey.of("event.photo.maxPerPerson", String.valueOf(MAX_PHOTOS_PER_PERSON)));
        }
        // Hers, uploaded for this (404 / 400 otherwise); share-locked until the commit, so the cleanup cannot remove it
        UUID linked = mediaReferences.link(mediaId, null, MediaPurpose.EVENT_PHOTO, user.getId(), null).mediaId();
        if (photoRepository.findByMediaId(linked).isPresent()) {
            throw new ConflictException(MessageKey.of("event.photo.alreadyUsed"));
        }
        Media media = mediaRepository.findById(linked).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        EventPhoto photo = photoRepository.save(new EventPhoto(event.getId(), linked, user.getId()));
        return toDto(new PhotoRow(linked, media.getWidth(), media.getHeight(), true, photo.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public Page<EventPhotoDto> list(UUID eventPublicId, UserAccount user, Pageable pageable) {
        Event event = findAttended(eventPublicId, user);
        return photoRepository.findGallery(event.getId(), user.getId(), pageable).map(this::toDto);
    }

    /** Hers, or as who manages the attendance of the event. Anything else is the 404 of a missing photo. */
    @Transactional
    public void delete(UUID eventPublicId, UUID photoId, UserAccount user) {
        Event event = eventService.findVisible(eventPublicId, user);
        EventPhoto photo = photoRepository.findByEventIdAndMediaId(event.getId(), photoId)
                .orElseThrow(() -> new NotFoundException(NOT_FOUND));
        if (!photo.getUploaderId().equals(user.getId()) && !eventService.canManageAttendance(event, user)) {
            throw new NotFoundException(NOT_FOUND);
        }
        photoRepository.delete(photo);
        photoRepository.flush();
        // Nothing else references it: the image and its files go (the files after the commit)
        mediaCleanup.deleteIfUnreferenced(photo.getMediaId(), null);
    }

    /**
     * What the card shows. No title (free text that may name someone), no people. The place is the meeting point only
     * if the event is public (D-056.3); «Próxima» is the next event of the series, or of the community, whose public
     * link works.
     */
    @Transactional(readOnly = true)
    public EventMemoryDto memory(UUID eventPublicId, UserAccount user) {
        Event event = findAttended(eventPublicId, user);
        boolean isPublic = event.getVisibility() == EventVisibility.PUBLIC;
        String place = isPublic && event.getMeetingPointName() != null && !event.getMeetingPointName().isBlank()
                ? event.getMeetingPointName() : event.getCity();
        Community community = event.getCommunity();
        return new EventMemoryDto(event.getType(), event.getStartsAt(), event.getTimezone(), place, event.getDistanceKm(),
                // A private community is not named on something made to be shared
                community == null || community.getVisibility() != CommunityVisibility.PUBLIC ? null : community.getName(),
                event.getAttendeeCount(), next(event));
    }

    private EventMemoryDto.NextEvent next(Event event) {
        Instant now = Instant.now();
        Long seriesId = event.getSeries() == null ? null : event.getSeries().getId();
        Long communityId = event.getCommunity() == null ? null : event.getCommunity().getId();
        Event next = null;
        if (seriesId != null) {
            next = firstPublic(event.getId(), seriesId, null, now);
        }
        if (next == null && communityId != null) {
            next = firstPublic(event.getId(), null, communityId, now);
        }
        return next == null ? null : new EventMemoryDto.NextEvent(next.getPublicId(), next.getStartsAt(), next.getTimezone());
    }

    private Event firstPublic(Long excludeId, Long seriesId, Long communityId, Instant now) {
        return eventRepository.findNextPublic(excludeId, seriesId, communityId, now, Limit.of(10)).stream()
                .filter(PublicEventService::isPublic).findFirst().orElse(null);
    }

    /**
     * The event if she may see it and confirmed she went. Not seeing it is a 404 (nothing to guess); seeing it without
     * having gone is a 403.
     */
    private Event findAttended(UUID eventPublicId, UserAccount user) {
        Event event = eventService.findVisible(eventPublicId, user);
        boolean went = attendeeRepository.findAttended(event.getId(), user.getId()).map(Boolean.TRUE::equals).orElse(false);
        if (!went) {
            throw new ForbiddenException(MessageKey.of("event.photo.attendeesOnly"));
        }
        return event;
    }

    private EventPhotoDto toDto(PhotoRow row) {
        String prefix = MediaPurpose.EVENT_PHOTO.pathSegment() + "/" + row.mediaId() + "/";
        return new EventPhotoDto(row.mediaId(), new MediaUrlsDto(
                signed(prefix + "thumb.jpg"), signed(prefix + "medium.jpg"), signed(prefix + "large.jpg"),
                positive(row.width()), positive(row.height())), row.mine(), row.createdAt());
    }

    private String signed(String key) {
        return urlSigner.sign(storage.publicUrl(key), key);
    }

    private static Integer positive(Integer value) {
        return value != null && value > 0 ? value : null;
    }
}
