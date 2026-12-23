package io.github.yagogefaell.asaltamontes.feedback.service;

import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.feedback.domain.Feedback;
import io.github.yagogefaell.asaltamontes.feedback.domain.FeedbackStatus;
import io.github.yagogefaell.asaltamontes.feedback.dto.AdminFeedbackDto;
import io.github.yagogefaell.asaltamontes.feedback.dto.CreateFeedbackDto;
import io.github.yagogefaell.asaltamontes.feedback.dto.FeedbackReceivedDto;
import io.github.yagogefaell.asaltamontes.feedback.repository.FeedbackRepository;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/**
 * Feedback from the testers (T25d). Only what is needed to act on it is kept: the text, where she was (the path, never
 * the query or the fragment, which may carry tokens) and a truncated User-Agent. No IP. The text is stored and returned
 * as plain text and must never be rendered as HTML.
 */
@Service
@RequiredArgsConstructor
public class FeedbackService {

    private static final java.util.regex.Pattern CONTROL = java.util.regex.Pattern.compile("\\p{Cntrl}");
    private static final java.util.regex.Pattern CONTROL_KEEP_NEWLINES = java.util.regex.Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    static final int MAX_URL = 200;
    static final int MAX_AGENT = 200;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;

    private final FeedbackRepository repository;
    private final UserActionLimiter limiter;

    @Transactional
    public FeedbackReceivedDto create(UserAccount author, CreateFeedbackDto dto, String userAgent) {
        // Every attempt counts, also the ones that end in an error
        limiter.feedbackCreate(author.getId());
        Feedback feedback = new Feedback();
        feedback.setUserId(author.getId());
        feedback.setCategory(dto.category());
        String message = CONTROL_KEEP_NEWLINES.matcher(dto.message()).replaceAll("").strip();
        if (message.isEmpty()) {
            throw new BadRequestException(MessageKey.of("feedback.text.required"));
        }
        feedback.setMessage(message);
        feedback.setPageUrl(pathOnly(dto.pageUrl()));
        feedback.setUserAgent(userAgent == null ? null : truncate(CONTROL.matcher(userAgent).replaceAll(""), MAX_AGENT));
        repository.saveAndFlush(feedback);
        return new FeedbackReceivedDto(feedback.getPublicId());
    }

    @Transactional(readOnly = true)
    public CursorPageDto<AdminFeedbackDto> list(FeedbackStatus status, String before, Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(limit, 1), MAX_LIMIT);
        Set<FeedbackStatus> statuses = status == null ? Set.copyOf(Arrays.asList(FeedbackStatus.values())) : Set.of(status);
        OpaqueCursor cursor = OpaqueCursor.decode(before, OpaqueCursor.FEEDBACK);
        List<AdminFeedbackDto> rows = cursor == null
                ? repository.firstPage(statuses, Limit.of(size + 1))
                : repository.pageBefore(statuses, cursor.order().toInstant(ZoneOffset.UTC), cursor.publicId(), Limit.of(size + 1));
        boolean more = rows.size() > size;
        List<AdminFeedbackDto> page = more ? rows.subList(0, size) : rows;
        String next = null;
        if (more) {
            AdminFeedbackDto last = page.get(page.size() - 1);
            next = OpaqueCursor.encode(OpaqueCursor.FEEDBACK, LocalDateTime.ofInstant(last.createdAt(), ZoneOffset.UTC), last.id());
        }
        return new CursorPageDto<>(page, next);
    }

    @Transactional
    public void markSeen(UUID id) {
        if (repository.markSeen(id) == 0) {
            throw new NotFoundException(MessageKey.of("feedback.notFound"));
        }
    }

    /** "/events/abc?token=x#y" becomes "/events/abc"; anything that is not a path is dropped. */
    static String pathOnly(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            String path = URI.create(raw.strip()).getPath();
            // Decoded: %00, %0a or %2e%2e must not get through
            if (path == null || !path.startsWith("/") || CONTROL.matcher(path).find() || path.contains("..")) {
                return null;
            }
            return truncate(path, MAX_URL);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        String clean = value.strip();
        return clean.length() <= max ? clean : clean.substring(0, max);
    }
}
