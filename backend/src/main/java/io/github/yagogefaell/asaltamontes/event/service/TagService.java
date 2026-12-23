package io.github.yagogefaell.asaltamontes.event.service;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.community.service.SlugGenerator;
import io.github.yagogefaell.asaltamontes.event.domain.Tag;
import io.github.yagogefaell.asaltamontes.event.dto.AdminTagDto;
import io.github.yagogefaell.asaltamontes.event.dto.TagDto;
import io.github.yagogefaell.asaltamontes.event.dto.TagInputDto;
import io.github.yagogefaell.asaltamontes.event.repository.TagRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import lombok.RequiredArgsConstructor;

/** The closed list of event tags (T84, D-066.6): who chooses them, and the panel that keeps the list. */
@Service
@RequiredArgsConstructor
public class TagService {

    /** At most this many per event (D-066.6). */
    public static final int MAX_PER_EVENT = 3;
    /** The list is short and curated; this only bounds it. */
    private static final int MAX_TAGS = 200;
    private static final int NAME_MAX = 40;
    /** Room for a «-2» suffix inside the 40 characters of the column. */
    private static final int SLUG_BASE_MAX = 36;
    private static final int POSITION_STEP = 10;
    private static final MessageKey NOT_FOUND = MessageKey.of("tag.notFound");
    private static final MessageKey TAKEN = MessageKey.of("tag.name.taken");

    private final TagRepository tags;

    // ---- Everyone ----

    /** The ones that can be chosen (and filtered by), in the order of the chips. */
    @Transactional(readOnly = true)
    public List<TagDto> active() {
        return tags.findActive(Limit.of(MAX_TAGS));
    }

    /**
     * The tags of an event from the slugs she chose: at most {@link #MAX_PER_EVENT}, each one of the active list (400
     * otherwise). Repeated slugs count once; null or empty is none.
     */
    @Transactional(readOnly = true)
    public Set<Tag> resolve(Collection<String> slugs) {
        Set<String> wanted = normalized(slugs);
        if (wanted.size() > MAX_PER_EVENT) {
            throw new BadRequestException(MessageKey.of("event.tags.max", String.valueOf(MAX_PER_EVENT)));
        }
        if (wanted.isEmpty()) {
            return new LinkedHashSet<>();
        }
        Map<String, Tag> found = tags.findBySlugIn(wanted).stream()
                .filter(Tag::isActive)
                .collect(Collectors.toMap(Tag::getSlug, Function.identity()));
        Set<Tag> resolved = new LinkedHashSet<>();
        for (String slug : wanted) {
            Tag tag = found.get(slug);
            if (tag == null) {
                throw new BadRequestException(MessageKey.of("event.tag.invalidSlug", slug));
            }
            resolved.add(tag);
        }
        return resolved;
    }

    /**
     * The tags of a new occurrence of a series (T80a) from its template: the ones still active, silently (a tag
     * deactivated after the series was created is dropped, not an error the job could do nothing about).
     */
    @Transactional(readOnly = true)
    public Set<Tag> resolveStillActive(Collection<String> slugs) {
        Set<String> wanted = normalized(slugs);
        if (wanted.isEmpty()) {
            return new LinkedHashSet<>();
        }
        return tags.findBySlugIn(wanted).stream()
                .filter(Tag::isActive)
                .sorted(java.util.Comparator.comparingInt(Tag::getPosition).thenComparing(Tag::getName))
                .limit(MAX_PER_EVENT)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** The slugs as she sent them, trimmed and lower-cased, without blanks or repeats. */
    public static Set<String> normalized(Collection<String> slugs) {
        Set<String> out = new LinkedHashSet<>();
        if (slugs == null) {
            return out;
        }
        for (String slug : slugs) {
            if (slug != null && !slug.isBlank()) {
                out.add(slug.strip().toLowerCase(java.util.Locale.ROOT));
            }
        }
        return out;
    }

    // ---- Admin ----

    @Transactional(readOnly = true)
    public List<AdminTagDto> all(UserAccount actor) {
        requireAdmin(actor);
        return tags.findAllForAdmin(Limit.of(MAX_TAGS));
    }

    @Transactional
    public AdminTagDto create(UserAccount actor, TagInputDto input) {
        requireAdmin(actor);
        if (tags.count() >= MAX_TAGS) {
            throw new ConflictException(MessageKey.of("event.tag.full"));
        }
        Tag tag = new Tag();
        tag.setName(name(input.name(), -1L));
        tag.setPosition(input.position() != null ? input.position() : tags.maxPosition() + POSITION_STEP);
        tag.setActive(input.active() == null || input.active());
        String base = SlugGenerator.slugify(tag.getName());
        if (base.length() > SLUG_BASE_MAX) {
            base = base.substring(0, SLUG_BASE_MAX).replaceAll("-+$", "");
        }
        String slug = base;
        for (int suffix = 2; tags.existsBySlug(slug); suffix++) {
            slug = base + "-" + suffix;
        }
        tag.setSlug(slug);
        return save(tag);
    }

    /** Renamed, reordered or (de)activated; the slug stays, so the events and the links that use it still work. */
    @Transactional
    public AdminTagDto update(UserAccount actor, String slug, TagInputDto input) {
        requireAdmin(actor);
        Tag tag = tags.findBySlug(slug).orElseThrow(() -> new NotFoundException(NOT_FOUND));
        tag.setName(name(input.name(), tag.getId()));
        if (input.position() != null) {
            tag.setPosition(input.position());
        }
        if (input.active() != null) {
            tag.setActive(input.active());
        }
        return save(tag);
    }

    // ---- Internals ----

    private String name(String raw, Long selfId) {
        String name = SlugGenerator.normalizeName(raw);
        name = name == null ? null : name.replaceAll("\\p{Cc}", "").strip();
        if (name == null || name.isBlank()) {
            throw new BadRequestException(MessageKey.of("validation.tag.name.required"));
        }
        if (name.length() > NAME_MAX) {
            throw new BadRequestException(MessageKey.of("validation.name.sizeMax", String.valueOf(NAME_MAX)));
        }
        if (tags.existsNameExcept(name, selfId)) {
            throw new ConflictException(TAKEN);
        }
        return name;
    }

    private AdminTagDto save(Tag tag) {
        try {
            tags.saveAndFlush(tag);
        } catch (DataIntegrityViolationException e) {
            // Two admins with the same name (or slug) at once: the unique indexes decide
            throw new ConflictException(TAKEN);
        }
        return new AdminTagDto(tag.getSlug(), tag.getName(), tag.getPosition(), tag.isActive(), tags.countEvents(tag.getId()));
    }

    private static void requireAdmin(UserAccount actor) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException(MessageKey.of("error.forbiddenShort"));
        }
    }
}
