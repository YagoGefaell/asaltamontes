package io.github.yagogefaell.asaltamontes.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// No minimum password length here: accounts created before T06b may have 6-7 character passwords
public record LoginRequest(
    @NotBlank(message = "{validation.username.required}") @Size(max = 100) String username,
    @NotBlank(message = "{validation.password.required}") @Size(max = 100) String password
) {}
