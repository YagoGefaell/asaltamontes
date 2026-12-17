package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-187 / BUG-188: usernames are unique ignoring case, so the private chat lookup ignores it too. */
class PrivateChatUsernameCaseIT extends AbstractIntegrationTest {

    @Autowired private MessageService messageService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void openingTheChatWithOtherCapitalization_returnsTheSameChat() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount maria = testData.createUser("Maria" + UUID.randomUUID().toString().substring(0, 8));
        UUID chat = openChat(ana, maria.getUsername());

        assertThat(openChat(ana, maria.getUsername().toLowerCase(Locale.ROOT))).isEqualTo(chat);
        assertThat(openChat(ana, maria.getUsername().toUpperCase(Locale.ROOT))).isEqualTo(chat);
        mockMvc.perform(get("/api/conversations/private/{u}", maria.getUsername().toLowerCase(Locale.ROOT))
                        .with(auth.bearer(ana)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(chat.toString()));
        assertThat(privateChatsOf(ana)).isEqualTo(1);
    }

    @Test
    void mutedChat_staysMutedWhenOpenedByAUserWithCapitals() throws Exception {
        UserAccount ana = testData.createUser("Ana_" + UUID.randomUUID().toString().substring(0, 8));
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        mockMvc.perform(put("/api/conversations/{id}/mute", chat).with(auth.bearer(ana))).andExpect(status().isOk());

        mockMvc.perform(get("/api/conversations/private/{u}", bea.getUsername()).with(auth.bearer(ana)))
                .andExpect(jsonPath("$.mute.muted").value(true));
        mockMvc.perform(post("/api/conversations/private").with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("username", bea.getUsername()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(chat.toString()))
                .andExpect(jsonPath("$.mute.muted").value(true));
    }

    @Test
    void concurrentOpenings_createASingleChat() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        CountDownLatch start = new CountDownLatch(1);
        Callable<UUID> open = () -> {
            start.await();
            return messageService.createOrGetPrivateConversation(ana.getUsername(), bea.getUsername()).conversationId();
        };
        Callable<UUID> openBack = () -> {
            start.await();
            return messageService.createOrGetPrivateConversation(bea.getUsername(), ana.getUsername()).conversationId();
        };
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<UUID>> futures = List.of(pool.submit(open), pool.submit(open), pool.submit(openBack), pool.submit(openBack));
        start.countDown();
        try {
            UUID first = futures.get(0).get();
            for (Future<UUID> f : futures) {
                assertThat(f.get()).isEqualTo(first);
            }
        } finally {
            pool.shutdown();
        }
        assertThat(privateChatsOf(ana)).isEqualTo(1);
    }

    private UUID openChat(UserAccount from, String to) throws Exception {
        String body = mockMvc.perform(post("/api/conversations/private").with(auth.bearer(from))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("username", to))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(body).get("conversationId").asText());
    }

    private int privateChatsOf(UserAccount user) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM conversation_participants p JOIN conversations c ON c.id = p.conversation_id
                WHERE p.user_id = ? AND c.chat_type = 'INDIVIDUAL'
                """, Integer.class, user.getId());
    }
}
