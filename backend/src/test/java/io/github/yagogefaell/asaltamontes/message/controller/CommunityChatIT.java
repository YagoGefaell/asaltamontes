package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.message.dto.ChatErrorDto;
import io.github.yagogefaell.asaltamontes.message.dto.ConversationRemovedDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDeletedDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.dto.SendMessageCommandDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.support.StompTestClient.Connection;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T20 and T65c (D-052.6): the chat of each community is archived read only. Its participants read it from the
 * community, nobody writes, it is not in the chat list nor in the unread count, and nothing creates or joins one.
 */
class CommunityChatIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired private MessageService messageService;
    @Autowired private JdbcTemplate jdbc;

    private StompTestClient stomp;

    @BeforeEach
    void setUp() {
        stomp = new StompTestClient(port, objectMapper);
    }

    @Test
    void anArchivedChat_isReadByItsParticipants_butIsNotInTheChatListNorInTheUnreadCount() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount outsider = testData.createUser();
        Community community = testData.createCommunity(owner);
        join(member, community).andExpect(status().isCreated());
        UUID chat = testData.createArchivedCommunityChat(community);
        testData.addArchivedMessage(chat, owner, "normas");
        // Something left unread from before the archive (V54 resets it; the counters leave it out anyway)
        jdbc.update("UPDATE conversation_participants SET unread_count = 3 WHERE conversation_id = "
                + "(SELECT id FROM conversations WHERE public_id = ?)", chat);
        UUID group = testData.createGroup(owner, member);
        jdbc.update("UPDATE conversation_participants SET unread_count = 1 WHERE conversation_id = "
                + "(SELECT id FROM conversations WHERE public_id = ?)", group);

        assertThat(chatOf(member, community)).isEqualTo(chat);
        mockMvc.perform(get("/api/conversations/" + chat + "/messages").with(auth.bearer(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].content").value("normas"))
                .andExpect(jsonPath("$.items[0].authorRole").value("OWNER"));
        mockMvc.perform(get("/api/conversations/" + chat).with(auth.bearer(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true))
                .andExpect(jsonPath("$.canWrite").value(false))
                .andExpect(jsonPath("$.canChangeWriteMode").value(false))
                .andExpect(jsonPath("$.origin.type").value("COMMUNITY"))
                .andExpect(jsonPath("$.origin.slug").value(community.getSlug()));
        // Only the manual group is in her list, and nothing unread is counted for the archived chat
        mockMvc.perform(get("/api/conversations").with(auth.bearer(member)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].conversationId").value(group.toString()))
                .andExpect(jsonPath("$.unreadChats").value(1));
        // The settings of the community link to it, for whoever is still in it
        mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(member)))
                .andExpect(jsonPath("$.archivedChat").value(true));

        // Not a member: same 404 as a community that does not exist, and the chat is invisible to her
        chatRequest(outsider, community).andExpect(status().isNotFound());
        chatRequest(outsider, UUID.randomUUID()).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/conversations/" + chat + "/messages").with(auth.bearer(outsider))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(outsider)))
                .andExpect(jsonPath("$.archivedChat").value(false));
    }

    @Test
    void nobodyWritesInAnArchivedChat_notEvenTheOwner_norOverTheWebSocket() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        Community community = testData.createCommunity(owner);
        join(member, community).andExpect(status().isCreated());
        UUID chat = testData.createArchivedCommunityChat(community);
        testData.addArchivedMessage(chat, owner, "antes");

        for (UserAccount who : new UserAccount[] {owner, member}) {
            assertThatThrownBy(() -> messageService.processIncomingMessage(chat, who.getId(), "hola"))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessageContaining("archivado");
        }

        Connection ownerConnection = stomp.connect("Bearer " + auth.loginAs(owner));
        BlockingQueue<MessageDto> ownerInbox = ownerConnection.subscribe("/user/queue/messages", MessageDto.class);
        Connection memberConnection = stomp.connect("Bearer " + auth.loginAs(member));
        BlockingQueue<ChatErrorDto> errors = memberConnection.subscribe("/user/queue/errors", ChatErrorDto.class);

        memberConnection.send("/app/chat.send", new SendMessageCommandDto(chat, "hola"));

        ChatErrorDto error = errors.poll(5, TimeUnit.SECONDS);
        assertThat(error).isNotNull();
        assertThat(error.detail()).isEqualTo("Este chat está archivado y solo se puede leer");
        assertThat(ownerInbox.poll(1, TimeUnit.SECONDS)).isNull();
        assertThat(messages(chat)).isEqualTo(1);
        ownerConnection.disconnect();
        memberConnection.disconnect();
    }

    @Test
    void nothingCreatesNorJoinsACommunityChat_anyMore() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount late = testData.createUser();
        Community fresh = testData.createCommunity(owner);

        // A new community has no chat
        assertThat(jdbc.queryForObject("SELECT count(*) FROM conversations WHERE managed_by = 'COMMUNITY' AND managed_ref_id = ?",
                Integer.class, fresh.getId())).isZero();
        chatRequest(owner, fresh).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/communities/" + fresh.getSlug()).with(auth.bearer(owner)))
                .andExpect(jsonPath("$.archivedChat").value(false));

        // Joining a community with an archived chat does not put her in it, nor does asking for it
        Community old = testData.createCommunity(owner);
        UUID chat = testData.createArchivedCommunityChat(old);
        testData.addArchivedMessage(chat, owner, "de antes");
        join(late, old).andExpect(status().isCreated());

        chatRequest(late, old).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/conversations/" + chat + "/messages").with(auth.bearer(late))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/communities/" + old.getSlug()).with(auth.bearer(late)))
                .andExpect(jsonPath("$.archivedChat").value(false));
        assertThat(participants(chat)).isEqualTo(1);
    }

    @Test
    void anEmptyArchivedChat_isNotOfferedInTheSettings() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);
        UUID chat = testData.createArchivedCommunityChat(community);

        assertThat(chatOf(owner, community)).isEqualTo(chat);
        mockMvc.perform(get("/api/communities/" + community.getSlug()).with(auth.bearer(owner)))
                .andExpect(jsonPath("$.archivedChat").value(false));
    }

    @Test
    void leavingOrBeingExpelled_takesHerOutOfTheArchivedChat_forGood() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount leaving = testData.createUser();
        UserAccount expelled = testData.createUser();
        Community community = testData.createCommunity(owner);
        join(leaving, community).andExpect(status().isCreated());
        join(expelled, community).andExpect(status().isCreated());
        UUID chat = testData.createArchivedCommunityChat(community);
        testData.addArchivedMessage(chat, owner, "hola");
        Connection expelledConnection = stomp.connect("Bearer " + auth.loginAs(expelled));
        BlockingQueue<ConversationRemovedDto> removed = expelledConnection.subscribe("/user/queue/conversations", ConversationRemovedDto.class);

        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/leave").with(auth.bearer(leaving)))
                .andExpect(status().isNoContent());
        moderate(owner, community, expelled, "ban").andExpect(status().isNoContent());

        ConversationRemovedDto event = removed.poll(5, TimeUnit.SECONDS);
        assertThat(event).isNotNull();
        assertThat(event.conversationId()).isEqualTo(chat);
        assertThat(event.reason()).isEqualTo("REMOVED");
        expelledConnection.disconnect();
        for (UserAccount gone : new UserAccount[] {leaving, expelled}) {
            chatRequest(gone, community).andExpect(status().isNotFound());
            mockMvc.perform(get("/api/conversations/" + chat + "/messages").with(auth.bearer(gone))).andExpect(status().isNotFound());
        }
        assertThat(participants(chat)).isEqualTo(1);

        // Coming back does not give it back: nobody joins an archived chat
        join(leaving, community).andExpect(status().isCreated());
        moderate(owner, community, expelled, "unban").andExpect(status().isNoContent());
        chatRequest(leaving, community).andExpect(status().isNotFound());
        chatRequest(expelled, community).andExpect(status().isNotFound());
        assertThatThrownBy(() -> messageService.processIncomingMessage(chat, expelled.getId(), "dejadme entrar"))
                .isInstanceOf(NotFoundException.class);
        assertThat(participants(chat)).isEqualTo(1);
    }

    @Test
    void nobodyManagesTheMembersOrTheChatByHand() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount other = testData.createUser();
        Community community = testData.createCommunity(owner);
        join(member, community).andExpect(status().isCreated());
        UUID chat = testData.createArchivedCommunityChat(community);

        mockMvc.perform(post("/api/conversations/" + chat + "/participants").with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"usernames\":[\"" + other.getUsername() + "\"]}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/conversations/" + chat + "/participants/" + member.getUsername()).with(auth.bearer(owner)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/conversations/" + chat).with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"groupName\":\"otro\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/conversations/" + chat + "/leave").with(auth.bearer(member)))
                .andExpect(status().isConflict());
        assertThat(participants(chat)).isEqualTo(2);
    }

    @Test
    void theModerationStillDeletesMessagesOfTheArchivedChat_withTheSameHierarchy() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount mod = testData.createUser();
        UserAccount member = testData.createUser();
        UserAccount other = testData.createUser();
        Community community = testData.createCommunity(owner);
        for (UserAccount u : new UserAccount[] {mod, member, other}) {
            join(u, community).andExpect(status().isCreated());
        }
        promote(owner, community, mod);
        UUID chat = testData.createArchivedCommunityChat(community);
        UUID kept = testData.addArchivedMessage(chat, owner, "normas");
        UUID spam = testData.addArchivedMessage(chat, member, "spam");
        UUID ownerMsg = testData.addArchivedMessage(chat, owner, "aviso");

        // A plain member cannot delete someone else's; someone outside the chat does not even see it
        deleteMessage(other, chat, spam).andExpect(status().isForbidden());
        deleteMessage(testData.createUser(), chat, spam).andExpect(status().isNotFound());
        // A moderator cannot delete what the owner wrote
        deleteMessage(mod, chat, ownerMsg).andExpect(status().isForbidden());

        Connection otherConnection = stomp.connect("Bearer " + auth.loginAs(other));
        BlockingQueue<MessageDeletedDto> deletions = otherConnection.subscribe("/user/queue/message-deletions", MessageDeletedDto.class);
        deleteMessage(mod, chat, spam).andExpect(status().isNoContent());
        MessageDeletedDto event = deletions.poll(5, TimeUnit.SECONDS);
        assertThat(event).isNotNull();
        assertThat(event.messageId()).isEqualTo(spam);
        assertThat(event.reason()).isEqualTo(MessageDeletedDto.REASON_MODERATION);
        otherConnection.disconnect();
        deleteMessage(owner, chat, ownerMsg).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/conversations/" + chat + "/messages").with(auth.bearer(other)))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(kept.toString()));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_moderation_log WHERE action = 'MESSAGE_DELETED' AND community_id = ?",
                Integer.class, community.getId())).isEqualTo(1);
    }

    @Test
    void chatEnabled_isNoLongerASetting_andIsIgnored() throws Exception {
        UserAccount owner = testData.createUser();
        Community community = testData.createCommunity(owner);

        // An app with the old settings in its cache may still send it: nothing changes and nothing is logged
        mockMvc.perform(patch("/api/communities/" + community.getPublicId()).with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"chatEnabled\":false}"))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM community_moderation_log WHERE community_id = ? AND action = 'COMMUNITY_UPDATED'",
                Integer.class, community.getId())).isZero();
    }

    @Test
    void renamingTheCommunity_renamesItsArchivedChat_andDeletingItDeletesTheChat() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount member = testData.createUser();
        Community community = testData.createCommunity(owner);
        join(member, community).andExpect(status().isCreated());
        UUID chat = testData.createArchivedCommunityChat(community);
        testData.addArchivedMessage(chat, owner, "adiós");

        mockMvc.perform(patch("/api/communities/" + community.getPublicId()).with(auth.bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Nuevo nombre\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archivedChat").value(true));
        mockMvc.perform(get("/api/conversations/" + chat).with(auth.bearer(owner)))
                .andExpect(jsonPath("$.name").value("Nuevo nombre"));

        mockMvc.perform(delete("/api/communities/" + community.getPublicId()).with(auth.bearer(owner)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/conversations/" + chat + "/messages").with(auth.bearer(member))).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM conversations WHERE public_id = ?", Integer.class, chat)).isZero();
    }

    @Test
    void aMutedMember_isStillMutedWhenSheComesBack() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount muted = testData.createUser();
        Community community = testData.createCommunity(owner);
        join(muted, community).andExpect(status().isCreated());
        moderate(owner, community, muted, "mute").andExpect(status().isNoContent());

        // Leaving is allowed while muted (decision of Yago, 2026-10-29); the silence applies again on her return
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/leave").with(auth.bearer(muted)))
                .andExpect(status().isNoContent());
        join(muted, community).andExpect(status().isCreated());
        assertThat(memberStatus(community, muted)).isEqualTo("MUTED");

        // Also through an approved request of a private community
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/leave").with(auth.bearer(muted)))
                .andExpect(status().isNoContent());
        jdbc.update("UPDATE communities SET visibility = 'PRIVATE' WHERE id = ?", community.getId());
        join(muted, community).andExpect(status().is2xxSuccessful());
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/requests/" + muted.getUsername() + "/approve")
                .with(auth.bearer(owner))).andExpect(status().isNoContent());
        assertThat(memberStatus(community, muted)).isEqualTo("MUTED");

        // Unmuting lifts it for good: leaving and coming back later does not mute her again
        moderate(owner, community, muted, "unmute").andExpect(status().isNoContent());
        jdbc.update("UPDATE communities SET visibility = 'PUBLIC' WHERE id = ?", community.getId());
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/leave").with(auth.bearer(muted)))
                .andExpect(status().isNoContent());
        join(muted, community).andExpect(status().isCreated());
        assertThat(memberStatus(community, muted)).isEqualTo("ACTIVE");
    }

    @Test
    void aModeratorMutesMembers_butNotTheOwnerNorAnotherModerator() throws Exception {
        UserAccount owner = testData.createUser();
        UserAccount mod = testData.createUser();
        UserAccount otherMod = testData.createUser();
        UserAccount member = testData.createUser();
        Community community = testData.createCommunity(owner);
        for (UserAccount u : new UserAccount[] {mod, otherMod, member}) {
            join(u, community).andExpect(status().isCreated());
        }
        promote(owner, community, mod);
        promote(owner, community, otherMod);

        moderate(mod, community, member, "mute").andExpect(status().isNoContent());
        moderate(mod, community, owner, "mute").andExpect(status().isConflict());
        moderate(mod, community, otherMod, "mute").andExpect(status().isForbidden());
        // The owner can mute a moderator
        moderate(owner, community, otherMod, "mute").andExpect(status().isNoContent());
    }

    // ---- helpers ----

    private ResultActions deleteMessage(UserAccount user, UUID chat, UUID message) throws Exception {
        return mockMvc.perform(delete("/api/conversations/" + chat + "/messages/" + message).with(auth.bearer(user)));
    }

    private void promote(UserAccount owner, Community community, UserAccount target) throws Exception {
        mockMvc.perform(put("/api/communities/" + community.getPublicId() + "/members/" + target.getUsername() + "/role")
                .with(auth.bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"MODERATOR\"}"))
                .andExpect(status().isNoContent());
    }

    private ResultActions chatRequest(UserAccount user, Community community) throws Exception {
        return chatRequest(user, community.getPublicId());
    }

    private ResultActions chatRequest(UserAccount user, UUID communityId) throws Exception {
        return mockMvc.perform(get("/api/communities/" + communityId + "/chat").with(auth.bearer(user)));
    }

    private UUID chatOf(UserAccount user, Community community) throws Exception {
        return UUID.fromString(json(chatRequest(user, community).andExpect(status().isOk())).get("conversationId").asText());
    }

    private ResultActions join(UserAccount user, Community community) throws Exception {
        return mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(user)));
    }

    private ResultActions moderate(UserAccount actor, Community community, UserAccount target, String verb) throws Exception {
        return mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/members/" + target.getUsername() + "/" + verb)
                .with(auth.bearer(actor)).contentType(MediaType.APPLICATION_JSON).content("{}"));
    }

    private String memberStatus(Community community, UserAccount user) {
        return jdbc.queryForObject("SELECT status FROM community_members WHERE community_id = ? AND user_account_id = ?",
                String.class, community.getId(), user.getId());
    }

    private int participants(UUID chat) {
        return jdbc.queryForObject("SELECT count(*) FROM conversation_participants p JOIN conversations c ON c.id = p.conversation_id "
                + "WHERE c.public_id = ?", Integer.class, chat);
    }

    private int messages(UUID chat) {
        return jdbc.queryForObject("SELECT count(*) FROM messages m JOIN conversations c ON c.id = m.conversation_id "
                + "WHERE c.public_id = ?", Integer.class, chat);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
