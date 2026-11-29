package com.qianji.sdk.data;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Explicit adapter for legacy CurrencyExtra's ss/sv, ts/tv, and bs/bv fields.
 *
 * <p>Source: {@code CurrencyExtra.java:26-42}. These are stored source, target,
 * and base amounts, not live exchange rates. Symbols may be null to represent
 * absent sides. Values are explicit decimals in their respective major units.
 * This DTO does not infer the user's base currency or parse Bill.extraJson.</p>
 */
public final class CurrencyValues {
    private final String sourceSymbol,targetSymbol,baseSymbol;
    private final BigDecimal sourceValue,targetValue,baseValue;
    public CurrencyValues(String sourceSymbol,BigDecimal sourceValue,String targetSymbol,BigDecimal targetValue,
                          String baseSymbol,BigDecimal baseValue){
        this.sourceSymbol=sourceSymbol;this.sourceValue=Objects.requireNonNull(sourceValue,"sourceValue");
        this.targetSymbol=targetSymbol;this.targetValue=Objects.requireNonNull(targetValue,"targetValue");
        this.baseSymbol=baseSymbol;this.baseValue=Objects.requireNonNull(baseValue,"baseValue");
    }
    public String getSourceSymbol(){return sourceSymbol;} public BigDecimal getSourceValue(){return sourceValue;}
    public String getTargetSymbol(){return targetSymbol;} public BigDecimal getTargetValue(){return targetValue;}
    public String getBaseSymbol(){return baseSymbol;} public BigDecimal getBaseValue(){return baseValue;}
}
