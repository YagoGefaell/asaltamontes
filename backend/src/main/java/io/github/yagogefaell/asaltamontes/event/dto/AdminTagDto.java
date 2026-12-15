package io.github.yagogefaell.asaltamontes.event.dto;

/** A tag in the panel (T84), with how many events have it (also past and cancelled ones). */
public record AdminTagDto(String slug, String name, int position, boolean active, long eventCount) {
}
