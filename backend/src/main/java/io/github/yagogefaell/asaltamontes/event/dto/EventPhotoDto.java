package io.github.yagogefaell.asaltamontes.event.dto;

import java.time.Instant;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.media.dto.MediaUrlsDto;

/**
 * T89a: a photo of an event (its id is the media id). Signed URLs, like post photos. Who uploaded it is not said: only
 * whether it is hers ({@code mine}, she can delete it), so the gallery and the memory card never carry a name.
 */
public record EventPhotoDto(UUID id, MediaUrlsDto urls, boolean mine, Instant createdAt) {}
