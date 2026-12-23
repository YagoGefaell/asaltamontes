package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record AddParticipantsDto(
    @NotEmpty(message = "{validation.participants.required}")
    @Size(max = 50, message = "{validation.participants.max}")
    List<String> usernames
) {}
