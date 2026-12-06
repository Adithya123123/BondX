package com.bondx.engine;

import com.bondx.util.BigDecimalMath;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.MathContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BigDecimalMathTest {

    private static final MathContext MC = BigDecimalMath.INTERNAL_MC;

    @Test
    void integerPowerMatchesExactValues() {
        assertEquals(0, new BigDecimal("1.1025").compareTo(
                BigDecimalMath.pow(new BigDecimal("1.05"), BigDecimal.valueOf(2), MC)));
        assertEquals(0, BigDecimal.ONE.compareTo(
                BigDecimalMath.pow(new BigDecimal("1.0725"), BigDecimal.ZERO, MC)));
        BigDecimal inv = BigDecimalMath.pow(new BigDecimal("2"), BigDecimal.valueOf(-3), MC);
        assertEquals(0, new BigDecimal("0.125").compareTo(inv.stripTrailingZeros()));
    }

    @Test
    void fractionalPowerMatchesKnownRootsAndLnExp() {
        // 4^0.5 == 2
        BigDecimal sqrt4 = BigDecimalMath.pow(new BigDecimal("4"), new BigDecimal("0.5"), MC);
        assertTrue(sqrt4.subtract(BigDecimal.valueOf(2)).abs().compareTo(new BigDecimal("1E-30")) < 0);

        // Independent closed-form verification via Java BigDecimal.sqrt: 1.04^2.5 = 1.04^2 * sqrt(1.04)
        BigDecimal expected = new BigDecimal("1.0816").multiply(new BigDecimal("1.04").sqrt(MC), MC);
        BigDecimal actual = BigDecimalMath.pow(new BigDecimal("1.04"), new BigDecimal("2.5"), MC);
        assertTrue(actual.subtract(expected).abs().compareTo(new BigDecimal("1E-28")) < 0);

        // Verify (1.04^2.5)^2 == 1.04^5
        BigDecimal squared = actual.multiply(actual, MC);
        BigDecimal exactFifth = new BigDecimal("1.04").pow(5, MC);
        assertTrue(squared.subtract(exactFifth).abs().compareTo(new BigDecimal("1E-28")) < 0);

        // exp(ln(3.75)) == 3.75
        BigDecimal roundTrip = BigDecimalMath.exp(BigDecimalMath.ln(new BigDecimal("3.75")));
        assertTrue(roundTrip.subtract(new BigDecimal("3.75")).abs().compareTo(new BigDecimal("1E-32")) < 0);
    }
}
