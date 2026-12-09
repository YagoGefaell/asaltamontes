package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessagePageDto;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationParticipantRepository;
import io.github.yagogefaell.asaltamontes.message.repository.ConversationRepository;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;

/**
 * T10: chat history by cursor.
 */
class ChatHistoryIT extends AbstractIntegrationTest {

    @Autowired
    private MessageService messageService;

    @Autowired
    private ConversationParticipantRepository participantRepository;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private UserProfileRepository profiles;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void consecutivePages_coverTheWholeHistoryOnceInOrder() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID conversationId = testData.createPrivateConversation(ana, bea);
        for (int i = 1; i <= 75; i++) {
            messageService.processIncomingMessage(conversationId, ana.getId(), "mensaje " + i);
        }

        List<String> all = new ArrayList<>();
        MessagePageDto page = fetch(history(conversationId).param("limit", "30"), bea);
        assertThat(page.items()).hasSize(30);
        assertThat(page.items().get(29).content()).isEqualTo("mensaje 75");
        all.addAll(0, page.items().stream().map(MessageDto::content).toList());

        while (page.hasMore()) {
            page = fetch(history(conversationId).param("limit", "30").param("before", page.nextBefore()), bea);
            all.addAll(0, page.items().stream().map(MessageDto::content).toList());
        }

