package io.github.yagogefaell.asaltamontes.message.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Size;

public record CreateGroupDto(
	@Size(max = 80, message = "{validation.group.name.size}")
	String groupName,
	// Only a URL of one of our own uploads is accepted (BUG-057); groupMediaId is the preferred way
	@Size(max = 255, message = "{validation.imageUrl.size}")
	String groupImage,
	UUID groupMediaId,
	List<String> users
) {}
