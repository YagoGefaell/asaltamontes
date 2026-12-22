package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.dto.MessageRequestAcceptedDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageRequestService;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.support.StompTestClient.Connection;
import io.github.yagogefaell.asaltamontes.support.TestDataFactory;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T130a (D-083): a private chat from a stranger reaches her as a request. Chats are opened through the API here: the
 * test data opens them already accepted, as they were before T130.
 */
class MessageRequestsIT extends AbstractIntegrationTest {

    @LocalServerPort
    private int port;
    @Autowired
    private MessageService messageService;
    @Autowired
    private JdbcTemplate jdbc;

    // --- rule 1: who goes straight to the list ---

    @Test
    void aStrangersChat_isARequest_outOfHerListAndCounters_withOneNotice() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();

        JsonNode opened = open(ana, bea);
        assertThat(opened.get("awaitingAcceptance").asBoolean()).isTrue();
        assertThat(opened.get("request").asBoolean()).isFalse();
        UUID chat = UUID.fromString(opened.get("conversationId").asText());
        messageService.processIncomingMessage(chat, ana.getId(), "hola, ¿corremos el sábado?");

        // Hers: in the requests, not in the list, nothing unread
        mockMvc.perform(get("/api/conversations").with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].conversationId", not(hasItem(chat.toString()))))
                .andExpect(jsonPath("$.unreadChats").value(0));
        mockMvc.perform(get("/api/conversations/requests").with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].conversationId").value(chat.toString()))
                .andExpect(jsonPath("$.items[0].username").value(ana.getUsername()))
                .andExpect(jsonPath("$.items[0].lastMessage").exists())
                .andExpect(jsonPath("$.hasMore").value(false));
        assertThat(requestCount(bea)).isEqualTo(1);

