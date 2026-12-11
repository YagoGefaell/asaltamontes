package io.github.yagogefaell.asaltamontes.community.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.auth.service.VerifiedGuard;
import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.pagination.OpaqueCursor;
import io.github.yagogefaell.asaltamontes.community.domain.Zone;
import io.github.yagogefaell.asaltamontes.community.domain.ZoneRequest;
import io.github.yagogefaell.asaltamontes.community.dto.AdminZoneDto;
import io.github.yagogefaell.asaltamontes.community.dto.AdminZoneRequestDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.community.dto.ZoneDto;
import io.github.yagogefaell.asaltamontes.community.dto.ZoneInputDto;
import io.github.yagogefaell.asaltamontes.community.dto.ZoneRequestInputDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.community.repository.ZoneRepository;
import io.github.yagogefaell.asaltamontes.community.repository.ZoneRequestRepository;
import io.github.yagogefaell.asaltamontes.infrastructure.ratelimit.UserActionLimiter;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import lombok.RequiredArgsConstructor;

/**
 * The zones of the communities (T82, D-064.2): the administration keeps the list, every community picks an active one,
 * and whoever does not find hers asks for it («Mi zona no está»). Before creating a community, the ones already in the
 * zone are offered (D-064.3).
 */
@Service
@RequiredArgsConstructor
public class ZoneService {

    /** The list is short and curated; this only bounds it. */
    private static final int MAX_ZONES = 200;
    /** Communities offered before creating one in the zone. */
    private static final int IN_ZONE_LIMIT = 5;
    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 50;
    private static final int NAME_MAX = 80;
    private static final String ZONE_NOT_FOUND = "Zona no encontrada";

    private final ZoneRepository zones;
    private final ZoneRequestRepository requests;
    private final CommunityRepository communities;
    private final UserActionLimiter limiter;
    private final VerifiedGuard verifiedGuard;

    // ---- Everyone ----

    @Transactional(readOnly = true)
    public List<ZoneDto> active() {
        return zones.findActive(Limit.of(MAX_ZONES));
    }

    /** The active zone named by {@code slug}, for a community that picks it; 400 when missing or not in the list. */
    @Transactional(readOnly = true)
    public Zone requireActive(String slug) {
        if (slug == null || slug.isBlank()) {
            throw new BadRequestException("Elige la zona de la comunidad");
        }
        return zones.findActiveBySlug(slug.strip()).orElseThrow(() -> new BadRequestException("Esa zona no está en la lista"));
    }

    /** D-064.3: the communities already in the zone, the verified ones first. */
    @Transactional(readOnly = true)
    public List<CommunitySearchDto> communitiesIn(String slug, UserAccount user) {
        Zone zone = zones.findActiveBySlug(slug).orElseThrow(() -> new NotFoundException(ZONE_NOT_FOUND));
        return communities.findInZone(zone.getId(), user.getId(), Limit.of(IN_ZONE_LIMIT));
    }

    /** «Mi zona no está»: it lands in the queue of the panel. */
    @Transactional
    public void request(ZoneRequestInputDto input, UserAccount user) {
        limiter.zoneRequest(user.getId());
        verifiedGuard.require(user);
        ZoneRequest request = new ZoneRequest();
        request.setName(normalizedName(input.name(), "Escribe tu zona", "La zona no puede superar los 80 caracteres"));
        request.setRequestedById(user.getId());
        requests.save(request);
    }

    // ---- Admin ----

    @Transactional(readOnly = true)
    public List<AdminZoneDto> all(UserAccount actor) {
        requireAdmin(actor);
        return zones.findAllForAdmin(Limit.of(MAX_ZONES));
    }

    @Transactional
    public AdminZoneDto create(UserAccount actor, ZoneInputDto input) {
        requireAdmin(actor);
        Zone zone = new Zone();
        apply(zone, input, -1L);
        String base = SlugGenerator.slugify(zone.getName());
        String slug = base;
        for (int suffix = 2; zones.existsBySlug(slug); suffix++) {
            slug = base + "-" + suffix;
        }
        zone.setSlug(slug);
        return save(zone, 0);
    }

    /** Every field but the slug, which stays: it is in the links and in what the clients keep. */
    @Transactional
    public AdminZoneDto update(UserAccount actor, UUID id, ZoneInputDto input) {
        requireAdmin(actor);
        Zone zone = zones.findByPublicId(id).orElseThrow(() -> new NotFoundException(ZONE_NOT_FOUND));
        apply(zone, input, zone.getId());
        return save(zone, -1);
    }

