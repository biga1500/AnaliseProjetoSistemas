package br.edu.unisc.ppa;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

final class Compensation {
    private Compensation() {}

    static BigDecimal round(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal emissions(BigDecimal volume, BigDecimal factor) {
        return round(volume.multiply(factor));
    }

    static BigDecimal suggestedValue(BigDecimal volume, BigDecimal factor, BigDecimal price) {
        return round(volume.multiply(factor).multiply(price));
    }

    static boolean inTime(Instant paidAt, Instant expiresAt) {
        return !paidAt.isAfter(expiresAt);
    }
}
