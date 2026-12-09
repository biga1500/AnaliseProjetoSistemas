package br.edu.unisc.ppa;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CompensationTest {
    @Test
    void roundsEachResultAfterMultiplication() {
        BigDecimal volume = new BigDecimal("10.333");
        BigDecimal factor = new BigDecimal("2.3");
        assertEquals(new BigDecimal("23.77"), Compensation.emissions(volume, factor));
        assertEquals(new BigDecimal("11.88"), Compensation.suggestedValue(volume, factor, new BigDecimal("0.50")));
    }

    @Test
    void includesTheLastValidInstant() {
        Instant start = Instant.parse("2026-12-09T12:00:00Z");
        Instant expires = start.plusSeconds(900);
        assertTrue(Compensation.inTime(start.plusSeconds(899), expires));
        assertTrue(Compensation.inTime(expires, expires));
        assertFalse(Compensation.inTime(start.plusSeconds(901), expires));
    }
}
