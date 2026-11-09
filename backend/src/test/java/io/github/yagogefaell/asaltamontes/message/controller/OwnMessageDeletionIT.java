package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDeletedDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.support.StompTestClient.Connection;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T29ad / D-030: the author deletes her own messages in any chat; nobody deletes someone else's without moderation. */
class OwnMessageDeletionIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired private MessageService messageService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void inAPrivateChat_theAuthorDeletesHerOwn_theOtherSeesPlainDeletion_andNobodyDeletesTheOthers() throws Exception {
        UserAccount a = testData.createUser();
        UserAccount b = testData.createUser();
        UUID chat = privateChat(a, b);
        UUID first = messageService.processIncomingMessage(chat, a.getId(), "uno").id();
        UUID mineB = messageService.processIncomingMessage(chat, b.getId(), "dos").id();
        UUID mineA = messageService.processIncomingMessage(chat, a.getId(), "tres").id();

        // Not the author, and a private chat has no moderation
        deleteMessage(b, chat, mineA).andExpect(status().isForbidden());
        deleteMessage(a, chat, mineB).andExpect(status().isForbidden());
        // Not a participant: the chat does not exist for her
        deleteMessage(testData.createUser(), chat, mineA).andExpect(status().isNotFound());

        StompTestClient stomp = new StompTestClient(port, objectMapper);
        Connection other = stomp.connect("Bearer " + auth.loginAs(b));
        BlockingQueue<MessageDeletedDto> deletions = other.subscribe("/user/queue/message-deletions", MessageDeletedDto.class);
        deleteMessage(a, chat, mineA).andExpect(status().isNoContent());
        MessageDeletedDto event = deletions.poll(5, TimeUnit.SECONDS);
        other.disconnect();
        assertThat(event).isNotNull();
        assertThat(event.messageId()).isEqualTo(mineA);
        assertThat(event.conversationId()).isEqualTo(chat);
        assertThat(event.reason()).isEqualTo(MessageDeletedDto.REASON_AUTHOR);

        // Gone for everybody, and the list preview follows the last message that is left
        mockMvc.perform(get("/api/conversations/" + chat + "/messages").with(auth.bearer(b)))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[1].id").value(mineB.toString()));
        mockMvc.perform(get("/api/conversations").with(auth.bearer(b)))
                .andExpect(jsonPath("$.items[0].lastMessage").value("dos"));
        deleteMessage(a, chat, mineA).andExpect(status().isNotFound());
        deleteMessage(a, chat, first).andExpect(status().isNoContent());
    }

    @Test
    void inACommunityChat_aPlainMemberDeletesHerOwnWithoutTraceInTheLog_butNotOthers() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount other = testData.createUser();
        Community community = testData.createCommunity(owner);
        for (UserAccount u : new UserAccount[] {member, other}) {
            mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(u)))
                    .andExpect(status().isCreated());
        }
        UUID chat = UUID.fromString(json(mockMvc.perform(get("/api/communities/" + community.getPublicId() + "/chat")
                .with(auth.bearer(owner)))).get("conversationId").asText());
        UUID ownerMsg = messageService.processIncomingMessage(chat, owner.getId(), "normas").id();
        UUID memberMsg = messageService.processIncomingMessage(chat, member.getId(), "hola").id();

        deleteMessage(other, chat, memberMsg).andExpect(status().isForbidden());
        deleteMessage(member, chat, ownerMsg).andExpect(status().isForbidden());

        deleteMessage(member, chat, memberMsg).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_moderation_log WHERE community_id = ?",
                Integer.class, community.getId())).isZero();

        // The owner deleting her own is also her own (no log); deleting someone else's is moderation (logged)
        UUID ownerSecond = messageService.processIncomingMessage(chat, owner.getId(), "otra").id();
        deleteMessage(owner, chat, ownerSecond).andExpect(status().isNoContent());
        UUID memberSecond = messageService.processIncomingMessage(chat, member.getId(), "spam").id();
        deleteMessage(owner, chat, memberSecond).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_moderation_log WHERE action = 'MESSAGE_DELETED' AND community_id = ?",
                Integer.class, community.getId())).isEqualTo(1);
    }

    @Test
    void systemMessagesCannotBeDeleted() throws Exception {
        UserAccount a = testData.createUser();
        UserAccount b = testData.createUser();
        UUID chat = privateChat(a, b);
        UUID message = messageService.processIncomingMessage(chat, a.getId(), "hola").id();
        jdbc.update("UPDATE messages SET type = 'SYSTEM' WHERE public_id = ?", message);

        deleteMessage(a, chat, message).andExpect(status().isConflict());
    }

    /** BUG-101: in a group with hidden history, a message from before she joined looks exactly like one that does not exist. */
    @Test
    void inAGroupWithHiddenHistory_aMessageFromBeforeSheJoined_answersTheSame404AsAnUnknownOne() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UUID group = testData.createGroup(ana, bea);
        UUID before = messageService.processIncomingMessage(group, ana.getId(), "antes").id();
        mockMvc.perform(post("/api/conversations/" + group + "/participants").with(auth.bearer(ana))
                .contentType(MediaType.APPLICATION_JSON).content("{\"usernames\":[\"" + cris.getUsername() + "\"]}"))
                .andExpect(status().is2xxSuccessful());
        UUID after = messageService.processIncomingMessage(group, ana.getId(), "despues").id();

        String unknown = deleteMessage(cris, group, UUID.randomUUID()).andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();
        String hidden = deleteMessage(cris, group, before).andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();
        assertThat(objectMapper.readTree(hidden).get("detail"))
                .isEqualTo(objectMapper.readTree(unknown).get("detail"));
        // What she can read keeps answering 403, and the message was not touched
        deleteMessage(cris, group, after).andExpect(status().isForbidden());
        deleteMessage(bea, group, before).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM messages WHERE public_id = ?", Integer.class, before)).isOne();
    }

    private UUID privateChat(UserAccount a, UserAccount b) throws Exception {
        return UUID.fromString(json(mockMvc.perform(post("/api/conversations/private").with(auth.bearer(a))
                .contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"" + b.getUsername() + "\"}")))
                .get("conversationId").asText());
    }

    private ResultActions deleteMessage(UserAccount user, UUID chat, UUID message) throws Exception {
        return mockMvc.perform(delete("/api/conversations/" + chat + "/messages/" + message).with(auth.bearer(user)));
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
