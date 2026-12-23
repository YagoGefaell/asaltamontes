package io.github.yagogefaell.asaltamontes.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.message.dto.MessageDto;
import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.push.service.PushDispatcher;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage;
import io.github.yagogefaell.asaltamontes.push.service.PushSender.Result;
import io.github.yagogefaell.asaltamontes.support.StompTestClient;
import io.github.yagogefaell.asaltamontes.support.StompTestClient.Connection;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * T42b: what the dispatcher sends and to whom, with a recording {@code PushSender} instead of a push service. The
 * pushes are asynchronous: a positive is awaited, and a "nobody else got it" is checked after the control recipient of
 * the same dispatch did (the filters run before any send, so by then the decision about the others is made). Each test
 * uses its own users and endpoints, so none looks at what another created.
 */
class PushDispatcherIT extends AbstractIntegrationTest {

    private static final String KEY = "BNcRdreALRFXTkOOUHK1EtK2wtaz5Ry4YfYCA_0QTpQtUbVlUls0VJXg7A8u-Ts1XbjhazAkj7I99e8QcYP7DkM";
    private static final String AUTH = "tBHItJI5svbpez7KI4CCXg";

    @LocalServerPort
    private int port;

    @Autowired private MessageService messageService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PushDispatcher dispatcher;

