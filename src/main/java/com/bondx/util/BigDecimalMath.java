package com.bondx.util;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * Deterministic, high-precision BigDecimal mathematical functions.
 * <p>
 * Standard {@link BigDecimal#pow(int)} only supports integer exponents, whereas fixed-income
 * discounting across fractional coupon periods and irregular stubs requires arbitrary real
 * exponents. This class computes {@code base^exponent = exp(exponent * ln(base))} purely in
 * base-10 {@link BigDecimal} arithmetic at {@link MathContext#DECIMAL128} (34 digits) without
 * falling back to IEEE-754 {@code double} or {@code float}.
 */
public final class BigDecimalMath {

    public static final MathContext INTERNAL_MC = MathContext.DECIMAL128;
    private static final MathContext HIGH_MC = new MathContext(42, RoundingMode.HALF_EVEN);

    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal HALF = new BigDecimal("0.5");
    private static final BigDecimal SQRT_2 = new BigDecimal("1.4142135623730950488016887242096980785697");
    private static final BigDecimal INV_SQRT_2 = BigDecimal.ONE.divide(SQRT_2, HIGH_MC);
    private static final BigDecimal LN_2 = new BigDecimal("0.6931471805599453094172321214581765680755");
    private static final BigDecimal CONVERGENCE_EPS = new BigDecimal("1E-40");

    private BigDecimalMath() {
    }

    /**
     * Computes {@code base^exponent} using exact integer exponentiation when possible,
     * and high-precision {@code exp(exponent * ln(base))} for fractional exponents.
     */
    public static BigDecimal pow(BigDecimal base, BigDecimal exponent, MathContext mc) {
        if (base.signum() <= 0) {
            if (base.signum() == 0 && exponent.signum() > 0) {
                return BigDecimal.ZERO;
            }
            throw new ArithmeticException("Base must be positive for fractional BigDecimal power: " + base);
        }
        if (exponent.signum() == 0) {
            return BigDecimal.ONE;
        }
        if (base.compareTo(BigDecimal.ONE) == 0) {
            return BigDecimal.ONE;
        }

        // Exact integer fast-path avoids transcendental rounding error on coupon dates.
        BigDecimal strippedExp = exponent.stripTrailingZeros();
        if (strippedExp.scale() <= 0) {
            try {
                int intExp = strippedExp.intValueExact();
                if (intExp >= 0) {
                    return base.pow(intExp, mc);
                }
                return BigDecimal.ONE.divide(base.pow(Math.negateExact(intExp), HIGH_MC), mc);
            } catch (ArithmeticException ignored) {
                // Fall through to general transcendental path if exponent overflows int.
            }
        }

        BigDecimal lnBase = ln(base);
        return powFromLn(lnBase, exponent, mc);
    }

    /**
     * Computes {@code exp(exponent * lnBase)} reusing a precomputed {@code ln(base)} across cash flows.
     */
    public static BigDecimal powFromLn(BigDecimal lnBase, BigDecimal exponent, MathContext mc) {
        if (exponent.signum() == 0) {
            return BigDecimal.ONE;
        }
        BigDecimal product = exponent.multiply(lnBase, HIGH_MC);
        return exp(product).round(mc);
    }

    /**
     * Natural logarithm via binary range reduction to [1/sqrt(2), sqrt(2)]
     * followed by the fast-converging inverse hyperbolic tangent series.
     */
    public static BigDecimal ln(BigDecimal x) {
        if (x.signum() <= 0) {
            throw new ArithmeticException("ln(x) undefined for non-positive x: " + x);
        }
        if (x.compareTo(BigDecimal.ONE) == 0) {
            return BigDecimal.ZERO;
        }

        int k = 0;
        BigDecimal m = x;
        while (m.compareTo(SQRT_2) > 0) {
            m = m.multiply(HALF, HIGH_MC);
            k++;
        }
        while (m.compareTo(INV_SQRT_2) < 0) {
            m = m.multiply(TWO, HIGH_MC);
            k--;
        }

        BigDecimal y = m.subtract(BigDecimal.ONE, HIGH_MC)
                .divide(m.add(BigDecimal.ONE, HIGH_MC), HIGH_MC);
        BigDecimal y2 = y.multiply(y, HIGH_MC);

        BigDecimal term = y;
        BigDecimal sum = y;
        int n = 1;
        while (term.abs().compareTo(CONVERGENCE_EPS) > 0 && n < 200) {
            term = term.multiply(y2, HIGH_MC);
            BigDecimal next = term.divide(BigDecimal.valueOf(2L * n + 1L), HIGH_MC);
            sum = sum.add(next, HIGH_MC);
            n++;
        }

        BigDecimal lnM = sum.multiply(TWO, HIGH_MC);
        if (k == 0) {
            return lnM;
        }
        return lnM.add(LN_2.multiply(BigDecimal.valueOf(k), HIGH_MC), HIGH_MC);
    }

    /**
     * Exponential function via argument halving {@code exp(z) = exp(z / 2^s)^(2^s)}
     * combined with Taylor series expansion.
     */
    public static BigDecimal exp(BigDecimal z) {
        if (z.signum() == 0) {
            return BigDecimal.ONE;
        }

        int halvings = 0;
        BigDecimal reduced = z;
        BigDecimal threshold = new BigDecimal("0.05");
        while (reduced.abs().compareTo(threshold) > 0 && halvings < 64) {
            reduced = reduced.multiply(HALF, HIGH_MC);
            halvings++;
        }

        BigDecimal sum = BigDecimal.ONE;
        BigDecimal term = BigDecimal.ONE;
        int n = 1;
        while (term.abs().compareTo(CONVERGENCE_EPS) > 0 && n < 200) {
            term = term.multiply(reduced, HIGH_MC).divide(BigDecimal.valueOf(n), HIGH_MC);
            sum = sum.add(term, HIGH_MC);
            n++;
        }

        for (int i = 0; i < halvings; i++) {
            sum = sum.multiply(sum, HIGH_MC);
        }
        return sum;
    }
}