    /** Only a zone no community points at; one in use is deactivated instead. */
    @Transactional
    public void delete(UserAccount actor, UUID id) {
        requireAdmin(actor);
        Zone zone = zones.findByPublicId(id).orElseThrow(() -> new NotFoundException(ZONE_NOT_FOUND));
        if (zones.isInUse(zone.getId())) {
            throw new ConflictException("Hay comunidades en esta zona: desactívala en lugar de borrarla");
        }
        try {
            zones.delete(zone);
            zones.flush();
        } catch (DataIntegrityViolationException e) {
            // A community picked it meanwhile (the FK is the last word)
            throw new ConflictException("Hay comunidades en esta zona: desactívala en lugar de borrarla");
        }
    }

    @Transactional(readOnly = true)
    public CursorPageDto<AdminZoneRequestDto> queue(UserAccount actor, String before, Integer limit) {
        requireAdmin(actor);
        int size = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(limit, 1), MAX_LIMIT);
        OpaqueCursor cursor = OpaqueCursor.decode(before, OpaqueCursor.ZONE_REQUEST);
        LocalDateTime at = cursor == null || cursor.order() == null ? LocalDateTime.of(2000, 1, 1, 0, 0) : cursor.order();
        UUID after = cursor == null ? new UUID(0, 0) : cursor.publicId();
        List<AdminZoneRequestDto> rows = requests.pendingQueue(at, after, Limit.of(size + 1));
        boolean more = rows.size() > size;
        List<AdminZoneRequestDto> page = more ? rows.subList(0, size) : rows;
        String next = null;
        if (more) {
            AdminZoneRequestDto last = page.get(page.size() - 1);
            next = OpaqueCursor.encode(OpaqueCursor.ZONE_REQUEST, last.createdAt(), last.id());
        }
        return new CursorPageDto<>(page, next);
    }

    /** Done with it: the zone was added, or it will not be. */
    @Transactional
    public void resolve(UserAccount actor, UUID id) {
        requireAdmin(actor);
        ZoneRequest request = requests.lockByPublicId(id).orElseThrow(() -> new NotFoundException("Petición no encontrada"));
        if (request.getStatus() != ZoneRequest.Status.PENDING) {
            throw new ConflictException("Esta petición ya está resuelta");
        }
        request.setStatus(ZoneRequest.Status.RESOLVED);
        request.setResolvedById(actor.getId());
        request.setResolvedAt(LocalDateTime.now());
        requests.save(request);
    }

    // ---- Internals ----

    private void apply(Zone zone, ZoneInputDto input, Long selfId) {
        String name = normalizedName(input.name(), "El nombre de la zona es obligatorio",
                "El nombre no puede superar los 80 caracteres");
        if (zones.existsNameExcept(name, selfId)) {
            throw new ConflictException("Ya existe una zona con ese nombre");
        }
        zone.setName(name);
        zone.setCenterLat(input.centerLat());
        zone.setCenterLng(input.centerLng());
        zone.setRadiusKm(input.radiusKm());
        zone.setCountry(input.country().strip().toUpperCase(Locale.ROOT));
        zone.setActive(input.active() == null || input.active());
    }

    private AdminZoneDto save(Zone zone, long knownCount) {
        try {
            zones.saveAndFlush(zone);
        } catch (DataIntegrityViolationException e) {
            // Two admins with the same name at once: the unique index decides
            throw new ConflictException("Ya existe una zona con ese nombre");
        }
        long count = knownCount >= 0 ? knownCount : zones.countLiveCommunities(zone.getId());
        return new AdminZoneDto(zone.getPublicId(), zone.getSlug(), zone.getName(), zone.getCenterLat(), zone.getCenterLng(),
                zone.getRadiusKm(), zone.getCountry(), zone.isActive(), count);
    }

    /**
     * The name as it is stored, checked again after normalizing: dropping invisible characters can leave it blank and
     * NFKC can make it longer than the bean validation saw.
     */
    private static String normalizedName(String raw, String blankMessage, String tooLongMessage) {
        String name = SlugGenerator.normalizeName(raw);
        if (name == null || name.isBlank()) {
            throw new BadRequestException(blankMessage);
        }
        if (name.length() > NAME_MAX) {
            throw new BadRequestException(tooLongMessage);
        }
        return name;
    }

    private static void requireAdmin(UserAccount actor) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException("No tienes permiso para esto");
        }
    }
}
