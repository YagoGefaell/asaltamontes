package io.github.yagogefaell.asaltamontes.user.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/** Her zone is the centre of a city (T59a, D-052.12): 2 decimals, about 1 km, so it never pins down where she lives. */
public final class HomeZone {

    public static final int DECIMALS = 2;

    private HomeZone() {
    }

    /** Max decimals accepted before rounding; past it setScale would cost CPU for nothing (security review of T59a). */
    static final int MAX_SCALE = 20;

    public static BigDecimal round(BigDecimal coordinate) {
        if (coordinate.scale() > MAX_SCALE || coordinate.scale() < -MAX_SCALE) {
            throw new BadRequestException(MessageKey.of("user.homeZone.invalidCoordinate"));
        }
        return coordinate.setScale(DECIMALS, RoundingMode.HALF_UP);
    }
}
