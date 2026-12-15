package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.message.dto.ChatPageDto;
import io.github.yagogefaell.asaltamontes.message.dto.ChatSummaryDto;
import io.github.yagogefaell.asaltamontes.message.dto.InboxFilter;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.push.service.PendingCounter;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T10b: chat list by cursor. T67: its two halves (event chats still open, private ones) and no empty chats.
 */
class ChatListIT extends AbstractIntegrationTest {

    @Autowired
    private MessageService messageService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EventService eventService;

    @Autowired
    private PendingCounter pending;

    @Test
    void pagesCoverEveryChatOnce_recentFirst_tiesById_andLeaveOutChatsWithoutMessages() throws Exception {
        UserAccount ana = testData.createUser();
        List<UUID> withMessages = new ArrayList<>();
        List<UUID> withoutMessages = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            UUID id = testData.createPrivateConversation(ana, testData.createUser());
            messageService.processIncomingMessage(id, ana.getId(), "hola " + i);
            withMessages.add(id);
        }
        for (int i = 0; i < 7; i++) {
            withoutMessages.add(testData.createPrivateConversation(ana, testData.createUser()));
        }
        withoutMessages.add(testData.createGroup(ana, testData.createUser()));
        // Four chats with exactly the same time: the id breaks the tie
        List<UUID> tied = withMessages.subList(5, 9);
        jdbcTemplate.update("UPDATE conversations SET last_message_at = (SELECT last_message_at FROM conversations WHERE public_id = ?)"
                + " WHERE public_id IN (" + String.join(",", tied.stream().map(id -> "'" + id + "'").toList()) + ")", tied.get(0));

        List<UUID> seen = new ArrayList<>();
        ChatPageDto page = fetch(chats().param("limit", "4"), ana);
        seen.addAll(page.items().stream().map(ChatSummaryDto::conversationId).toList());
        while (page.hasMore()) {
            page = fetch(chats().param("limit", "4").param("before", page.nextBefore()), ana);
            seen.addAll(page.items().stream().map(ChatSummaryDto::conversationId).toList());
        }

