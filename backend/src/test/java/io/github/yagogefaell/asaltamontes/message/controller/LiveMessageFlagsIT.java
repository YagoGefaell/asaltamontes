package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.support.StompTestClient.Connection;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T55b: the live copy of a group message says, per recipient, whether she has a block either way with the author or
 * muted the chat, so her app shows no banner. Everyone still gets the message (D-022.6).
 */
class LiveMessageFlagsIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private MessageService messageService;

    private StompTestClient stomp;

    @BeforeEach
    void setUp() {
        stomp = new StompTestClient(port, objectMapper);
    }

    @Test
    void blockEitherWayAndMute_markOnlyTheCopiesOfThoseRecipients() throws Exception {
        UserAccount bea = testData.createUser();     // the author
        UserAccount blocker = testData.createUser(); // blocked bea
        UserAccount blocked = testData.createUser(); // bea blocked her
        UserAccount quiet = testData.createUser();   // muted the chat
        UserAccount plain = testData.createUser();
        UUID group = testData.createGroup(bea, blocker, blocked, quiet, plain);
        mockMvc.perform(post("/api/users/{u}/block", bea.getUsername()).with(auth.bearer(blocker))).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/users/{u}/block", blocked.getUsername()).with(auth.bearer(bea))).andExpect(status().isNoContent());
        mockMvc.perform(put("/api/conversations/{id}/mute", group).with(auth.bearer(quiet))).andExpect(status().isOk());

        Connection[] connections = new Connection[4];
        BlockingQueue<MessageDto> blockerQueue = listen(connections, 0, blocker);
        BlockingQueue<MessageDto> blockedQueue = listen(connections, 1, blocked);
        BlockingQueue<MessageDto> quietQueue = listen(connections, 2, quiet);
        BlockingQueue<MessageDto> plainQueue = listen(connections, 3, plain);
        try {
            messageService.processIncomingMessage(group, bea.getId(), "hola");

            MessageDto toBlocker = blockerQueue.poll(5, TimeUnit.SECONDS);
            MessageDto toBlocked = blockedQueue.poll(5, TimeUnit.SECONDS);
            MessageDto toQuiet = quietQueue.poll(5, TimeUnit.SECONDS);
            MessageDto toPlain = plainQueue.poll(5, TimeUnit.SECONDS);
            assertThat(toBlocker).isNotNull();
            assertThat(toBlocker.fromBlocked()).isTrue();
            assertThat(toBlocked.fromBlocked()).isTrue();
            // BUG-148: only who blocked the author folds it; the blocked side is never told (D-022.2)
            assertThat(toBlocker.blockedByMe()).isTrue();
            assertThat(toBlocked.blockedByMe()).isNull();
            assertThat(toQuiet.blockedByMe()).isNull();
            assertThat(toPlain.blockedByMe()).isNull();
            assertThat(toQuiet.fromBlocked()).isNull();
            assertThat(toQuiet.mutedForMe()).isTrue();
            assertThat(toPlain.fromBlocked()).isNull();
            assertThat(toPlain.mutedForMe()).isNull();
            assertThat(toPlain.content()).isEqualTo("hola");
        } finally {
            for (Connection connection : connections) {
                if (connection != null) {
                    connection.disconnect();
                }
            }
        }
    }

    private BlockingQueue<MessageDto> listen(Connection[] connections, int i, UserAccount user) throws Exception {
        connections[i] = stomp.connect("Bearer " + auth.loginAs(user));
        return connections[i].subscribe("/user/queue/messages", MessageDto.class);
    }
}
