package io.github.yagogefaell.asaltamontes.community.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectVerificationDto(
    @NotBlank(message = "{validation.rejection.reason.required}")
    @Size(max = 500, message = "{validation.reason.size500}")
    String note
) {}
