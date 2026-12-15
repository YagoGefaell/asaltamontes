package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.event.domain.EventType;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.event.dto.CreateEventDto;
import io.github.yagogefaell.asaltamontes.event.service.EventService;
import io.github.yagogefaell.asaltamontes.message.dto.ChatErrorDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.dto.SendMessageCommandDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.support.StompTestClient.Connection;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T37 / D-033: "Solo la moderación puede escribir" in event and group chats; community chats are archived (T65c). */
class ChatWriteModeIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;
    @Autowired private MessageService messageService;
    @Autowired private EventService eventService;
    @Autowired private JdbcTemplate jdbc;
    private StompTestClient stomp;

    @BeforeEach
    void setUp() {
        stomp = new StompTestClient(port, objectMapper);
    }

    @Test
    void communityChat_isArchived_soNobodySwitchesItsMode_andNobodyWrites() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount mod = testData.createUser();
        UserAccount member = testData.createUser();
        Community community = testData.createCommunity(owner);
        for (UserAccount u : new UserAccount[] {mod, member}) {
            mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(u))).andExpect(status().isCreated());
        }
        mockMvc.perform(put("/api/communities/" + community.getPublicId() + "/members/" + mod.getUsername() + "/role")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MODERATOR\"}"))
                .andExpect(status().isNoContent());
        UUID chat = testData.createArchivedCommunityChat(community);

        // T65c: the mode of T37 no longer applies to community chats, not even for the owner (409, the chat is archived)
        for (UserAccount who : new UserAccount[] {owner, mod, member}) {
            writeMode(who, chat, "STAFF").andExpect(status().isConflict());
            JsonNode details = json(groupDetails(who, chat));
            assertThat(details.get("archived").asBoolean()).isTrue();
            assertThat(details.get("canWrite").asBoolean()).isFalse();
            assertThat(details.get("canChangeWriteMode").asBoolean()).isFalse();
            assertThat(details.get("writeMode").asText()).isEqualTo("ALL");
            assertThatThrownBy(() -> messageService.processIncomingMessage(chat, who.getId(), "hola"))
                    .isInstanceOf(ForbiddenException.class);
        }
        assertThat(systemMessages(chat)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_moderation_log WHERE community_id = ? AND action = 'CHAT_WRITE_MODE_CHANGED'",
                Integer.class, community.getId())).isZero();
    }

    @Test
    void overTheWebSocket_aMemberGetsTheErrorAndNothingIsSent_andEverybodySeesTheChangeAsItHappens() throws Exception {
        UserAccount admin = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID group = testData.createGroup(admin, bea);
        Connection beaConnection = stomp.connect("Bearer " + auth.loginAs(bea));
        BlockingQueue<MessageDto> beaInbox = beaConnection.subscribe("/user/queue/messages", MessageDto.class);
        BlockingQueue<ChatErrorDto> beaErrors = beaConnection.subscribe("/user/queue/errors", ChatErrorDto.class);

        writeMode(admin, group, "STAFF").andExpect(status().isOk());
        // The system message tells the clients, with the new mode in its payload
        MessageDto notice = beaInbox.poll(5, TimeUnit.SECONDS);
        assertThat(notice).isNotNull();
        assertThat(notice.systemPayload()).containsEntry("action", "WRITE_MODE_CHANGED").containsEntry("writeMode", "STAFF");

        beaConnection.send("/app/chat.send", new SendMessageCommandDto(group, "¿puedo?"));
        ChatErrorDto error = beaErrors.poll(5, TimeUnit.SECONDS);
        assertThat(error).isNotNull();
        assertThat(error.detail()).isEqualTo("Solo la moderación puede escribir en este chat");
        assertThat(beaInbox.poll(1, TimeUnit.SECONDS)).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM messages m JOIN conversations c ON c.id = m.conversation_id "
                + "WHERE c.public_id = ? AND m.content = '¿puedo?'", Integer.class, group)).isZero();
        beaConnection.disconnect();
    }

    @Test
    void manualGroup_onlyItsAdminsSwitchIt() throws Exception {
        UserAccount admin = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID group = testData.createGroup(admin, bea);

        writeMode(bea, group, "STAFF").andExpect(status().isForbidden());
        writeMode(admin, group, "STAFF").andExpect(status().isOk());
        assertThatThrownBy(() -> messageService.processIncomingMessage(group, bea.getId(), "hola")).isInstanceOf(ForbiddenException.class);
        assertThat(messageService.processIncomingMessage(group, admin.getId(), "aviso").content()).isEqualTo("aviso");
        // Setting the mode it already has posts no second system message
        long before = systemMessages(group);
        writeMode(admin, group, "STAFF").andExpect(status().isOk());
        assertThat(systemMessages(group)).isEqualTo(before);
    }

    @Test
    void eventChat_onlyTheOrganizerSwitchesIt() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount attendee = testData.createUser();
        UUID event = eventService.create(io.github.yagogefaell.asaltamontes.support.TestDataFactory.publishable(new CreateEventDto(testData.uniqueName("Quedada"), null, EventType.MEETUP,
                Instant.now().plus(3, ChronoUnit.DAYS), null, "Europe/Madrid", "Parking", null, null, "Vigo", null, null, null, EventVisibility.PUBLIC, null)), organizer).id();
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(attendee))).andExpect(status().is2xxSuccessful());
        UUID chat = UUID.fromString(json(mockMvc.perform(get("/api/events/" + event + "/chat").with(auth.bearer(organizer))))
                .get("conversationId").asText());

        writeMode(attendee, chat, "STAFF").andExpect(status().isForbidden());
        writeMode(organizer, chat, "STAFF").andExpect(status().isOk());
        assertThat(json(mockMvc.perform(get("/api/events/" + event + "/chat").with(auth.bearer(attendee)))).get("canWrite").asBoolean()).isFalse();
        assertThat(json(mockMvc.perform(get("/api/events/" + event + "/chat").with(auth.bearer(organizer)))).get("canWrite").asBoolean()).isTrue();
        assertThatThrownBy(() -> messageService.processIncomingMessage(chat, attendee.getId(), "hola")).isInstanceOf(ForbiddenException.class);
        assertThat(messageService.processIncomingMessage(chat, organizer.getId(), "nos vemos a las 9").content()).isEqualTo("nos vemos a las 9");
    }

    @Test
    void privateChatsAndOutsiders_haveNoMode() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount outsider = testData.createUser();
        UUID privateChat = testData.createPrivateConversation(ana, bea);
        UUID group = testData.createGroup(ana, bea);

        writeMode(ana, privateChat, "STAFF").andExpect(status().isNotFound());
        writeMode(outsider, group, "STAFF").andExpect(status().isNotFound());
        writeMode(ana, group, "NADA").andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/conversations/" + group + "/write-mode").with(auth.bearer(ana))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- helpers

    private ResultActions writeMode(UserAccount user, UUID chat, String mode) throws Exception {
        return mockMvc.perform(put("/api/conversations/" + chat + "/write-mode").with(auth.bearer(user))
                .contentType(MediaType.APPLICATION_JSON).content("{\"writeMode\":\"" + mode + "\"}"));
    }

    private ResultActions groupDetails(UserAccount user, UUID chat) throws Exception {
        return mockMvc.perform(get("/api/conversations/" + chat).with(auth.bearer(user))).andExpect(status().isOk());
    }

    private long systemMessages(UUID chat) {
        return jdbc.queryForObject("SELECT count(*) FROM messages m JOIN conversations c ON c.id = m.conversation_id "
                + "WHERE c.public_id = ? AND m.type = 'SYSTEM'", Long.class, chat);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
