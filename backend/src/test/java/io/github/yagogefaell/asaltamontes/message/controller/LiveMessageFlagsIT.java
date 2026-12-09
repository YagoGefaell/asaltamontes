package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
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
 * T55b: the live copy of a group message says, per recipient, whether she muted the chat or (BUG-148) blocked the
 * author herself, so her app shows no banner. Everyone still gets the message (D-022.6). BUG-163: the blocked side gets
 * exactly the copy she would get without the block (D-022.2).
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
    void blockAndMute_markOnlyTheCopiesOfTheBlockerAndOfWhoMuted() throws Exception {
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
            // BUG-148: only who blocked the author folds it (and gets no banner)
            assertThat(toBlocker.blockedByMe()).isTrue();
            assertThat(toBlocked.blockedByMe()).isNull();
            assertThat(toQuiet.blockedByMe()).isNull();
            assertThat(toPlain.blockedByMe()).isNull();
            assertThat(toQuiet.mutedForMe()).isTrue();
            assertThat(toBlocker.mutedForMe()).isNull();
            assertThat(toBlocked.mutedForMe()).isNull();
            assertThat(toPlain.mutedForMe()).isNull();
            assertThat(toPlain.content()).isEqualTo("hola");
        } finally {
            disconnect(connections);
        }
    }

    /** BUG-163 (D-022.2): what the blocked side gets, frame by frame, is what she would get without the block. */
    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void theBlockedSide_getsTheSameFrameAsAnyoneElse() throws Exception {
        UserAccount bea = testData.createUser();     // the author, blocked her
        UserAccount blocked = testData.createUser();
        UserAccount plain = testData.createUser();
        UUID group = testData.createGroup(bea, blocked, plain);
        mockMvc.perform(post("/api/users/{u}/block", blocked.getUsername()).with(auth.bearer(bea))).andExpect(status().isNoContent());

        Connection[] connections = new Connection[2];
        try {
            connections[0] = stomp.connect("Bearer " + auth.loginAs(blocked));
            connections[1] = stomp.connect("Bearer " + auth.loginAs(plain));
            BlockingQueue<Map> blockedQueue = connections[0].subscribe("/user/queue/messages", Map.class);
            BlockingQueue<Map> plainQueue = connections[1].subscribe("/user/queue/messages", Map.class);

            messageService.processIncomingMessage(group, bea.getId(), "hola");

            Map<String, Object> toBlocked = blockedQueue.poll(5, TimeUnit.SECONDS);
            Map<String, Object> toPlain = plainQueue.poll(5, TimeUnit.SECONDS);
            assertThat(toPlain).isNotNull().containsEntry("content", "hola");
            assertThat(toBlocked).isEqualTo(toPlain);
        } finally {
            disconnect(connections);
        }
    }

    private static void disconnect(Connection[] connections) {
        for (Connection connection : connections) {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private BlockingQueue<MessageDto> listen(Connection[] connections, int i, UserAccount user) throws Exception {
        connections[i] = stomp.connect("Bearer " + auth.loginAs(user));
        return connections[i].subscribe("/user/queue/messages", MessageDto.class);
    }
}
