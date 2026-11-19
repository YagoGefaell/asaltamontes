package io.github.yagogefaell.asaltamontes.media.dto;

/**
 * Public URLs of the three variants of an image (longest side 128, 640 and 1280 px), and the size of the processed
 * original (T53a: its shape for the Explore mosaic; null for photos stored without it).
 */
public record MediaUrlsDto(String thumb, String medium, String large, Integer width, Integer height) {
}
