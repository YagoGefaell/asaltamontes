package io.github.yagogefaell.asaltamontes.message.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-100: deleting messages at the same time must never leave a deleted message as the chat list preview. */
class LastMessagePreviewRaceIT extends AbstractIntegrationTest {

    private static final int ROUNDS = 15;

    @Autowired private MessageService messageService;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void twoParticipantsDeletingTheLastTwoMessagesAtOnce_neverLeaveADeletedPreview() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < ROUNDS; round++) {
                UUID group = messageService.createGroupConversation(ana.getUsername(), "Trail " + round, null, null,
                        List.of(bea.getUsername(), cris.getUsername())).conversationId();
                messageService.processIncomingMessage(group, cris.getId(), "old " + round);
                UUID m1 = messageService.processIncomingMessage(group, ana.getId(), "ana " + round).id();
                UUID m2 = messageService.processIncomingMessage(group, bea.getId(), "bea " + round).id();

                CyclicBarrier barrier = new CyclicBarrier(2);
                Callable<Object> deleteM1 = () -> {
                    barrier.await();
                    messageService.deleteMessage(group, m1, ana.getId());
                    return null;
                };
                Callable<Object> deleteM2 = () -> {
                    barrier.await();
                    messageService.deleteMessage(group, m2, bea.getId());
                    return null;
                };
                for (Future<Object> f : pool.invokeAll(List.of(deleteM1, deleteM2))) {
                    f.get();
                }

                String preview = jdbc.queryForObject(
                        "SELECT last_message FROM conversations WHERE public_id = ?", String.class, group);
                assertThat(preview).as("round %d", round).isEqualTo("old " + round);
            }
        } finally {
            pool.shutdown();
        }
    }
}
