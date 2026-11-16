package io.github.yagogefaell.asaltamontes.auth.dto;

/** Where to send her to confirm with Google, and the {@code state} to compare when she comes back (T24e). */
public record GoogleReauthStartDto(String url, String state) {}