        assertThat(page.nextBefore()).isNull();
        assertThat(all).hasSize(75).doesNotHaveDuplicates();
        assertThat(all.get(0)).isEqualTo("mensaje 1");
        assertThat(all.get(74)).isEqualTo("mensaje 75");
    }

    @Test
    void messages_carryTheAuthorsCurrentAvatarAndFullName_inHistoryAndInTheSentFrame() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        var anaProfile = profiles.findByUserId(ana.getId()).orElseThrow();
        anaProfile.setProfilePictureUrl("/media/ana.webp");
        profiles.save(anaProfile);
        String anaFullName = anaProfile.getFullName();
        UUID conversationId = testData.createPrivateConversation(ana, bea);

        MessageDto sent = messageService.processIncomingMessage(conversationId, ana.getId(), "hola");
        messageService.processIncomingMessage(conversationId, bea.getId(), "buenas");

        assertThat(sent.senderAvatarUrl()).isEqualTo("/media/ana.webp");
        assertThat(sent.senderFullName()).isEqualTo(anaFullName);

        List<MessageDto> items = fetch(history(conversationId), bea).items();
        assertThat(items).hasSize(2);
        assertThat(items.get(0).senderAvatarUrl()).isEqualTo("/media/ana.webp");
        assertThat(items.get(0).senderFullName()).isEqualTo(anaFullName);
        // Bea has no picture: null, but her name is there
        assertThat(items.get(1).senderAvatarUrl()).isNull();
        assertThat(items.get(1).senderFullName()).isNotBlank();
    }

    @Test
    void defaultPageIs30AndTheLimitIsCappedAt50() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID conversationId = testData.createPrivateConversation(ana, bea);
        for (int i = 0; i < 120; i++) {
            messageService.processIncomingMessage(conversationId, ana.getId(), "m" + i);
        }

        assertThat(fetch(history(conversationId), ana).items()).hasSize(30);
        MessagePageDto capped = fetch(history(conversationId).param("limit", "1000"), ana);
        assertThat(capped.items()).hasSize(50);
        assertThat(capped.hasMore()).isTrue();
    }

    @Test
    void anEmptyChat_returnsNoItemsAndNoMorePages() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID conversationId = testData.createPrivateConversation(ana, bea);

        MessagePageDto page = fetch(history(conversationId), ana);

        assertThat(page.items()).isEmpty();
        assertThat(page.hasMore()).isFalse();
    }

    @Test
    void nonParticipant_getsTheSame404AsAnUnknownChat() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount outsider = testData.createUser();
        UUID conversationId = testData.createPrivateConversation(ana, bea);

        mockMvc.perform(history(conversationId).with(auth.bearer(outsider))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/conversations/" + conversationId + "/read").with(auth.bearer(outsider)))
                .andExpect(status().isNotFound());
    }

    @Test
    void readingTheHistoryNoLongerMarksAsRead_theReadEndpointDoes() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID conversationId = testData.createPrivateConversation(ana, bea);
        messageService.processIncomingMessage(conversationId, ana.getId(), "hola");

        fetch(history(conversationId), bea);
        assertThat(unreadOf(conversationId, bea)).isEqualTo(1);

        mockMvc.perform(post("/api/conversations/" + conversationId + "/read").with(auth.bearer(bea)))
                .andExpect(status().isNoContent());
        assertThat(unreadOf(conversationId, bea)).isZero();
    }

    @Test
    void after_returnsOnlyNewerMessagesOldestFirst_inPages() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID conversationId = testData.createPrivateConversation(ana, bea);
        String lastSeen = null;
        for (int i = 1; i <= 25; i++) {
            String cursor = messageService.processIncomingMessage(conversationId, ana.getId(), "mensaje " + i).cursor();
            if (i == 5) {
                lastSeen = cursor;
            }
        }

        MessagePageDto first = fetch(history(conversationId).param("after", lastSeen).param("limit", "15"), bea);
        assertThat(first.items()).extracting(MessageDto::content).first().isEqualTo("mensaje 6");
        assertThat(first.items()).hasSize(15);
        assertThat(first.hasMore()).isTrue();
        assertThat(first.nextBefore()).isNull();

        String lastOfFirst = first.items().get(14).cursor();
        MessagePageDto second = fetch(history(conversationId).param("after", lastOfFirst).param("limit", "15"), bea);
        assertThat(second.items()).extracting(MessageDto::content).containsExactly(
                "mensaje 21", "mensaje 22", "mensaje 23", "mensaje 24", "mensaje 25");
        assertThat(second.hasMore()).isFalse();
    }

    @Test
    void groupHistory_marksBlockedByMeOnlyForTheReaderWhoBlockedTheAuthor_neverForTheBlockedSide() throws Exception {
        UserAccount bea = testData.createUser();     // the author
        UserAccount blocker = testData.createUser(); // blocked bea
        UserAccount blocked = testData.createUser(); // bea blocked her
        UserAccount plain = testData.createUser();
        UUID group = testData.createGroup(bea, blocker, blocked, plain);
        String first = messageService.processIncomingMessage(group, plain.getId(), "de plain").cursor();
        mockMvc.perform(post("/api/users/{u}/block", bea.getUsername()).with(auth.bearer(blocker))).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/users/{u}/block", blocked.getUsername()).with(auth.bearer(bea))).andExpect(status().isNoContent());
        // Groups keep working after a block (D-022.6)
        messageService.processIncomingMessage(group, bea.getId(), "de bea");
        messageService.processIncomingMessage(group, blocker.getId(), "de blocker");

        messageService.processIncomingMessage(group, blocked.getId(), "de blocked");

        // Only who blocked sees the author's messages marked (D-022.6)
        assertThat(blockedByMe(fetch(history(group), blocker))).containsExactly("de bea");
        assertThat(blockedByMe(fetch(history(group), bea))).containsExactly("de blocked");
        // The blocked side and third parties see nothing: the block is never revealed (D-022.2)
        assertThat(rawHistory(group, blocked)).doesNotContain("blockedByMe").doesNotContain("fromBlocked");
        assertThat(rawHistory(group, plain)).doesNotContain("blockedByMe").doesNotContain("fromBlocked");
        String toBea = rawHistory(group, bea);
        assertThat(toBea).doesNotContain("fromBlocked");
        assertThat(blockedByMe(fetch(history(group), bea))).doesNotContain("de blocker");
        // The catch-up after a reconnection (T11) marks them the same way
        assertThat(blockedByMe(fetch(history(group).param("after", first), blocker))).containsExactly("de bea");
    }

    @Test
    void privateHistory_isNeverMarked() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        messageService.processIncomingMessage(chat, bea.getId(), "hola");
        mockMvc.perform(post("/api/users/{u}/block", bea.getUsername()).with(auth.bearer(ana))).andExpect(status().isNoContent());

        assertThat(rawHistory(chat, ana)).contains("hola").doesNotContain("blockedByMe").doesNotContain("fromBlocked");
    }

    private static List<String> blockedByMe(MessagePageDto page) {
        return page.items().stream().filter(m -> Boolean.TRUE.equals(m.blockedByMe())).map(MessageDto::content).toList();
    }

    private String rawHistory(UUID conversationId, UserAccount user) throws Exception {
        return mockMvc.perform(history(conversationId).with(auth.bearer(user)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void after_is404ForNonParticipants_andCannotBeCombinedWithBefore() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount outsider = testData.createUser();
        UUID conversationId = testData.createPrivateConversation(ana, bea);

        mockMvc.perform(history(conversationId).param("after", someCursor()).with(auth.bearer(outsider)))
                .andExpect(status().isNotFound());
        mockMvc.perform(history(conversationId).param("after", someCursor())
                .param("before", someCursor()).with(auth.bearer(ana)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidIdsAre400_unknownChatsAre404_neverAServerError() throws Exception {
        UserAccount ana = testData.createUser();

        mockMvc.perform(get("/api/conversations/123/messages").with(auth.bearer(ana))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/conversations/not-a-uuid/messages").with(auth.bearer(ana))).andExpect(status().isBadRequest());
        mockMvc.perform(history(UUID.randomUUID()).with(auth.bearer(ana))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/conversations/123/read").with(auth.bearer(ana))).andExpect(status().isBadRequest());
    }

    @Test
    void manipulatedCursors_areRejectedWith400() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        UUID otherChat = testData.createPrivateConversation(ana, cris);
        messageService.processIncomingMessage(chat, ana.getId(), "hola");
        MessageDto foreign = messageService.processIncomingMessage(otherChat, ana.getId(), "otro chat");
        MessageDto own = messageService.processIncomingMessage(chat, ana.getId(), "propio");
        String chatCursor = OpaqueCursor.encode(OpaqueCursor.CHAT, null, chat);
        String wrongOrder = OpaqueCursor.encode(OpaqueCursor.MESSAGE, own.sentAt().plusSeconds(1), own.id());
        String noOrder = OpaqueCursor.encode(OpaqueCursor.MESSAGE, null, own.id());
        String padded = own.cursor() + "=";

        // Numeric, malformed, a raw public id, a made-up cursor, a real message of ANOTHER chat (well formed and
        // with the right order), a chat cursor, a tampered order, no order, non-canonical: none can move the cursor
        for (String cursor : List.of("5", "abc", own.id().toString(), someCursor(), foreign.cursor(), chatCursor,
                wrongOrder, noOrder, padded, own.cursor().substring(1))) {
            mockMvc.perform(history(chat).param("before", cursor).with(auth.bearer(ana))).andExpect(status().isBadRequest());
            mockMvc.perform(history(chat).param("after", cursor).with(auth.bearer(ana))).andExpect(status().isBadRequest());
        }
    }

    private static String someCursor() {
        return OpaqueCursor.encode(OpaqueCursor.MESSAGE, java.time.LocalDateTime.now(), UUID.randomUUID());
    }

    private static MockHttpServletRequestBuilder history(UUID conversationId) {
        return get("/api/conversations/" + conversationId + "/messages");
    }

    private MessagePageDto fetch(MockHttpServletRequestBuilder request, UserAccount user) throws Exception {
        String body = mockMvc.perform(request.with(auth.bearer(user)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(body, MessagePageDto.class);
    }

    private int unreadOf(UUID conversationId, UserAccount user) {
        Long internalId = conversationRepository.findIdByPublicId(conversationId).orElseThrow();
        return transactionTemplate.execute(status -> participantRepository
                .findByConversationIdAndUserUsername(internalId, user.getUsername())
                .orElseThrow()
                .getUnreadCount());
    }
}
