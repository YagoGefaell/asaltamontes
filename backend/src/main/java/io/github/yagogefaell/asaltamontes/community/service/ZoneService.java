package io.github.yagogefaell.asaltamontes.community.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.community.domain.Community;
import io.github.yagogefaell.asaltamontes.community.domain.Zone;
import io.github.yagogefaell.asaltamontes.community.dto.AdminZoneDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;
import io.github.yagogefaell.asaltamontes.community.dto.PlaceInputDto;
import io.github.yagogefaell.asaltamontes.community.dto.ZoneInputDto;
import io.github.yagogefaell.asaltamontes.community.repository.CommunityRepository;
import io.github.yagogefaell.asaltamontes.community.repository.ZoneRepository;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;

/**
 * The place and the zone of the communities (T82, D-081). Every community has a town (its place); the zone is never
 * picked: it is the nearest active zone whose radius holds the town, set here and set again for every community with
 * a place whenever a zone is created or edited. The administration keeps the list of zones. While creating one, the
 * communities near the town are offered (D-064.3).
 */
@Service
public class ZoneService {

    /** The list is short and curated; this only bounds it. */
    private static final int MAX_ZONES = 200;
    /** Communities offered while creating one. */
    private static final int NEAR_LIMIT = 5;
    private static final int NAME_MAX = 80;
    private static final double KM_PER_DEGREE = 111.32;
    private static final MessageKey ZONE_NOT_FOUND = MessageKey.of("zone.notFound");

    private final ZoneRepository zones;
    private final CommunityRepository communities;
    private final double nearbyKm;

    public ZoneService(ZoneRepository zones, CommunityRepository communities,
                       @Value("${asaltamontes.community.nearby-km:20}") double nearbyKm) {
        this.zones = zones;
        this.communities = communities;
        this.nearbyKm = nearbyKm;
    }

    // ---- Everyone ----

    /**
     * D-081: the communities near a town, before creating one there: those in its zone or within the configured
     * distance, the verified ones first.
     */
    @Transactional(readOnly = true)
    public List<CommunitySearchDto> near(Double latitude, Double longitude, UserAccount user) {
        if (latitude == null || longitude == null || !Double.isFinite(latitude) || !Double.isFinite(longitude)
                || Math.abs(latitude) > 90 || Math.abs(longitude) > 180) {
            throw new BadRequestException(MessageKey.of("zone.place.invalid"));
        }
        double lat = round(latitude);
        double lng = round(longitude);
        Long zoneId = zones.zoneAt(lat, lng).orElse(-1L);
        double dLat = nearbyKm / KM_PER_DEGREE;
        // Near the poles the box in longitude covers everything; the haversine still decides
        double cos = Math.max(Math.cos(Math.toRadians(lat)), 0.01);
        double dLng = Math.min(nearbyKm / (KM_PER_DEGREE * cos), 180);
        return communities.findNear(zoneId, lat, lng, nearbyKm, lat - dLat, lat + dLat, lng - dLng, lng + dLng,
                user.getId(), Limit.of(NEAR_LIMIT));
    }

    /**
     * D-081: sets the place of {@code community} (town, province, country and the centre of the town) and the zone it
     * falls in. The centre keeps 2 decimals (about 1 km, as her own zone, V48): enough for a town, and whatever a client
     * sends is never a precise position here.
     */
    public void applyPlace(Community community, PlaceInputDto place) {
        if (place == null || place.latitude() == null || place.longitude() == null || place.country() == null) {
            throw new BadRequestException(MessageKey.of("validation.community.place.required"));
        }
        double lat = place.latitude();
        double lng = place.longitude();
        if (!Double.isFinite(lat) || !Double.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) {
            throw new BadRequestException(MessageKey.of("zone.place.invalid"));
        }
        String country = place.country().strip().toUpperCase(Locale.ROOT);
        if (!country.matches("[A-Z]{2}")) {
            throw new BadRequestException(MessageKey.of("validation.country.invalid"));
        }
        String town = normalizedName(place.name(), MessageKey.of("validation.community.place.required"), MessageKey.of("validation.place.name.size"));
        String province = clean(place.province());
        if (province != null && province.isBlank()) {
            province = null;
        }
        if (province != null && province.length() > NAME_MAX) {
            throw new BadRequestException(MessageKey.of("validation.place.province.size"));
        }
        community.setCity(town);
        community.setProvince(province);
        community.setCountry(country);
        community.setLatitude(round(lat));
        community.setLongitude(round(lng));
        community.setZoneId(zones.zoneAt(community.getLatitude(), community.getLongitude()).orElse(null));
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
        return save(zone);
    }

