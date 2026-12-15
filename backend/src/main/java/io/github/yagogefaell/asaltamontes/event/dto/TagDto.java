package io.github.yagogefaell.asaltamontes.event.dto;

/** A tag of an event (T84): {@code slug} names it in the API (and in the filter of the search), {@code name} is shown. */
public record TagDto(String slug, String name) {
}
