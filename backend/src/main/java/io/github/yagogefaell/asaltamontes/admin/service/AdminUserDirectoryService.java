package io.github.yagogefaell.asaltamontes.admin.service;

import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserDetailDto;
import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserSummaryDto;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/**
 * Users for the administration panel (T46b, D-041). Personal data, so: the list never carries the email, the detail
 * does and each read of it is written to {@code admin_audit_log} in the same transaction (if the entry cannot be
 * written, nothing is returned). The hidden STAFF account and purged accounts are never listed nor readable.
 * Lists are paginated by an opaque cursor, 20 per page, and the page is cut before the per-row counters run.
 */
@Service
@RequiredArgsConstructor
public class AdminUserDirectoryService {

    public static final int PAGE_SIZE = 20;
    public static final Set<String> STATUSES = Set.of("ACTIVE", "SUSPENDED", "PENDING_DELETION");

    private static final String INVALID_CURSOR = "Cursor no válido";
    private static final int MAX_QUERY = 50;
    private static final int MAX_NOTE = 300;
    private static final int MAX_SUSPENSIONS = 20;

    /** Not the STAFF account, not purged. Pending deletion stays visible (it has its own status). */
    private static final String VISIBLE = "u.account_type = 'PERSON' AND u.deleted_at IS NULL";

    private static final String STATUS_SQL = """
            CASE WHEN u.deletion_requested_at IS NOT NULL THEN 'PENDING_DELETION'
                 WHEN u.suspended_permanently OR (u.suspended_until IS NOT NULL AND u.suspended_until > now()) THEN 'SUSPENDED'
                 ELSE 'ACTIVE' END""";

    private static final String AVATAR_SQL = """
            CASE WHEN p.profile_picture_url IS NULL OR p.profile_picture_url = '' THEN NULL
                 WHEN p.avatar_media_id IS NOT NULL THEN regexp_replace(p.profile_picture_url, '/medium\\.jpg$', '/thumb.jpg')
                 ELSE p.profile_picture_url END""";

    private final JdbcTemplate jdbc;
    private final AdminAuditLogRepository auditLog;

    @Transactional(readOnly = true)
    public CursorPageDto<AdminUserSummaryDto> list(String q, String status, String cursor) {
        boolean byStatus = status != null && !status.isBlank();
        if (byStatus && !STATUSES.contains(status)) {
            throw new BadRequestException("Estado no válido");
        }
        Cursor after = decode(cursor);
        String term = q == null ? "" : q.strip();
        if (term.length() > MAX_QUERY) {
            throw new BadRequestException("Búsqueda demasiado larga");
        }
        StringBuilder where = new StringBuilder(VISIBLE);
        List<Object> args = new ArrayList<>();
        if (!term.isEmpty()) {
            String prefix = escapeLike(term.toLowerCase(Locale.ROOT)) + "%";
            where.append(" AND (lower(u.username) LIKE ? ESCAPE '\\' OR lower(p.full_name) LIKE ? ESCAPE '\\')");
            args.add(prefix);
            args.add(prefix);
        }
        if (byStatus) {
            where.append(" AND ").append(STATUS_SQL).append(" = ?");
            args.add(status);
        }
        if (after != null) {
            where.append(" AND (u.created_at, lower(u.username)) < (?, ?)");
            args.add(after.createdAt());
            args.add(after.username());
        }
        args.add(PAGE_SIZE + 1);
        // The page is cut in the inner query: the counters only run for at most 21 rows
        List<AdminUserSummaryDto> rows = jdbc.query("""
                SELECT t.*,
                       (SELECT COUNT(*) FROM community_members m WHERE m.user_account_id = t.id AND m.status <> 'BANNED') AS communities,
                       (SELECT COUNT(*) FROM events e WHERE e.organizer_id = t.id) AS events_organized
                FROM (SELECT u.id, u.username, p.full_name, %s AS avatar, u.role, %s AS status, u.created_at, u.last_active_on
                      FROM users u LEFT JOIN user_profiles p ON p.user_id = u.id
                      WHERE %s
                      ORDER BY u.created_at DESC, lower(u.username) DESC
                      LIMIT ?) t
                ORDER BY t.created_at DESC, lower(t.username) DESC
                """.formatted(AVATAR_SQL, STATUS_SQL, where), (rs, i) -> new AdminUserSummaryDto(
                rs.getString("username"), rs.getString("full_name"), rs.getString("avatar"), rs.getString("role"),
                rs.getString("status"), rs.getTimestamp("created_at").toLocalDateTime(), localDate(rs.getDate("last_active_on")),
                rs.getLong("communities"), rs.getLong("events_organized")), args.toArray());
        boolean more = rows.size() > PAGE_SIZE;
        List<AdminUserSummaryDto> page = more ? rows.subList(0, PAGE_SIZE) : rows;
        String next = more ? encode(page.get(page.size() - 1)) : null;
        return new CursorPageDto<>(page, next);
    }