    private String device(UserAccount user) {
        String endpoint = "https://fcm.googleapis.com/fcm/send/" + UUID.randomUUID();
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, token, p256dh, auth, platform, label) "
                + "VALUES (?, ?, 'WEB_PUSH', ?, ?, ?, 'WEB', 'test')", UUID.randomUUID(), user.getId(), endpoint, KEY, AUTH);
        return endpoint;
    }

    /** What was pushed to a device, apart from the notification of the group that the test created (async, late). */
    private List<PushMessage> messagesOf(String token) {
        return pushes.sentTo(token).stream().filter(p -> p.kind().equals("message")).toList();
    }

    private void awaitMessages(String token, int count) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(messagesOf(token)).hasSize(count));
    }

    private void awaitPush(String token, int count) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(pushes.sentTo(token)).hasSize(count));
    }

    private int deviceRows(String token) {
        return jdbc.queryForObject("SELECT count(*) FROM push_devices WHERE token = ?", Integer.class, token);
    }

    private void block(UserAccount blocker, UserAccount blocked) throws Exception {
        mockMvc.perform(post("/api/users/{u}/block", blocked.getUsername()).with(auth.bearer(blocker))).andExpect(status().isNoContent());
    }

    // ---- chat messages ----

    @Test
    void aPrivateMessage_pushesToTheOtherPerson_withTheNameAndAShortPreview_andNotToTheAuthor() {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        String anaDevice = device(ana);
        String beaDevice = device(bea);

        messageService.processIncomingMessage(chat, ana.getId(), "Hola Bea,\n  ¿salimos el sábado?");

        awaitMessages(beaDevice, 1);
        PushMessage push = messagesOf(beaDevice).get(0);
        assertThat(push.title()).isEqualTo("Test User");
        assertThat(push.body()).isEqualTo("Hola Bea, ¿salimos el sábado?");
        assertThat(push.url()).isEqualTo("/messages?conversation=" + chat);
        assertThat(push.tag()).isEqualTo("chat:" + chat);
        assertThat(push.kind()).isEqualTo("message");
        assertThat(push.badge()).isEqualTo(1);
        assertThat(messagesOf(anaDevice)).isEmpty();
    }

    /** BUG-135: the author goes by her id; a username renamed and taken by someone else before the push changes nothing. */
    @Test
    void theAuthorIsKnownByHerId_evenIfHerOldUsernameNowBelongsToTheRecipient() {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        String anaDevice = device(ana);
        String beaDevice = device(bea);
        String oldName = ana.getUsername();
        jdbc.update("UPDATE users SET username = ? WHERE id = ?", oldName + "x", ana.getId());
        jdbc.update("UPDATE users SET username = ? WHERE id = ?", oldName, bea.getId());

        dispatcher.dispatchChatMessage(new MessageDto(UUID.randomUUID(), chat, oldName, "hola", java.time.LocalDateTime.now(),
                null, "Ana"), ana.getId());

        assertThat(messagesOf(beaDevice)).hasSize(1);
        assertThat(messagesOf(anaDevice)).isEmpty();
    }

    @Test
    void theBadgeIsTheTotalOfPendingItems_unreadChatsPlusUnseenNotifications() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        String beaDevice = device(bea);

        messageService.processIncomingMessage(chat, ana.getId(), "Hola");
        awaitPush(beaDevice, 1);
        mockMvc.perform(post("/api/users/follow/{u}", bea.getUsername()).with(auth.bearer(ana))).andExpect(status().isOk());
        awaitPush(beaDevice, 2);

        assertThat(pushes.sentTo(beaDevice)).extracting(PushMessage::badge).containsExactly(1, 2);
    }

    @Test
    void aGroupMessage_titlesWithTheGroupAndTheAuthor_andLongTextsAreCut() {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createGroup(ana, bea);
        String groupName = jdbc.queryForObject("SELECT group_name FROM conversations WHERE public_id = ?", String.class, chat);
        String beaDevice = device(bea);

        messageService.processIncomingMessage(chat, ana.getId(), "x".repeat(400));

        awaitMessages(beaDevice, 1);
        PushMessage push = messagesOf(beaDevice).get(0);
        assertThat(push.title()).isEqualTo(groupName);
        assertThat(push.body()).startsWith("Test User: xxx").hasSize(120).endsWith("…");
    }

    @Test
    void blocksCutThePushInBothDirections_butNotTheOthersOfTheGroup() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount blockedByAna = testData.createUser();
        UserAccount blockingAna = testData.createUser();
        UserAccount control = testData.createUser();
        UUID chat = testData.createGroup(ana, blockedByAna, blockingAna, control);
        block(ana, blockedByAna);
        block(blockingAna, ana);
        String blockedDevice = device(blockedByAna);
        String blockingDevice = device(blockingAna);
        String controlDevice = device(control);

        messageService.processIncomingMessage(chat, ana.getId(), "hola");

        awaitMessages(controlDevice, 1);
        assertThat(messagesOf(blockedDevice)).isEmpty();
        assertThat(messagesOf(blockingDevice)).isEmpty();
    }

    @Test
    void accountsThatAskedToBeDeletedOrAreSuspended_areNotPushed() {
        UserAccount ana = testData.createUser();
        UserAccount leaving = testData.createUser();
        UserAccount suspended = testData.createUser();
        UserAccount control = testData.createUser();
        UUID chat = testData.createGroup(ana, leaving, suspended, control);
        jdbc.update("UPDATE users SET deletion_requested_at = now() WHERE id = ?", leaving.getId());
        jdbc.update("UPDATE users SET suspended_permanently = true WHERE id = ?", suspended.getId());
        String leavingDevice = device(leaving);
        String suspendedDevice = device(suspended);
        String controlDevice = device(control);

        messageService.processIncomingMessage(chat, ana.getId(), "hola");

        awaitMessages(controlDevice, 1);
        assertThat(messagesOf(leavingDevice)).isEmpty();
        assertThat(messagesOf(suspendedDevice)).isEmpty();
    }

    @Test
    void whenThePushServiceSaysTheDeviceIsGone_itIsDeleted_andOtherFailuresKeepIt() {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        String gone = device(bea);
        String failing = device(bea);
        String fine = device(bea);
        pushes.answer(gone, Result.GONE);
        pushes.answer(failing, Result.FAILED);

        messageService.processIncomingMessage(chat, ana.getId(), "hola");

        awaitMessages(fine, 1);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(deviceRows(gone)).isZero());
        assertThat(deviceRows(failing)).isEqualTo(1);
        assertThat(deviceRows(fine)).isEqualTo(1);
    }

    @Test
    void aSystemMessage_neverPushes() {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount control = testData.createUser();
        String beaDevice = device(bea);
        String controlDevice = device(control);

        // Creating the group writes a SYSTEM message ("ana created the group"); the notification is the only push
        testData.createGroup(ana, bea, control);

        awaitPush(controlDevice, 1);
        awaitPush(beaDevice, 1);
        assertThat(pushes.sentTo(controlDevice)).allMatch(p -> p.kind().equals("notification"));
        assertThat(pushes.sentTo(beaDevice)).allMatch(p -> p.kind().equals("notification"));
    }

    // ---- push settings (T42d) ----

    private void patchPreferences(UserAccount user, String body) throws Exception {
        mockMvc.perform(patch("/api/notifications/preferences").with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
    }

    @Test
    void withChatMessagesSwitchedOff_noMessagePushes_butTheMessageIsStillThereAndNotificationsStillPush() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount off = testData.createUser();
        UserAccount control = testData.createUser();
        patchPreferences(off, "{\"chatMessages\":false}");
        String offDevice = device(off);
        String controlDevice = device(control);

        // The group creation notifies both (ADDED_TO_GROUP): the chat switch does not touch notifications
        UUID chat = testData.createGroup(ana, off, control);
        awaitPush(offDevice, 1);
        assertThat(pushes.sentTo(offDevice)).allMatch(p -> p.kind().equals("notification"));
        mockMvc.perform(get("/api/notifications").with(auth.bearer(off))).andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.items[0].type").value("ADDED_TO_GROUP"));

        messageService.processIncomingMessage(chat, ana.getId(), "hola");

        awaitMessages(controlDevice, 1);
        assertThat(messagesOf(offDevice)).isEmpty();
        // In the app it is still hers
        assertThat(jdbc.queryForObject("SELECT count(*) FROM messages m JOIN conversations c ON c.id = m.conversation_id "
                + "WHERE c.public_id = ? AND m.content = 'hola'", Integer.class, chat)).isOne();
    }

    @Test
    void withThePreviewHidden_thePushNeverCarriesTheText_andOthersKeepTheirs() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount hidden = testData.createUser();
        UserAccount shown = testData.createUser();
        patchPreferences(hidden, "{\"pushPreview\":false}");
        UUID group = testData.createGroup(ana, hidden, shown);
        String hiddenDevice = device(hidden);
        String shownDevice = device(shown);

        messageService.processIncomingMessage(group, ana.getId(), "secreto del sábado");

        awaitMessages(shownDevice, 1);
        awaitMessages(hiddenDevice, 1);
        assertThat(messagesOf(shownDevice).get(0).body()).contains("secreto del sábado");
        PushMessage push = messagesOf(hiddenDevice).get(0);
        assertThat(push.body()).isEqualTo("Test User: Mensaje nuevo");
        assertThat(push.title()).doesNotContain("secreto");
        assertThat(push.url()).isEqualTo("/messages?conversation=" + group);
    }

    @Test
    void withThePreviewHidden_aPrivateChatSaysOnlyThereIsANewMessage() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        patchPreferences(bea, "{\"pushPreview\":false}");
        UUID chat = testData.createPrivateConversation(ana, bea);
        String beaDevice = device(bea);

        messageService.processIncomingMessage(chat, ana.getId(), "algo privado");

        awaitMessages(beaDevice, 1);
        assertThat(messagesOf(beaDevice).get(0).body()).isEqualTo("Mensaje nuevo");
    }

    // ---- notifications of T18 ----

    @Test
    void aNotification_pushesWithItsTextAndRoute_andNotToItsActor() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        String anaDevice = device(ana);
        String beaDevice = device(bea);

        mockMvc.perform(post("/api/users/follow/{u}", bea.getUsername()).with(auth.bearer(ana))).andExpect(status().isOk());

        awaitPush(beaDevice, 1);
        PushMessage push = pushes.sentTo(beaDevice).get(0);
        assertThat(push.title()).isEqualTo("Test User");
        assertThat(push.body()).isEqualTo("ha empezado a seguirte");
        assertThat(push.url()).isEqualTo("/users/" + ana.getUsername());
        assertThat(push.kind()).isEqualTo("notification");
        assertThat(push.type()).isEqualTo("NEW_FOLLOWER");
        assertThat(push.badge()).isEqualTo(1);
        assertThat(pushes.sentTo(anaDevice)).isEmpty();
    }

    @Test
    void aTypeSwitchedOffInThePreferences_doesNotPush_andTheOthersOfTheSameActionDo() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount off = testData.createUser();
        UserAccount on = testData.createUser();
        mockMvc.perform(patch("/api/notifications/preferences").with(auth.bearer(off)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"types\":{\"ADDED_TO_GROUP\":false}}")).andExpect(status().isOk());
        String offDevice = device(off);
        String onDevice = device(on);

        UUID group = testData.createGroup(ana, off, on);

        awaitPush(onDevice, 1);
        PushMessage push = pushes.sentTo(onDevice).get(0);
        assertThat(push.type()).isEqualTo("ADDED_TO_GROUP");
        assertThat(push.url()).isEqualTo("/messages?conversation=" + group);
        assertThat(pushes.sentTo(offDevice)).isEmpty();
    }

    @Test
    void withThePreviewHidden_notificationsDoNotCarryTheGroupName_andOthersKeepIt() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount hidden = testData.createUser();
        UserAccount shown = testData.createUser();
        patchPreferences(hidden, "{\"pushPreview\":false}");
        String hiddenDevice = device(hidden);
        String shownDevice = device(shown);

        UUID group = testData.createGroup(ana, hidden, shown);

        awaitPush(hiddenDevice, 1);
        awaitPush(shownDevice, 1);
        String groupName = jdbc.queryForObject("SELECT group_name FROM conversations WHERE public_id = ?", String.class, group);
        assertThat(pushes.sentTo(shownDevice).get(0).title()).isEqualTo(groupName);
        PushMessage push = pushes.sentTo(hiddenDevice).get(0);
        assertThat(push.title()).isEqualTo("Grupo");
        assertThat(push.body()).isEqualTo("Test User te ha añadido al grupo").doesNotContain(groupName);
        assertThat(push.url()).isEqualTo("/messages?conversation=" + group);
    }

    // ---- sessions ----

    @Test
    void revokingAllTheSessions_dropsThePushDevices() throws Exception {
        UserAccount ana = testData.createUser();
        String first = device(ana);
        String second = device(ana);

        mockMvc.perform(post("/api/users/me/sessions/revoke-all").with(auth.bearer(ana))).andExpect(status().is2xxSuccessful());

        assertThat(deviceRows(first)).isZero();
        assertThat(deviceRows(second)).isZero();
    }

    /** T131c: in the language she saved in Ajustes → Idioma; without one, Spanish. */
    @Test
    void theTextGoesInTheLanguageSavedByEachRecipient() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount cris = testData.createUser();
        jdbc.update("UPDATE user_profiles SET locale = 'en' WHERE user_id = ?", bea.getId());
        String beaDevice = device(bea);
        String crisDevice = device(cris);

        mockMvc.perform(post("/api/users/follow/{u}", bea.getUsername()).with(auth.bearer(ana))).andExpect(status().isOk());
        mockMvc.perform(post("/api/users/follow/{u}", cris.getUsername()).with(auth.bearer(ana))).andExpect(status().isOk());
        awaitPush(beaDevice, 1);
        awaitPush(crisDevice, 1);

        assertThat(pushes.sentTo(beaDevice).get(0).body()).isEqualTo("started following you");
        assertThat(pushes.sentTo(crisDevice).get(0).body()).isEqualTo("ha empezado a seguirte");
    }
}
