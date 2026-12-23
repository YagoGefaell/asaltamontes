package io.github.yagogefaell.asaltamontes.event.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** T89a: a photo for the event, the id returned by {@code POST /api/media} (purpose EVENT_PHOTO). */
public record AddEventPhotoDto(@NotNull(message = "{validation.eventPhoto.required}") UUID mediaId) {}
