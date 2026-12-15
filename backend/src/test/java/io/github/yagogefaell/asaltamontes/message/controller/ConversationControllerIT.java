package io.github.yagogefaell.asaltamontes.message.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import io.github.yagogefaell.asaltamontes.message.service.MessageService;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

class ConversationControllerIT extends AbstractIntegrationTest {

    @Autowired
    private MessageService messageService;

    @Test
    void getMyConversations_listsOnlyConversationsWhereUserParticipates() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount outsider = testData.createUser();
        UUID conversationId = testData.createPrivateConversation(ana, bea);
        messageService.processIncomingMessage(conversationId, ana.getId(), "hola");

        mockMvc.perform(get("/api/conversations").with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].conversationId").value(hasItem(conversationId.toString())));

        mockMvc.perform(get("/api/conversations").with(auth.bearer(outsider)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].conversationId").value(not(hasItem(conversationId.toString()))));
    }
}