        // Whoever sent it: in her list, waiting
        mockMvc.perform(get("/api/conversations").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.items[0].conversationId").value(chat.toString()))
                .andExpect(jsonPath("$.items[0].awaitingAcceptance").value(true));

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(bea, "MESSAGE_REQUEST")).isEqualTo(1));
        assertThat(jdbc.queryForObject("SELECT actor_id FROM notifications WHERE recipient_id = ? AND type = 'MESSAGE_REQUEST'",
                Long.class, bea.getId())).isEqualTo(ana.getId());
    }

    @Test
    void acquaintances_goStraightToHerList_strangersAndOldOrCancelledEventsDoNot() throws Exception {
        UserAccount organizer = testData.createUser();
        UserAccount bea = testData.createUser();

        // She follows whoever writes (only that direction counts)
        UserAccount followed = testData.createUser();
        follow(bea, followed);
        assertThat(isRequest(followed, bea)).isFalse();
        UserAccount follower = testData.createUser();
        follow(follower, bea);
        assertThat(isRequest(follower, bea)).isTrue();

        // Same community
        Community club = testData.createCommunity(organizer);
        UserAccount member = testData.createUser();
        join(club, member);
        join(club, bea);
        assertThat(isRequest(member, bea)).isFalse();

        // Same event that is still on, and a recent past one
        UserAccount runner = testData.createUser();
        UUID event = createEvent(organizer);
        joinEvent(event, runner);
        joinEvent(event, bea);
        assertThat(isRequest(runner, bea)).isFalse();

        UserAccount recent = testData.createUser();
        UUID recentEvent = createEvent(organizer);
        joinEvent(recentEvent, recent);
        joinEvent(recentEvent, bea);
        moveToThePast(recentEvent, 20);
        assertThat(isRequest(recent, bea)).isFalse();

        // An event that ended more than 30 days ago, or a cancelled one, does not count
        UserAccount old = testData.createUser();
        UUID oldEvent = createEvent(organizer);
        joinEvent(oldEvent, old);
        joinEvent(oldEvent, bea);
        moveToThePast(oldEvent, 40);
        assertThat(isRequest(old, bea)).isTrue();

        UserAccount cancelled = testData.createUser();
        UUID cancelledEvent = createEvent(organizer);
        joinEvent(cancelledEvent, cancelled);
        joinEvent(cancelledEvent, bea);
        jdbc.update("UPDATE events SET status = 'CANCELLED', cancelled_at = now() WHERE public_id = ?", cancelledEvent);
        assertThat(isRequest(cancelled, bea)).isTrue();

        // A stranger
        assertThat(isRequest(testData.createUser(), bea)).isTrue();
    }

    @Test
    void theOtherPolicies_doNotChange_aStrangerStillCannotWrite() throws Exception {
        UserAccount ana = testData.createUser();
        for (String policy : new String[] {"FOLLOWING", "MUTUALS", "NOBODY"}) {
            UserAccount bea = testData.createUser();
            setPolicy(bea, policy);
            assertThat(openStatus(ana, bea)).as(policy).isEqualTo(403);
        }
        // With FOLLOWING, whoever she follows gets in, straight to her list
        UserAccount bea = testData.createUser();
        setPolicy(bea, "FOLLOWING");
        follow(bea, ana);
        assertThat(isRequest(ana, bea)).isFalse();
    }

    // --- rules 3 and 5: one message, then accept or answer ---

    @Test
    void whoeverSentIt_sendsOneMessage_untilItIsAccepted() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = request(ana, bea, "hola");

        assertThatThrownBy(() -> messageService.processIncomingMessage(chat, ana.getId(), "¿hola?"))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage(MessageRequestService.AWAITING_ACCEPTANCE);

        mockMvc.perform(post("/api/conversations/{id}/request/accept", chat).with(auth.bearer(bea)))
                .andExpect(status().isNoContent());

        messageService.processIncomingMessage(chat, ana.getId(), "¿quedamos?");
        messageService.processIncomingMessage(chat, ana.getId(), "a las 9");
        assertThat(requestCount(bea)).isZero();
        mockMvc.perform(get("/api/conversations").with(auth.bearer(bea)))
                .andExpect(jsonPath("$.items[0].conversationId").value(chat.toString()))
                .andExpect(jsonPath("$.items[0].unreadCount").value(2));
        mockMvc.perform(get("/api/conversations").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.items[0].awaitingAcceptance").value(false));
        // Accepted once: a second accept has nothing to accept
        mockMvc.perform(post("/api/conversations/{id}/request/accept", chat).with(auth.bearer(bea)))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingHerOwnMessage_doesNotGiveTheMessageBack() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        JsonNode opened = open(ana, bea);
        UUID chat = UUID.fromString(opened.get("conversationId").asText());
        MessageDto sent = messageService.processIncomingMessage(chat, ana.getId(), "hola");

        mockMvc.perform(delete("/api/conversations/{c}/messages/{m}", chat, sent.id()).with(auth.bearer(ana)))
                .andExpect(status().isNoContent());

        assertThat(refusal(chat, ana)).isEqualTo(MessageRequestService.AWAITING_ACCEPTANCE);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(bea, "MESSAGE_REQUEST")).isEqualTo(1));
    }

    @Test
    void answeringTheRequest_acceptsIt() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = request(ana, bea, "hola");

        messageService.processIncomingMessage(chat, bea.getId(), "¡hola!");

        assertThat(requestCount(bea)).isZero();
        messageService.processIncomingMessage(chat, ana.getId(), "genial");
        mockMvc.perform(get("/api/conversations").with(auth.bearer(bea)))
                .andExpect(jsonPath("$.items[0].conversationId").value(chat.toString()));
    }

    @Test
    void onlyTheRecipient_decides() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        UUID chat = request(ana, bea, "hola");

        // Whoever sent it, a stranger to the chat, an unknown id: all the same 404
        mockMvc.perform(post("/api/conversations/{id}/request/accept", chat).with(auth.bearer(ana))).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/conversations/{id}/request", chat).with(auth.bearer(ana))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/conversations/{id}/request/accept", chat).with(auth.bearer(cris))).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/conversations/{id}/request", chat).with(auth.bearer(cris))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/conversations/{id}/request/accept", UUID.randomUUID()).with(auth.bearer(bea)))
                .andExpect(status().isNotFound());
        // A group is never a request
        UUID group = testData.createGroup(bea, cris);
        mockMvc.perform(post("/api/conversations/{id}/request/accept", group).with(auth.bearer(cris))).andExpect(status().isNotFound());
        assertThat(requestCount(bea)).isEqualTo(1);
    }

    // --- rule 6: delete, silently, 30 days ---

    @Test
    void deleting_isSilent_andWhoeverSentItCannotWriteFor30Days() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = request(ana, bea, "hola");
        String whilePending = refusal(chat, ana);

        mockMvc.perform(delete("/api/conversations/{id}/request", chat).with(auth.bearer(bea))).andExpect(status().isNoContent());
        // Idempotent
        mockMvc.perform(delete("/api/conversations/{id}/request", chat).with(auth.bearer(bea))).andExpect(status().isNoContent());

        assertThat(requestCount(bea)).isZero();
        mockMvc.perform(get("/api/conversations/requests").with(auth.bearer(bea))).andExpect(jsonPath("$.items.length()").value(0));
        mockMvc.perform(get("/api/conversations").with(auth.bearer(bea)))
                .andExpect(jsonPath("$.items[*].conversationId", not(hasItem(chat.toString()))));

        // Whoever sent it sees exactly what she saw while it was pending: same chat, same refusal
        JsonNode reopened = open(ana, bea);
        assertThat(reopened.get("conversationId").asText()).isEqualTo(chat.toString());
        assertThat(reopened.get("awaitingAcceptance").asBoolean()).isTrue();
        mockMvc.perform(get("/api/conversations").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.items[0].awaitingAcceptance").value(true));
        assertThat(refusal(chat, ana)).isEqualTo(whilePending);

        // 29 days later, still nothing; after 30 she may start again, as a new request with its own notice
        ageDeletion(chat, bea, 29);
        assertThat(refusal(chat, ana)).isEqualTo(whilePending);
        ageDeletion(chat, bea, 31);
        messageService.processIncomingMessage(chat, ana.getId(), "¿y ahora?");
        assertThat(requestCount(bea)).isEqualTo(1);
        assertThat(refusal(chat, ana)).isEqualTo(whilePending);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(notifications(bea, "MESSAGE_REQUEST")).isEqualTo(2));
    }

    @Test
    void blockingFromTheRequest_deletesIt() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        request(ana, bea, "hola");

        mockMvc.perform(post("/api/users/{u}/block", ana.getUsername()).with(auth.bearer(bea))).andExpect(status().isNoContent());
        assertThat(requestCount(bea)).isZero();
        mockMvc.perform(delete("/api/users/{u}/block", ana.getUsername()).with(auth.bearer(bea))).andExpect(status().isNoContent());
        assertThat(requestCount(bea)).isZero();
    }

    // --- rule 4: reading a request ---

    @Test
    void readingARequest_marksNothing_andSaysItIsARequest() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = request(ana, bea, "mira https://example.com");

        mockMvc.perform(get("/api/conversations/{id}/messages", chat).with(auth.bearer(bea)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.request").value(true))
                .andExpect(jsonPath("$.awaitingAcceptance").value(false));
        mockMvc.perform(get("/api/conversations/{id}/messages", chat).with(auth.bearer(ana)))
                .andExpect(jsonPath("$.request").value(false))
                .andExpect(jsonPath("$.awaitingAcceptance").value(true));
        mockMvc.perform(get("/api/conversations/private/{u}", ana.getUsername()).with(auth.bearer(bea)))
                .andExpect(jsonPath("$.request").value(true));
        // Even a read receipt sent by her app leaves it a request
        mockMvc.perform(post("/api/conversations/{id}/read", chat).with(auth.bearer(bea))).andExpect(status().isNoContent());
        assertThat(requestCount(bea)).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT p.unread_count FROM conversation_participants p JOIN conversations c ON c.id = p.conversation_id
                WHERE c.public_id = ? AND p.user_id = ?""", Integer.class, chat, bea.getId())).isZero();
    }

    // --- the list of requests ---

    @Test
    void requests_arePaged_withAnOpaqueCursor() throws Exception {
        UserAccount bea = testData.createUser();
        UUID first = request(testData.createUser(), bea, "uno");
        UUID second = request(testData.createUser(), bea, "dos");
        UUID third = request(testData.createUser(), bea, "tres");
        // An opened chat with nothing in it is no request yet
        open(testData.createUser(), bea);

        JsonNode page = body(mockMvc.perform(get("/api/conversations/requests").param("limit", "2").with(auth.bearer(bea)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(page.get("hasMore").asBoolean()).isTrue();
        assertThat(page.get("items").get(0).get("conversationId").asText()).isEqualTo(third.toString());
        assertThat(page.get("items").get(1).get("conversationId").asText()).isEqualTo(second.toString());
        String next = page.get("nextBefore").asText();
        assertThat(next).doesNotContain(third.toString()).doesNotContain(second.toString());

        mockMvc.perform(get("/api/conversations/requests").param("limit", "2").param("before", next).with(auth.bearer(bea)))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].conversationId").value(first.toString()))
                .andExpect(jsonPath("$.hasMore").value(false));
        assertThat(requestCount(bea)).isEqualTo(3);

        // A cursor that is not hers, or not a cursor at all
        UserAccount cris = testData.createUser();
        mockMvc.perform(get("/api/conversations/requests").param("before", next).with(auth.bearer(cris))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/conversations/requests").param("before", "nope").with(auth.bearer(bea))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/conversations/requests")).andExpect(status().isUnauthorized());
    }

    @Test
    void chatsFromBeforeT130_doNotChange() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        messageService.processIncomingMessage(chat, ana.getId(), "uno");
        messageService.processIncomingMessage(chat, ana.getId(), "dos");
        assertThat(requestCount(bea)).isZero();
        assertThat(open(ana, bea).get("awaitingAcceptance").asBoolean()).isFalse();
    }

    // --- WebSocket ---

    @Test
    void live_aRequestGoesToHerRequestsQueue_andAcceptingTellsWhoeverSentIt() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = UUID.fromString(open(ana, bea).get("conversationId").asText());

        StompTestClient stomp = new StompTestClient(port, objectMapper);
        Connection beaConnection = stomp.connect("Bearer " + auth.loginAs(bea));
        Connection anaConnection = stomp.connect("Bearer " + auth.loginAs(ana));
        try {
            BlockingQueue<MessageDto> inbox = beaConnection.subscribe("/user/queue/messages", MessageDto.class);
            BlockingQueue<MessageDto> requests = beaConnection.subscribe("/user/queue/message-requests", MessageDto.class);
            BlockingQueue<MessageRequestAcceptedDto> accepted =
                    anaConnection.subscribe("/user/queue/request-accepted", MessageRequestAcceptedDto.class);

            messageService.processIncomingMessage(chat, ana.getId(), "hola");
            MessageDto live = requests.poll(5, TimeUnit.SECONDS);
            assertThat(live).isNotNull();
            assertThat(live.conversationId()).isEqualTo(chat);
            assertThat(inbox.poll(500, TimeUnit.MILLISECONDS)).isNull();

            mockMvc.perform(post("/api/conversations/{id}/request/accept", chat).with(auth.bearer(bea)))
                    .andExpect(status().isNoContent());
            MessageRequestAcceptedDto told = accepted.poll(5, TimeUnit.SECONDS);
            assertThat(told).isNotNull();
            assertThat(told.conversationId()).isEqualTo(chat);

            messageService.processIncomingMessage(chat, ana.getId(), "otra");
            assertThat(inbox.poll(5, TimeUnit.SECONDS)).isNotNull();
        } finally {
            beaConnection.disconnect();
            anaConnection.disconnect();
        }
    }

    // --- helpers ---

    private JsonNode open(UserAccount from, UserAccount to) throws Exception {
        return body(mockMvc.perform(post("/api/conversations/private").with(auth.bearer(from))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("username", to.getUsername()))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private int openStatus(UserAccount from, UserAccount to) throws Exception {
        return mockMvc.perform(post("/api/conversations/private").with(auth.bearer(from))
                        .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("username", to.getUsername()))))
                .andReturn().getResponse().getStatus();
    }

    private boolean isRequest(UserAccount from, UserAccount to) throws Exception {
        return open(from, to).get("awaitingAcceptance").asBoolean();
    }

    /** A request of {@code from} to {@code to} with its one message. */
    private UUID request(UserAccount from, UserAccount to, String text) throws Exception {
        JsonNode opened = open(from, to);
        assertThat(opened.get("awaitingAcceptance").asBoolean()).isTrue();
        UUID chat = UUID.fromString(opened.get("conversationId").asText());
        messageService.processIncomingMessage(chat, from.getId(), text);
        return chat;
    }

    private String refusal(UUID chat, UserAccount sender) {
        try {
            messageService.processIncomingMessage(chat, sender.getId(), "¿hola?");
        } catch (ForbiddenException e) {
            return e.getMessage();
        }
        throw new AssertionError("The message should have been refused");
    }

    private long requestCount(UserAccount user) throws Exception {
        return body(mockMvc.perform(get("/api/conversations/requests/count").with(auth.bearer(user)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("count").asLong();
    }

    private void ageDeletion(UUID chat, UserAccount recipient, int days) {
        jdbc.update("""
                UPDATE conversation_participants SET request_at = localtimestamp - make_interval(days => ?)
                WHERE user_id = ? AND conversation_id = (SELECT id FROM conversations WHERE public_id = ?)
                """, days, recipient.getId(), chat);
    }

    private int notifications(UserAccount user, String type) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE recipient_id = ? AND type = ?", Integer.class,
                user.getId(), type);
    }

    private JsonNode body(String json) throws Exception {
        return objectMapper.readTree(json);
    }

    private void follow(UserAccount who, UserAccount target) throws Exception {
        mockMvc.perform(post("/api/users/follow/{u}", target.getUsername()).with(auth.bearer(who))).andExpect(status().isOk());
    }

    private void setPolicy(UserAccount user, String policy) throws Exception {
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("dmPolicy", policy))))
                .andExpect(status().isOk());
    }

    private void join(Community community, UserAccount user) throws Exception {
        mockMvc.perform(post("/api/communities/" + community.getPublicId() + "/join").with(auth.bearer(user)))
                .andExpect(status().isCreated());
    }

    private void joinEvent(UUID event, UserAccount user) throws Exception {
        mockMvc.perform(post("/api/events/" + event + "/join").with(auth.bearer(user))).andExpect(status().isOk());
    }

    private void moveToThePast(UUID event, int daysAgo) {
        jdbc.update("""
                UPDATE events SET starts_at = now() - make_interval(days => ?), ends_at = NULL, duration_min = NULL
                WHERE public_id = ?""", daysAgo, event);
    }

    private UUID createEvent(UserAccount organizer) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", "Rodaje suave");
        body.put("type", "MEETUP");
        body.put("timezone", "Europe/Madrid");
        body.put("startsAt", Instant.now().plus(Duration.ofDays(3)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("publish", true);
        String response = mockMvc.perform(post("/api/events").with(auth.bearer(organizer))
                        .contentType(MediaType.APPLICATION_JSON).content(json(TestDataFactory.publishable(body))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(response).get("id").asText());
    }
}