    /** Every field but the slug, which stays; the communities with a place are placed again. */
    @Transactional
    public AdminZoneDto update(UserAccount actor, UUID id, ZoneInputDto input) {
        requireAdmin(actor);
        Zone zone = zones.findByPublicId(id).orElseThrow(() -> new NotFoundException(ZONE_NOT_FOUND));
        apply(zone, input, zone.getId());
        return save(zone);
    }

    /** Only a zone no community points at; one in use is deactivated instead. */
    @Transactional
    public void delete(UserAccount actor, UUID id) {
        requireAdmin(actor);
        Zone zone = zones.findByPublicId(id).orElseThrow(() -> new NotFoundException(ZONE_NOT_FOUND));
        if (zones.isInUse(zone.getId())) {
            throw new ConflictException(MessageKey.of("zone.delete.hasCommunities"));
        }
        try {
            zones.delete(zone);
            zones.flush();
        } catch (DataIntegrityViolationException e) {
            // A community fell in it meanwhile (the FK is the last word)
            throw new ConflictException(MessageKey.of("zone.delete.hasCommunities"));
        }
    }

    // ---- Internals ----

    private void apply(Zone zone, ZoneInputDto input, Long selfId) {
        String name = normalizedName(input.name(), MessageKey.of("validation.zone.name.required"),
                MessageKey.of("validation.name.size80"));
        if (zones.existsNameExcept(name, selfId)) {
            throw new ConflictException(MessageKey.of("zone.name.taken"));
        }
        zone.setName(name);
        zone.setCenterLat(input.centerLat());
        zone.setCenterLng(input.centerLng());
        zone.setRadiusKm(input.radiusKm());
        zone.setCountry(input.country().strip().toUpperCase(Locale.ROOT));
        zone.setActive(input.active() == null || input.active());
    }

    private AdminZoneDto save(Zone zone) {
        try {
            zones.saveAndFlush(zone);
        } catch (DataIntegrityViolationException e) {
            // Two admins with the same name at once: the unique index decides
            throw new ConflictException(MessageKey.of("zone.name.taken"));
        }
        // D-081: centre, radius or activity may have changed which communities fall in it (and in the others)
        zones.reassignCommunities();
        long count = zones.countLiveCommunities(zone.getId());
        return new AdminZoneDto(zone.getPublicId(), zone.getSlug(), zone.getName(), zone.getCenterLat(), zone.getCenterLng(),
                zone.getRadiusKm(), zone.getCountry(), zone.isActive(), count, !zones.isInUse(zone.getId()));
    }

    /** 2 decimals, about 1 km. */
    private static double round(double degrees) {
        return Math.round(degrees * 100) / 100.0;
    }

    /**
     * The name as it is stored, checked again after normalizing: dropping invisible characters can leave it blank and
     * NFKC can make it longer than the bean validation saw.
     */
    private static String normalizedName(String raw, MessageKey blankMessage, MessageKey tooLongMessage) {
        String name = clean(raw);
        if (name == null || name.isBlank()) {
            throw new BadRequestException(blankMessage);
        }
        if (name.length() > NAME_MAX) {
            throw new BadRequestException(tooLongMessage);
        }
        return name;
    }

    /** Normalized as the names of communities, and without control characters (PostgreSQL refuses a NUL). */
    private static String clean(String raw) {
        String name = SlugGenerator.normalizeName(raw);
        return name == null ? null : name.replaceAll("\\p{Cc}", "").strip();
    }

    private static void requireAdmin(UserAccount actor) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException(MessageKey.of("error.forbiddenShort"));
        }
    }
}
