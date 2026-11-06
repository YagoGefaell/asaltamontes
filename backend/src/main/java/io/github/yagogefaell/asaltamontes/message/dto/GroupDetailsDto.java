package io.github.yagogefaell.asaltamontes.message.dto;

import io.github.yagogefaell.asaltamontes.message.domain.ChatWriteMode;

import java.util.UUID;

import org.springframework.data.domain.Page;

import io.github.yagogefaell.asaltamontes.community.domain.CommunityRole;
import io.github.yagogefaell.asaltamontes.message.domain.ParticipantRole;

/** Group info panel (T12). {@code imageMediaId} lets an admin keep or replace the image through the media flow.
 * {@code canModerateMessages} (T20d): owner or moderator of the community that manages the chat, who sees the delete action.
 * {@code moderationRole} (T20e): OWNER or MODERATOR in that community, null otherwise; the client uses it with the
 * {@code authorRole} of each message to hide the delete action where the server would answer 403.
 * {@code origin} (T29r): the community or event that manages the chat, null in manual groups.
 * {@code writeMode} (T37): ALL or STAFF; {@code canWrite}: whether the caller may write with that mode (the staff of the
 * chat always may). Muting and a switched-off community chat are still answered when sending.
 * {@code chatDisabled} (T29aq): the chat belongs to a community whose moderation switched it off (nobody writes, history
 * stays readable); {@code canWrite} is then false.
 * {@code canChangeWriteMode} (T37): she is the staff of the chat, who switches the mode. */
public record GroupDetailsDto(
    UUID id,
    String name,
    String imageUrl,
    UUID imageMediaId,
    int participantCount,
    ParticipantRole myRole,
    boolean historyVisibleToNew,
    boolean managed,
    boolean canModerateMessages,
    CommunityRole moderationRole,
    GroupOriginDto origin,
    ChatWriteMode writeMode,
    boolean canWrite,
    boolean chatDisabled,
    boolean canChangeWriteMode,
    Page<ParticipantDto> participants
) {}
