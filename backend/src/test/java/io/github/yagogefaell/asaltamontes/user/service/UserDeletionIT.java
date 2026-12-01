package io.github.yagogefaell.asaltamontes.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;

import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.media.ImageFixtures;
import io.github.yagogefaell.asaltamontes.media.MediaProperties;
import io.github.yagogefaell.asaltamontes.support.AbstractIntegrationTest;
import io.github.yagogefaell.asaltamontes.user.deletion.AccountPurgeService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/** BUG-064: the definitive deletion of an account (T24c purge) removes its uploaded images (rows and files). */
class UserDeletionIT extends AbstractIntegrationTest {

    @Autowired
    private AccountPurgeService purgeService;
    @Autowired
    private MediaProperties properties;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void purge_removesTheMediaRowsAndFiles() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        UUID avatar = upload(ana, "AVATAR");
        UUID unlinked = upload(ana, "GROUP_IMAGE");
        UUID beasAvatar = upload(bea, "AVATAR");
        mockMvc.perform(patch("/api/users/me").with(auth.bearer(ana)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("avatarMediaId", avatar.toString())))).andExpect(status().isOk());
        assertThat(filesExist(avatar)).isTrue();
        assertThat(filesExist(unlinked)).isTrue();

        purge(ana);

        assertThat(count("SELECT count(*) FROM users WHERE id = ? AND deleted_at IS NOT NULL", ana.getId())).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM media WHERE owner_id = ?", ana.getId())).isZero();
        assertThat(filesExist(avatar)).isFalse();
        assertThat(filesExist(unlinked)).isFalse();
        // Other users' pictures are untouched
        assertThat(count("SELECT count(*) FROM media WHERE id = ?", beasAvatar)).isEqualTo(1);
        assertThat(filesExist(beasAvatar)).isTrue();
    }

    @Test
    void purge_detachesTheirMediaFromResourcesThatSurvive() throws Exception {
        UserAccount ana = testData.createUser();
        UserAccount bea = testData.createUser();
        Community community = testData.createCommunity(bea);
        UUID cover = upload(ana, "COMMUNITY_COVER");
        // Cannot happen through the API (ownership check); simulates a reference left by other means
        jdbc.update("UPDATE communities SET cover_media_id = ?, image_url = ? WHERE id = ?", cover,
                "/media/community-cover/" + cover + "/medium.jpg", community.getId());

        purge(ana);

        assertThat(count("SELECT count(*) FROM media WHERE id = ?", cover)).isZero();
        assertThat(jdbc.queryForObject("SELECT cover_media_id FROM communities WHERE id = ?", UUID.class,
                community.getId())).isNull();
        assertThat(jdbc.queryForObject("SELECT image_url FROM communities WHERE id = ?", String.class,
                community.getId())).isNull();
        assertThat(filesExist(cover)).isFalse();
    }

    /** As if she had asked for the deletion and the grace period had passed. */
    private void purge(UserAccount user) {
        jdbc.update("UPDATE users SET deletion_requested_at = now() - interval '15 days' WHERE id = ?", user.getId());
        // BUG-153: the purge skips a row another transaction holds (SKIP LOCKED), e.g. the last-active day written in the
        // background after her own requests; the job tries again later, the test waits for it
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(10)).until(() -> purgeService.purge(user.getId()));
    }

    private long count(String sql, Object arg) {
        return jdbc.queryForObject(sql, Long.class, arg);
    }

    /** Every variant lives in a folder named after the media id, whatever the purpose. */
    private boolean filesExist(UUID media) throws Exception {
        try (var files = Files.walk(Path.of(properties.getDir()))) {
            return files.anyMatch(p -> p.getFileName().toString().equals("medium.jpg")
                    && p.getParent().getFileName().toString().equals(media.toString()));
        }
    }

    private UUID upload(UserAccount user, String purpose) throws Exception {
        String body = mockMvc.perform(multipart("/api/media")
                        .file(new MockMultipartFile("file", "a.jpg", "image/jpeg", ImageFixtures.jpeg(400, 300)))
                        .param("purpose", purpose)
                        .with(auth.bearer(user)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(body).get("id").asText());
    }
}
