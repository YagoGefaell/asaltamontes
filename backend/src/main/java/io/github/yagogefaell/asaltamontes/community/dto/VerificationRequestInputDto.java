package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of the owner's request. The link is optional and only http(s): it is shown as text, never opened by us. */
public record VerificationRequestInputDto(
    @NotBlank(message = "{validation.verification.reason.required}")
    @Size(max = 1000, message = "{validation.verification.reason.size}")
    String reason,

    @Size(max = 300, message = "{validation.verification.link.size}")
    @Pattern(regexp = "^(?i)https?://\\S+$", message = "{validation.verification.link.pattern}")
    String link
) {}
