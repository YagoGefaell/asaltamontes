package io.github.yagogefaell.asaltamontes.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;

import io.github.yagogefaell.asaltamontes.auth.service.GoogleReauthService;
import io.github.yagogefaell.asaltamontes.auth.service.PasswordCreationService;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.servlet.http.Cookie;

/**
 * T24g: a Google-only account creates a password. Google itself is stubbed by swapping the re-authentication collaborator
 * of the real bean (its own checks are in GoogleReauthServiceTest), so the shared Spring context is reused (BUG-134).
 */
class PasswordCreationIT extends AbstractIntegrationTest {

    private static final String CREATE = "/api/users/me/password";
    private static final String START = "/api/users/me/password/google-reauth";
    private static final String NEW_PASSWORD = "monte-y-rio-2026";
    private static final String GOOD_CODE = "good-code";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordCreationService service;

    private Object target;
    private Object realReauth;

    @BeforeEach
    void stubGoogle() {
        target = AopTestUtils.getUltimateTargetObject(service);
        realReauth = ReflectionTestUtils.getField(target, "googleReauth");
        GoogleReauthService google = mock(GoogleReauthService.class);
        // Only GOOD_CODE, for the account it was given, passes; anything else is the same 403 as the real one
        doThrow(new ForbiddenException("No hemos podido confirmar que seas tú")).when(google).verify(any(), org.mockito.ArgumentMatchers.argThat(code -> !GOOD_CODE.equals(code)));
        ReflectionTestUtils.setField(target, "googleReauth", google);
    }

    @AfterEach
    void restoreGoogle() {
        ReflectionTestUtils.setField(target, "googleReauth", realReauth);
    }

