package com.qianji.sdk.data

import java.math.BigDecimal
import java.util.Objects

/**
 * Explicit adapter for legacy CurrencyExtra's ss/sv, ts/tv, and bs/bv fields.
 * These are stored source, target, and base amounts, not live exchange rates.
 * Symbols may be null to represent absent sides. Values are explicit decimals
 * in their respective major units. No base currency is inferred and extraJson
 * is not parsed here.
 */
class CurrencyValues(
    sourceSymbol: String?,
    sourceValue: BigDecimal?,
    targetSymbol: String?,
    targetValue: BigDecimal?,
    baseSymbol: String?,
    baseValue: BigDecimal?
) {
    private val sourceSymbol: String? = sourceSymbol
    private val sourceValue: BigDecimal = Objects.requireNonNull(sourceValue, "sourceValue")!!
    private val targetSymbol: String? = targetSymbol
    private val targetValue: BigDecimal = Objects.requireNonNull(targetValue, "targetValue")!!
    private val baseSymbol: String? = baseSymbol
    private val baseValue: BigDecimal = Objects.requireNonNull(baseValue, "baseValue")!!

    fun getSourceSymbol(): String? = sourceSymbol
    fun getSourceValue(): BigDecimal = sourceValue
    fun getTargetSymbol(): String? = targetSymbol
    fun getTargetValue(): BigDecimal = targetValue
    fun getBaseSymbol(): String? = baseSymbol
    fun getBaseValue(): BigDecimal = baseValue
}