    /** Detail with the email. The access is audited in this same transaction. */
    @Transactional
    public AdminUserDetailDto detail(UserAccount actor, String username) {
        List<Object[]> found = jdbc.query("""
                SELECT u.id, u.username, p.full_name, %s AS avatar, u.role, %s AS status, u.created_at, u.last_active_on,
                       u.email, u.is_verified, (u.password_hash IS NOT NULL) AS has_password,
                       COALESCE(p.followers_count, 0), COALESCE(p.following_count, 0),
                       (SELECT COUNT(*) FROM community_members m WHERE m.user_account_id = u.id AND m.status <> 'BANNED'),
                       (SELECT COUNT(*) FROM events e WHERE e.organizer_id = u.id),
                       (SELECT COUNT(*) FROM reports r WHERE r.reported_user_id = u.id),
                       (SELECT COUNT(*) FROM reports r WHERE r.reported_user_id = u.id AND r.status = 'OPEN'),
                       (u.verified_at IS NOT NULL)
                FROM users u LEFT JOIN user_profiles p ON p.user_id = u.id
                WHERE lower(u.username) = lower(?) AND %s
                """.formatted(AVATAR_SQL, STATUS_SQL, VISIBLE), (rs, i) -> new Object[] {
                rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
                rs.getTimestamp(7).toLocalDateTime(), localDate(rs.getDate(8)), rs.getString(9), rs.getBoolean(10),
                rs.getBoolean(11), rs.getLong(12), rs.getLong(13), rs.getLong(14), rs.getLong(15), rs.getLong(16), rs.getLong(17), rs.getBoolean(18)},
                username);
        if (found.isEmpty()) {
            throw new NotFoundException("Usuaria no encontrada");
        }
        Object[] r = found.get(0);
        long id = (Long) r[0];

        AdminAuditLog entry = new AdminAuditLog();
        entry.setActorId(actor.getId());
        entry.setAction(AdminAction.ADMIN_VIEW_USER);
        entry.setTargetUserId(id);
        auditLog.save(entry);

        List<AdminUserDetailDto.SuspensionEntry> suspensions = jdbc.query("""
                SELECT action, created_at, note FROM admin_audit_log
                WHERE target_user_id = ? AND action IN ('USER_SUSPENDED', 'USER_UNSUSPENDED')
                ORDER BY created_at DESC, id DESC LIMIT ?
                """, (rs, i) -> new AdminUserDetailDto.SuspensionEntry(rs.getString(1),
                rs.getObject(2, LocalDateTime.class).toInstant(ZoneOffset.UTC), cut(rs.getString(3))), id, MAX_SUSPENSIONS);

        return new AdminUserDetailDto((String) r[1], (String) r[2], (String) r[3], (String) r[4], (String) r[5],
                (LocalDateTime) r[6], (LocalDate) r[7], (Long) r[13], (Long) r[14],
                (String) r[8], (Boolean) r[9], (Boolean) r[17], (Boolean) r[10] ? "PASSWORD" : "GOOGLE", (Long) r[11], (Long) r[12],
                new AdminUserDetailDto.Reports((Long) r[15], (Long) r[16]), suspensions);
    }

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }

    private static String cut(String note) {
        return note == null || note.length() <= MAX_NOTE ? note : note.substring(0, MAX_NOTE);
    }

    /** Makes {@code \}, {@code %} and {@code _} literal in a LIKE pattern declared with ESCAPE '\'. */
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    // ---------------------------------------------------------------- cursor (D-021: opaque, no internal id)

    private record Cursor(LocalDateTime createdAt, String username) {
    }

    /** base64url of {@code u|createdAtMicros|username (lower case)}; anything that is not exactly that is a 400. */
    private static String encode(AdminUserSummaryDto last) {
        LocalDateTime at = last.createdAt().truncatedTo(ChronoUnit.MICROS);
        String raw = "u|" + (at.toEpochSecond(ZoneOffset.UTC) * 1_000_000L + at.getNano() / 1000) + "|"
                + last.username().toLowerCase(Locale.ROOT);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static Cursor decode(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(token), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 3);
            if (parts.length != 3 || !parts[0].equals("u") || parts[2].isEmpty() || parts[2].length() > 50) {
                throw new BadRequestException(INVALID_CURSOR);
            }
            long micros = Long.parseLong(parts[1]);
            LocalDateTime at = LocalDateTime.ofEpochSecond(Math.floorDiv(micros, 1_000_000L),
                    (int) Math.floorMod(micros, 1_000_000L) * 1000, ZoneOffset.UTC);
            if (at.getYear() < 2000 || at.getYear() > 2100) {
                throw new BadRequestException(INVALID_CURSOR);
            }
            // Only the canonical spelling is accepted
            if (!Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8)).equals(token)) {
                throw new BadRequestException(INVALID_CURSOR);
            }
            return new Cursor(at, parts[2]);
        } catch (IllegalArgumentException | DateTimeException e) {
            throw new BadRequestException(INVALID_CURSOR);
        }
    }
}