    @Test
    void googleOnly_createsAPassword_logsInWithUsername_keepsThisSession_andClosesTheOthers() throws Exception {
        UserAccount ana = googleOnly();
        Cookie thisSession = sessionOf(ana);
        Cookie otherSession = sessionOf(ana);

        create(ana, thisSession, body(NEW_PASSWORD, NEW_PASSWORD, GOOD_CODE)).andExpect(status().isNoContent());

        login(ana.getUsername(), NEW_PASSWORD).andExpect(status().isOk());
        mockMvc.perform(post("/auth/refresh").cookie(thisSession)).andExpect(status().isOk());
        mockMvc.perform(post("/auth/refresh").cookie(otherSession)).andExpect(status().isUnauthorized());
        assertThat(mail.sentTo(ana.getEmail())).anySatisfy(sent -> assertThat(sent.subject()).contains("ya tiene contraseña"));
        // The password is stored only as a hash
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, ana.getId()))
                .isNotNull().doesNotContain(NEW_PASSWORD);
    }

    @Test
    void creatingAPassword_alsoDropsEveryPushDevice_andAFailedOneKeepsThem() throws Exception {
        UserAccount ana = googleOnly();
        Cookie session = sessionOf(ana);
        pushDevice(ana);
        pushDevice(ana);
        UserAccount other = googleOnly();
        pushDevice(other);

        create(ana, session, body(NEW_PASSWORD, NEW_PASSWORD, "stolen-or-old-code")).andExpect(status().isForbidden());
        assertThat(pushDevices(ana)).isEqualTo(2);

        create(ana, session, body(NEW_PASSWORD, NEW_PASSWORD, GOOD_CODE)).andExpect(status().isNoContent());

        // BUG-202: a phone left logged in by someone else must stop getting her notices too
        assertThat(pushDevices(ana)).isZero();
        assertThat(pushDevices(other)).isEqualTo(1);
    }

    @Test
    void withoutAValidGoogleConfirmation_nothingChanges() throws Exception {
        UserAccount ana = googleOnly();
        Cookie session = sessionOf(ana);

        create(ana, session, body(NEW_PASSWORD, NEW_PASSWORD, "stolen-or-old-code")).andExpect(status().isForbidden());
        create(ana, session, body(NEW_PASSWORD, NEW_PASSWORD, null)).andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, ana.getId())).isNull();
        mockMvc.perform(post("/auth/refresh").cookie(session)).andExpect(status().isOk());
        assertThat(mail.sentTo(ana.getEmail())).isEmpty();
    }

    @Test
    void anAccountWithAPassword_cannotUseIt() throws Exception {
        UserAccount withPassword = testData.createUser();
        String before = jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, withPassword.getId());

        mockMvc.perform(post(START).with(auth.bearer(withPassword))).andExpect(status().isConflict());
        create(withPassword, null, body(NEW_PASSWORD, NEW_PASSWORD, GOOD_CODE)).andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, withPassword.getId())).isEqualTo(before);
    }

    @Test
    void thePasswordFollowsTheRegistrationRules() throws Exception {
        UserAccount ana = googleOnly();

        create(ana, null, body("corta", "corta", GOOD_CODE)).andExpect(status().isBadRequest());
        create(ana, null, body(NEW_PASSWORD, "otra-distinta-1", GOOD_CODE)).andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, ana.getId())).isNull();
    }

    @Test
    void needsASession() throws Exception {
        mockMvc.perform(post(CREATE).contentType(MediaType.APPLICATION_JSON).content(json(body(NEW_PASSWORD, NEW_PASSWORD, GOOD_CODE))))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(START)).andExpect(status().isUnauthorized());
    }

    @Test
    void anotherUsersRefreshCookie_keepsNoneOfHerSessions() throws Exception {
        UserAccount ana = googleOnly();
        Cookie hers = sessionOf(ana);
        Cookie someoneElses = sessionOf(testData.createUser());

        create(ana, someoneElses, body(NEW_PASSWORD, NEW_PASSWORD, GOOD_CODE)).andExpect(status().isNoContent());

        mockMvc.perform(post("/auth/refresh").cookie(hers)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/auth/refresh").cookie(someoneElses)).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- helpers

    private void pushDevice(UserAccount user) {
        jdbc.update("INSERT INTO push_devices (public_id, user_id, channel, token, p256dh, auth, platform, label) "
                + "VALUES (?, ?, 'WEB_PUSH', ?, 'k', 'a', 'WEB', 'test')",
                java.util.UUID.randomUUID(), user.getId(), "https://fcm.googleapis.com/fcm/send/" + java.util.UUID.randomUUID());
    }

    private Integer pushDevices(UserAccount user) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM push_devices WHERE user_id = ?", Integer.class, user.getId());
    }

    private UserAccount googleOnly() {
        UserAccount user = testData.createUser();
        jdbc.update("UPDATE users SET password_hash = NULL, is_verified = true WHERE id = ?", user.getId());
        return user;
    }

    /** A refresh session of the user, opened while she still has the test password, as if she had logged in on a device. */
    private Cookie sessionOf(UserAccount user) throws Exception {
        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, user.getId());
        jdbc.update("UPDATE users SET password_hash = (SELECT password_hash FROM users WHERE id = ?) WHERE id = ?", passwordDonor(), user.getId());
        try {
            String setCookie = login(user.getUsername(), io.github.yagogefaell.asaltamontes.support.TestDataFactory.DEFAULT_PASSWORD)
                    .andExpect(status().isOk()).andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);
            return new Cookie("refreshToken", setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';')));
        } finally {
            jdbc.update("UPDATE users SET password_hash = ? WHERE id = ?", hash, user.getId());
        }
    }

    private Long donor;

    /** Any account with the default test password, to borrow its hash for a moment. */
    private Long passwordDonor() {
        if (donor == null) {
            donor = testData.createUser().getId();
        }
        return donor;
    }

    private Map<String, Object> body(String password, String confirm, String code) {
        Map<String, Object> body = new HashMap<>();
        body.put("password", password);
        body.put("confirmPassword", confirm);
        body.put("googleCode", code);
        return body;
    }

    private ResultActions create(UserAccount user, Cookie session, Map<String, Object> body) throws Exception {
        var request = post(CREATE).with(auth.bearer(user)).contentType(MediaType.APPLICATION_JSON).content(json(body));
        if (session != null) {
            request.cookie(session);
        }
        return mockMvc.perform(request);
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("username", username, "password", password))));
    }
}
