package io.github.yagogefaell.asaltamontes.community.dto;

/** The place of a community as everyone sees it (D-081): its town, province, country and the centre of the town. */
public record PlaceDto(String name, String province, String country, double latitude, double longitude) {
}
