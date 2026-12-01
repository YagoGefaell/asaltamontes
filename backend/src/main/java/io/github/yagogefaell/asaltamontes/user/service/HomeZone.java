package io.github.yagogefaell.asaltamontes.user.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Her zone is the centre of a city (T59a, D-052.12): 2 decimals, about 1 km, so it never pins down where she lives. */
public final class HomeZone {

    public static final int DECIMALS = 2;

    private HomeZone() {
    }

    public static BigDecimal round(BigDecimal coordinate) {
        return coordinate.setScale(DECIMALS, RoundingMode.HALF_UP);
    }
}
