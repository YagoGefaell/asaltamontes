package io.github.yagogefaell.asaltamontes.message.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import io.github.yagogefaell.asaltamontes.message.service.MessageService;
import io.github.yagogefaell.asaltamontes.push.repository.PushDeviceRepository;
import io.github.yagogefaell.asaltamontes.push.service.PendingCounter;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** T55c (D-049): muting a chat. Every query here is about her own chats or one conversation, never a global listing. */
class ChatMuteIT extends AbstractIntegrationTest {

    @Autowired private MessageService messageService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PushDeviceRepository devices;
    @Autowired private PendingCounter pending;

    @Test
    void muted_showsInTheList_leavesTheCountersAndThePush_andComesBackWhenUnmuted() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount eva = testData.createUser();
        UUID quiet = testData.createPrivateConversation(ana, bea);
        UUID loud = testData.createPrivateConversation(ana, eva);
        messageService.processIncomingMessage(quiet, bea.getId(), "hola");
        messageService.processIncomingMessage(loud, eva.getId(), "hola");
        addDevice(ana);

        mockMvc.perform(put("/api/conversations/{id}/mute", quiet).with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"duration\":\"8h\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.muted").value(true))
                .andExpect(jsonPath("$.forever").value(false))
                .andExpect(jsonPath("$.mutedUntil").isNotEmpty());

        mockMvc.perform(get("/api/conversations").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.unreadChats").value(1))
                .andExpect(jsonPath("$.items[?(@.conversationId == '" + quiet + "')].mute.muted").value(true))
                .andExpect(jsonPath("$.items[?(@.conversationId == '" + quiet + "')].unreadCount").value(1))
                .andExpect(jsonPath("$.items[?(@.conversationId == '" + loud + "')].mute.muted").value(false));
        // The app icon badge: one unread chat (the other one is muted), no notifications
        assertThat(pending.forUser(ana.getId())).isEqualTo(1);
        // No push to her devices for the muted chat; the other chat still pushes
        assertThat(devices.findEligibleByConversation(quiet, bea.getId(), 10)).noneMatch(d -> d.getUserId().equals(ana.getId()));
        assertThat(devices.findEligibleByConversation(loud, eva.getId(), 10)).anyMatch(d -> d.getUserId().equals(ana.getId()));

        mockMvc.perform(delete("/api/conversations/{id}/mute", quiet).with(auth.bearer(ana))).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/conversations").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.unreadChats").value(2))
                .andExpect(jsonPath("$.items[?(@.conversationId == '" + quiet + "')].mute.muted").value(false));
        assertThat(devices.findEligibleByConversation(quiet, bea.getId(), 10)).anyMatch(d -> d.getUserId().equals(ana.getId()));
    }

    @Test
    void forever_hasNoEndDate_andAnExpiredMuteCountsAsNotMuted() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);
        messageService.processIncomingMessage(chat, bea.getId(), "hola");

        mockMvc.perform(put("/api/conversations/{id}/mute", chat).with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"duration\":\"forever\"}"))
                .andExpect(jsonPath("$.muted").value(true))
                .andExpect(jsonPath("$.forever").value(true))
                .andExpect(jsonPath("$.mutedUntil").doesNotExist());
        mockMvc.perform(put("/api/conversations/{id}/mute", chat).with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"duration\":\"1w\"}"))
                .andExpect(jsonPath("$.forever").value(false));

        // A week went by (stored in UTC, as Hibernate writes it)
        jdbc.update("UPDATE conversation_participants SET muted_until = (now() AT TIME ZONE 'UTC') - interval '1 minute' WHERE user_id = ?",
                ana.getId());
        mockMvc.perform(get("/api/conversations").with(auth.bearer(ana)))
                .andExpect(jsonPath("$.unreadChats").value(1))
                .andExpect(jsonPath("$.items[0].mute.muted").value(false));
        // The mute of one member is hers only
        mockMvc.perform(get("/api/conversations").with(auth.bearer(bea)))
                .andExpect(jsonPath("$.items[0].mute.muted").value(false));
    }

    @Test
    void onlyAMemberCanMute_andTheDurationMustBeOneOfTheThree() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UserAccount stranger = testData.createUser();
        UUID chat = testData.createPrivateConversation(ana, bea);

        mockMvc.perform(put("/api/conversations/{id}/mute", chat).with(auth.bearer(stranger))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"duration\":\"8h\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/conversations/{id}/mute", chat).with(auth.bearer(stranger)))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/conversations/{id}/mute", UUID.randomUUID()).with(auth.bearer(ana))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"duration\":\"8h\"}"))
                .andExpect(status().isNotFound());
        for (String body : new String[] {"{\"duration\":\"3d\"}", "{}", "{\"duration\":null}"}) {
            mockMvc.perform(put("/api/conversations/{id}/mute", chat).with(auth.bearer(ana))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM conversation_participants WHERE muted_until IS NOT NULL AND user_id IN (?, ?)",
                Integer.class, ana.getId(), stranger.getId())).isZero();
    }

    private void addDevice(UserAccount user) {
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, token, p256dh, auth, platform) VALUES (?, ?, 'WEB_PUSH', ?, 'k', 'a', 'WEB')",
                UUID.randomUUID(), user.getId(), "https://push.example/" + UUID.randomUUID());
    }
}