        // T67 (brief M-2): an empty chat is not in the list until its first message
        assertThat(seen).hasSize(15).doesNotHaveDuplicates().doesNotContainAnyElementsOf(withoutMessages);
        // With messages: the latest one first; tied ones by id DESC
        assertThat(seen.get(0)).isEqualTo(withMessages.get(14));
        assertThat(seen.indexOf(tied.get(3))).isLessThan(seen.indexOf(tied.get(2)));
        assertThat(seen.indexOf(tied.get(2))).isLessThan(seen.indexOf(tied.get(1)));
        assertThat(seen.indexOf(tied.get(1))).isLessThan(seen.indexOf(tied.get(0)));
    }

    @Test
    void unreadChats_countsChatsOutsideThePageToo() throws Exception {
        UserAccount ana = testData.createUser();
        for (int i = 0; i < 5; i++) {
            UserAccount other = testData.createUser();
            UUID id = testData.createPrivateConversation(ana, other);
            messageService.processIncomingMessage(id, other.getId(), "¿vienes el domingo?");
            messageService.processIncomingMessage(id, other.getId(), "salimos a las 8");
        }

        ChatPageDto page = fetch(chats().param("limit", "2"), ana);

        assertThat(page.items()).hasSize(2);
        assertThat(page.unreadChats()).isEqualTo(5);
    }

    @Test
    void defaultPageIs30() throws Exception {
        UserAccount ana = testData.createUser();
        for (int i = 0; i < 31; i++) {
            messageService.processIncomingMessage(testData.createPrivateConversation(ana, testData.createUser()), ana.getId(), "hola");
        }

        ChatPageDto page = fetch(chats(), ana);
        assertThat(page.items()).hasSize(30);
        assertThat(page.hasMore()).isTrue();
    }

    @Test
    void manipulatedCursor_isRejectedWith400_includingAChatOfSomeoneElse() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        testData.createPrivateConversation(ana, testData.createUser());
        UUID foreign = testData.createPrivateConversation(bea, testData.createUser());

        // Well-formed tokens naming a chat of someone else or an unknown one, a message cursor, raw ids, garbage
        String messageCursor = OpaqueCursor.encode(OpaqueCursor.MESSAGE, LocalDateTime.now(), foreign);
        for (String cursor : List.of("7", "abc", UUID.randomUUID().toString(), foreign.toString(), messageCursor,
                OpaqueCursor.encode(OpaqueCursor.CHAT, LocalDateTime.now(), foreign),
                OpaqueCursor.encode(OpaqueCursor.CHAT, null, UUID.randomUUID()))) {
            mockMvc.perform(chats().param("before", cursor).with(auth.bearer(ana))).andExpect(status().isBadRequest());
        }
    }

    @Test
    void filters_eventChatsStillOpenInOneHalf_privatesAndGroupsInTheOther_emptyExpiredAndArchivedInNeither() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID privateChat = testData.createPrivateConversation(ana, bea);
        messageService.processIncomingMessage(privateChat, bea.getId(), "¿corremos?");
        UUID group = testData.createGroup(ana, bea);
        messageService.processIncomingMessage(group, bea.getId(), "hola grupo");
        testData.createPrivateConversation(ana, testData.createUser());
        UUID liveEvent = eventChat(ana, "Rodaje del domingo");
        messageService.processIncomingMessage(liveEvent, ana.getId(), "salimos a las 9");
        UUID emptyEvent = eventChat(ana, "Sin mensajes");
        UUID endedEvent = eventChat(ana, "Ya pasó");
        messageService.processIncomingMessage(endedEvent, ana.getId(), "gracias a todas");
        // It ended 7 days and a minute ago: archived; one that ended 6 days ago is still open
        endEvent(endedEvent, Duration.ofDays(7).plusMinutes(1));
        UUID recentEvent = eventChat(ana, "Hace poco");
        messageService.processIncomingMessage(recentEvent, ana.getId(), "fotos");
        endEvent(recentEvent, Duration.ofDays(6));
        Community community = testData.createCommunity(ana);
        UUID archived = testData.createArchivedCommunityChat(community);
        testData.addArchivedMessage(archived, ana, "antiguo");

        ChatPageDto events = fetch(chats().param("filter", "EVENTS"), ana);
        ChatPageDto privates = fetch(chats().param("filter", "PRIVATE"), ana);
        ChatPageDto all = fetch(chats(), ana);

        assertThat(ids(events)).containsExactly(recentEvent, liveEvent);
        assertThat(events.items()).allMatch(chat -> chat.inbox() == InboxFilter.EVENTS);
        assertThat(ids(privates)).containsExactly(group, privateChat);
        assertThat(privates.items()).allMatch(chat -> chat.inbox() == InboxFilter.PRIVATE);
        assertThat(ids(all)).containsExactlyInAnyOrder(recentEvent, liveEvent, group, privateChat)
                .doesNotContain(emptyEvent, endedEvent, archived);
    }

    @Test
    void filteredPages_followTheirOwnCursor() throws Exception {
        UserAccount ana = testData.createUser();
        List<UUID> events = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            UUID chat = eventChat(ana, "Quedada " + i);
            messageService.processIncomingMessage(chat, ana.getId(), "hola " + i);
            events.add(chat);
            messageService.processIncomingMessage(testData.createPrivateConversation(ana, testData.createUser()), ana.getId(), "hola");
        }

        ChatPageDto first = fetch(chats().param("filter", "EVENTS").param("limit", "2"), ana);
        ChatPageDto second = fetch(chats().param("filter", "EVENTS").param("limit", "2").param("before", first.nextBefore()), ana);

        assertThat(ids(first)).containsExactly(events.get(2), events.get(1));
        assertThat(ids(second)).containsExactly(events.get(0));
        assertThat(second.hasMore()).isFalse();
    }

    @Test
    void unreadCounts_splitByHalf_whateverTheFilter_andLeaveOutExpiredEventChats() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID privateChat = testData.createPrivateConversation(ana, bea);
        messageService.processIncomingMessage(privateChat, bea.getId(), "¿vienes?");
        UUID group = testData.createGroup(ana, bea);
        messageService.processIncomingMessage(group, bea.getId(), "hola");
        UUID liveEvent = eventChat(bea, "Rodaje");
        attend(ana, liveEvent);
        messageService.processIncomingMessage(liveEvent, bea.getId(), "salimos a las 9");
        UUID endedEvent = eventChat(bea, "Ya pasó");
        attend(ana, endedEvent);
        messageService.processIncomingMessage(endedEvent, bea.getId(), "gracias");
        endEvent(endedEvent, Duration.ofDays(8));

        for (String filter : List.of("EVENTS", "PRIVATE")) {
            ChatPageDto page = fetch(chats().param("filter", filter), ana);
            assertThat(page.unreadEventChats()).isEqualTo(1);
            assertThat(page.unreadPrivateChats()).isEqualTo(2);
            assertThat(page.unreadChats()).isEqualTo(3);
        }
        // The app icon badge counts the same chats
        assertThat(pending.forUser(ana.getId())).isEqualTo(3);
    }

    @Test
    void cursorAmongChatsWithoutMessages_fromBeforeT67_givesAnEmptyPage() throws Exception {
        UserAccount ana = testData.createUser();
        UUID empty = testData.createPrivateConversation(ana, testData.createUser());

        ChatPageDto page = fetch(chats().param("before", OpaqueCursor.encode(OpaqueCursor.CHAT, null, empty)), ana);

        assertThat(page.items()).isEmpty();
        assertThat(page.hasMore()).isFalse();
    }

    @Test
    void unknownFilter_is400() throws Exception {
        UserAccount ana = testData.createUser();
        mockMvc.perform(chats().param("filter", "COMMUNITY").with(auth.bearer(ana))).andExpect(status().isBadRequest());
    }

    /** The chat of a new event she organizes (she goes, so she is in it). */
    private UUID eventChat(UserAccount organizer, String title) {
        UUID event = eventService.create(new CreateEventDto(testData.uniqueName(title), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", "Parking", null, null, "Vigo", null, null, null,
                EventVisibility.PUBLIC, null), organizer).id();
        return jdbcTemplate.queryForObject("SELECT c.public_id FROM conversations c JOIN events e ON e.id = c.managed_ref_id "
                + "WHERE c.managed_by = 'EVENT' AND e.public_id = ?", UUID.class, event);
    }

    private void attend(UserAccount user, UUID chat) throws Exception {
        UUID event = jdbcTemplate.queryForObject("SELECT e.public_id FROM events e JOIN conversations c ON c.managed_ref_id = e.id "
                + "WHERE c.managed_by = 'EVENT' AND c.public_id = ?", UUID.class, chat);
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(user))).andExpect(status().isOk());
    }

    /** Moves the event of the chat to the past: it ended {@code ago}. */
    private void endEvent(UUID chat, Duration ago) {
        jdbcTemplate.update("UPDATE events SET starts_at = now() - ? * interval '1 second' - interval '2 hours', "
                + "ends_at = now() - ? * interval '1 second' "
                + "WHERE id = (SELECT managed_ref_id FROM conversations WHERE public_id = ?)",
                ago.toSeconds(), ago.toSeconds(), chat);
    }

    private static List<UUID> ids(ChatPageDto page) {
        return page.items().stream().map(ChatSummaryDto::conversationId).toList();
    }

    private static MockHttpServletRequestBuilder chats() {
        return get("/api/conversations");
    }

    private ChatPageDto fetch(MockHttpServletRequestBuilder request, UserAccount user) throws Exception {
        String body = mockMvc.perform(request.with(auth.bearer(user)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, ChatPageDto.class);
    }
}
