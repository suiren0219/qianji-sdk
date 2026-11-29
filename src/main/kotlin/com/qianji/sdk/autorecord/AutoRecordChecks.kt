package com.qianji.sdk.autorecord

import java.math.BigDecimal
import java.math.RoundingMode

/** Shared validation for the public DTOs and the versioned primitive protocol. */
internal object AutoRecordChecks {
    @JvmField
    val MAX_AMOUNT: BigDecimal = BigDecimal("9999999999.99")
    const val MAX_TIMESTAMP_MILLIS: Long = 253402300799999L
    const val MAX_NODES: Int = 256
    const val MAX_TOTAL_TEXT_LENGTH: Int = 32768

    fun invalid(field: String, reason: String): IllegalArgumentException {
        // Never include untrusted values, which may contain private bill data.
        return IllegalArgumentException("$field: $reason")
    }

    fun money(field: String, value: BigDecimal?, positive: Boolean): BigDecimal {
        if (value == null) {
            throw invalid(field, "required")
        }
        if (value.signum() < 0 || (positive && value.signum() == 0)
            || value.compareTo(MAX_AMOUNT) > 0
        ) {
            throw invalid(field, "out of range")
        }
        // Bound scale before arithmetic on caller-supplied BigDecimal values.
        if (value.scale() < -10 || value.scale() > 18 || value.precision() > 30) {
            throw invalid(field, "unsupported precision")
        }
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY)
        } catch (error: ArithmeticException) {
            throw invalid(field, "at most two fractional digits without rounding")
        }
    }

    fun billType(type: Int): Int {
        if (type != AutoRecordBill.TYPE_EXPENSE && type != AutoRecordBill.TYPE_INCOME
            && type != AutoRecordBill.TYPE_TRANSFER
            && type != AutoRecordBill.TYPE_CREDIT_REPAYMENT
            && type != AutoRecordBill.TYPE_REIMBURSEMENT
        ) {
            throw invalid("type", "unsupported value")
        }
        return type
    }

    fun timestamp(value: Long): Long {
        if (value < 0 || value > MAX_TIMESTAMP_MILLIS) {
            throw invalid("timestampMillis", "out of range")
        }
        return value
    }

    fun text(field: String, value: String?, maxLength: Int, required: Boolean): String? {
        if (value == null) {
            if (required) {
                throw invalid(field, "required")
            }
            return null
        }
        if (value.length > maxLength) {
            throw invalid(field, "too long")
        }
        // Java String.trim() removes only UTF-16 units <= U+0020.
        if (required && value.trim { it <= ' ' }.isEmpty()) {
            throw invalid(field, "must not be blank")
        }
        for (character in value) {
            if (Character.isISOControl(character)
                && character != '\n' && character != '\r' && character != '\t'
            ) {
                throw invalid(field, "contains a control character")
            }
        }
        return value
    }

    fun addText(total: Int, value: String?): Int {
        val result = total + (value?.length ?: 0)
        if (result > MAX_TOTAL_TEXT_LENGTH) {
            throw invalid("text", "combined length exceeds limit")
        }
        return result
    }
}
