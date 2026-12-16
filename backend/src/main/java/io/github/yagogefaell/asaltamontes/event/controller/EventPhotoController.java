package io.github.yagogefaell.asaltamontes.event.controller;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.event.dto.AddEventPhotoDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventMemoryDto;
import io.github.yagogefaell.asaltamontes.event.dto.EventPhotoDto;
import io.github.yagogefaell.asaltamontes.event.service.EventPhotoService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** T89a (P5): photos of an event and its «Recuerdo» card, for those who went. */
@RestController
@RequestMapping("/api/events/{eventId}")
@RequiredArgsConstructor
public class EventPhotoController {

    private final EventPhotoService photoService;

    /** The id of an upload of hers ({@code POST /api/media}, purpose EVENT_PHOTO). */
    @PostMapping("/photos")
    public ResponseEntity<EventPhotoDto> addPhoto(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @Valid @RequestBody AddEventPhotoDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(photoService.add(eventId, request.mediaId(), currentUser));
    }

    @GetMapping("/photos")
    public ResponseEntity<Page<EventPhotoDto>> getPhotos(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(photoService.list(eventId, currentUser, pageable));
    }

    @DeleteMapping("/photos/{photoId}")
    public ResponseEntity<Void> deletePhoto(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId,
            @PathVariable UUID photoId) {
        photoService.delete(eventId, photoId, currentUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/memory")
    public ResponseEntity<EventMemoryDto> getMemory(
            @AuthenticationPrincipal UserAccount currentUser,
            @PathVariable UUID eventId) {
        return ResponseEntity.ok(photoService.memory(eventId, currentUser));
    }
}
