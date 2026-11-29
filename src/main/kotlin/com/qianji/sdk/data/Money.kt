package com.qianji.sdk.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Objects

/**
 * Explicit decimal arithmetic on original major-unit amounts, with no fixed currency scale.
 *
 * Original `bb/j.java:11-20,35-43,76-84` uses BigDecimal.valueOf for double
 * addition/subtraction/multiplication and scale 10, HALF_UP for division. The SDK
 * returns BigDecimal without conversion back to double; callers choose rounding
 * and minor-unit conversion explicitly.
 */
class Money private constructor() {
    companion object {
        /** Rejects NaN and infinity; does not restore precision already lost in a double. */
        @JvmStatic
        fun fromDouble(majorUnits: Double): BigDecimal = BigDecimal.valueOf(majorUnits)

        @JvmStatic
        fun add(amount: BigDecimal?, vararg others: BigDecimal?): BigDecimal {
            var result = Objects.requireNonNull(amount, "amount")!!
            for (other in others) {
                result = result.add(Objects.requireNonNull(other, "other"))
            }
            return result
        }

        @JvmStatic
        fun subtract(amount: BigDecimal?, vararg others: BigDecimal?): BigDecimal {
            var result = Objects.requireNonNull(amount, "amount")!!
            for (other in others) {
                result = result.subtract(Objects.requireNonNull(other, "other"))
            }
            return result
        }

        @JvmStatic
        fun multiply(amount: BigDecimal?, factor: BigDecimal?): BigDecimal =
            Objects.requireNonNull(amount, "amount")!!
                .multiply(Objects.requireNonNull(factor, "factor"))

        /** Original precision: 10 fraction digits, HALF_UP. Zero divisor throws ArithmeticException. */
        @JvmStatic
        fun divide(amount: BigDecimal?, divisor: BigDecimal?): BigDecimal =
            Objects.requireNonNull(amount, "amount")!!
                .divide(Objects.requireNonNull(divisor, "divisor"), 10, RoundingMode.HALF_UP)

        @JvmStatic
        fun round(amount: BigDecimal?, scale: Int, roundingMode: RoundingMode?): BigDecimal =
            Objects.requireNonNull(amount, "amount")!!
                .setScale(scale, Objects.requireNonNull(roundingMode, "roundingMode"))
    }
}
