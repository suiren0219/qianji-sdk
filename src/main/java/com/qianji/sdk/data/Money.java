package com.qianji.sdk.data;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Explicit decimal arithmetic on original major-unit amounts, with no fixed currency scale.
 *
 * <p>Original {@code bb/j.java:11-20,35-43,76-84} uses BigDecimal.valueOf for
 * double addition/subtraction/multiplication and scale 10, HALF_UP for division.
 * The SDK returns BigDecimal without the original conversion back to double;
 * callers choose rounding and minor-unit conversion explicitly.</p>
 */
public final class Money {
    private Money(){}
    /** Rejects NaN and infinity via BigDecimal.valueOf. Does not restore precision already lost in a double. */
    public static BigDecimal fromDouble(double majorUnits){return BigDecimal.valueOf(majorUnits);}
    public static BigDecimal add(BigDecimal amount,BigDecimal... others){
        BigDecimal result=Objects.requireNonNull(amount,"amount");
        Objects.requireNonNull(others,"others");
        for(BigDecimal other:others){result=result.add(Objects.requireNonNull(other,"other"));}
        return result;
    }
    public static BigDecimal subtract(BigDecimal amount,BigDecimal... others){
        BigDecimal result=Objects.requireNonNull(amount,"amount");
        Objects.requireNonNull(others,"others");
        for(BigDecimal other:others){result=result.subtract(Objects.requireNonNull(other,"other"));}
        return result;
    }
    public static BigDecimal multiply(BigDecimal amount,BigDecimal factor){
        return Objects.requireNonNull(amount,"amount").multiply(Objects.requireNonNull(factor,"factor"));
    }
    /** Original rate-division precision: 10 fraction digits, HALF_UP. Zero divisor throws ArithmeticException. */
    public static BigDecimal divide(BigDecimal amount,BigDecimal divisor){
        return Objects.requireNonNull(amount,"amount").divide(Objects.requireNonNull(divisor,"divisor"),10,RoundingMode.HALF_UP);
    }
    public static BigDecimal round(BigDecimal amount,int scale,RoundingMode roundingMode){
        return Objects.requireNonNull(amount,"amount").setScale(scale,Objects.requireNonNull(roundingMode,"roundingMode"));
    }
}
