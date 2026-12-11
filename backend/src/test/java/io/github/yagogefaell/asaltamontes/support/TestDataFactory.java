package io.github.yagogefaell.asaltamontes.support;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.common.identifier.UuidV7;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.dto.CreateCommunityDto;
import io.github.yagogefaell.asaltamontes.community.dto.PlaceInputDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityService;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;
import io.github.yagogefaell.asaltamontes.user.service.UserService;
import lombok.RequiredArgsConstructor;

/**
 * Creates test data through the real services, with unique names so tests can share the database.
 */
@TestComponent
@RequiredArgsConstructor
public class TestDataFactory {

    public static final String DEFAULT_PASSWORD = "password123";

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    private final UserService userService;
    private final CommunityService communityService;
    private final MessageService messageService;
    private final UserProfileRepository profileRepository;
    private final JdbcTemplate jdbc;

    public String uniqueName(String prefix) {
        return prefix + "_" + System.nanoTime() % 1_000_000 + "_" + SEQUENCE.incrementAndGet();
    }

    /**
     * Registers a user with a PUBLIC profile and {@link #DEFAULT_PASSWORD}. Registration itself creates private
     * profiles; since T23a that means follow requests, so the tests that are not about privacy start from public
     * ones. Use {@link #createPrivateUser()} for the others.
     */
    public UserAccount createUser() {
        return createUser(uniqueName("user"));
    }

    public UserAccount createUser(String username) {
        UserAccount user = createPrivateUser(username);
        profileRepository.findByUserId(user.getId()).ifPresent(profile -> {
            profile.setIsPublicProfile(true);
            profileRepository.save(profile);
        });
        return user;
    }

    public UserAccount createPrivateUser() {
        return createPrivateUser(uniqueName("user"));
    }

    public UserAccount createPrivateUser(String username) {
        return userService.registerUserWithProfile(
                "Test User",
                username,
                username + "@test.local",
                DEFAULT_PASSWORD,
                DEFAULT_PASSWORD
        );
    }

    public Community createCommunity(UserAccount owner) {
        return communityService.create(new CreateCommunityDto(uniqueName("community"), "Test community", null, null, place()), owner);
    }

    /**
     * D-081: the place every test community gets unless the test cares: a town at (0, 0), far from every zone and from
     * the zones of the users of the tests, so it changes no proximity.
     */
    public PlaceInputDto place() {
        return new PlaceInputDto("Pueblo de pruebas", null, "ES", 0.0, 0.0);
    }

    /** {@link #place()} as the JSON body of a request. */
    public java.util.Map<String, Object> placeJson() {
        return java.util.Map.of("name", "Pueblo de pruebas", "country", "ES", "latitude", 0.0, "longitude", 0.0);
    }

    /** A manual group: {@code creator} (its admin) and the given members. */
    public UUID createGroup(UserAccount creator, UserAccount... members) {
        return messageService.createGroupConversation(creator.getUsername(), uniqueName("group"), null, null,
                java.util.Arrays.stream(members).map(UserAccount::getUsername).toList()).conversationId();
    }

    public UUID createPrivateConversation(UserAccount user1, UserAccount user2) {
        return messageService.createOrGetPrivateConversation(user1.getUsername(), user2.getUsername()).conversationId();
    }

    /**
     * The archived chat of a community, as V15 and V54 left it (T65c): nothing creates one any more, so tests that need
     * one insert it, with the members the community has now (not the expelled) as participants.
     */
    public UUID createArchivedCommunityChat(Community community) {
        UUID chat = UuidV7.next();
        jdbc.update("""
                INSERT INTO conversations (public_id, chat_type, group_name, group_image, managed_by, managed_ref_id, created_at, archived_at)
                VALUES (?, 'GROUP', ?, ?, 'COMMUNITY', ?, now(), now())
                """, chat, community.getName(), community.getImageUrl(), community.getId());
        jdbc.update("""
                INSERT INTO conversation_participants (conversation_id, user_id, role, unread_count, joined_at)
                SELECT c.id, m.user_account_id, 'MEMBER', 0, now()
                FROM conversations c JOIN community_members m ON m.community_id = c.managed_ref_id
                WHERE c.public_id = ? AND m.status <> 'BANNED'
                """, chat);
        return chat;
    }

    /** A message written in an archived chat before it was archived; it becomes the preview of the chat. */
    public UUID addArchivedMessage(UUID chat, UserAccount sender, String content) {
        UUID message = UuidV7.next();
        java.time.LocalDateTime sentAt = OpaqueCursor.truncate(java.time.LocalDateTime.now());
        jdbc.update("""
                INSERT INTO messages (public_id, conversation_id, sender_id, content, sent_at, type)
                SELECT ?, c.id, ?, ?, ?, 'USER' FROM conversations c WHERE c.public_id = ?
                """, message, sender.getId(), content, sentAt, chat);
        jdbc.update("UPDATE conversations SET last_message = ?, last_message_at = ?, last_sender_id = ? WHERE public_id = ?",
                content, sentAt, sender.getId(), chat);
        return message;
    }
}
