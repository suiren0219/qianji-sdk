package com.qianji.sdk.autorecord;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Shared validation for the public DTOs and the versioned primitive protocol. */
final class AutoRecordChecks {
    static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");
    static final long MAX_TIMESTAMP_MILLIS = 253402300799999L;
    static final int MAX_NODES = 256;
    static final int MAX_TOTAL_TEXT_LENGTH = 32768;

    private AutoRecordChecks() {
    }

    static IllegalArgumentException invalid(String field, String reason) {
        // Do not put untrusted values (which may contain private bill data) in diagnostics.
        return new IllegalArgumentException(field + ": " + reason);
    }

    static BigDecimal money(String field, BigDecimal value, boolean positive) {
        if (value == null) {
            throw invalid(field, "required");
        }
        if (value.signum() < 0 || (positive && value.signum() == 0)
                || value.compareTo(MAX_AMOUNT) > 0) {
            throw invalid(field, "out of range");
        }
        // Bound scale before arithmetic on caller-supplied BigDecimal values.
        if (value.scale() < -10 || value.scale() > 18 || value.precision() > 30) {
            throw invalid(field, "unsupported precision");
        }
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException error) {
            throw invalid(field, "at most two fractional digits without rounding");
        }
    }

    static int billType(int type) {
        if (type != AutoRecordBill.TYPE_EXPENSE && type != AutoRecordBill.TYPE_INCOME
                && type != AutoRecordBill.TYPE_TRANSFER
                && type != AutoRecordBill.TYPE_CREDIT_REPAYMENT
                && type != AutoRecordBill.TYPE_REIMBURSEMENT) {
            throw invalid("type", "unsupported value");
        }
        return type;
    }

    static long timestamp(long value) {
        if (value < 0 || value > MAX_TIMESTAMP_MILLIS) {
            throw invalid("timestampMillis", "out of range");
        }
        return value;
    }

    static String text(String field, String value, int maxLength, boolean required) {
        if (value == null) {
            if (required) {
                throw invalid(field, "required");
            }
            return null;
        }
        if (value.length() > maxLength) {
            throw invalid(field, "too long");
        }
        if (required && value.trim().isEmpty()) {
            throw invalid(field, "must not be blank");
        }
        for (int i = 0; i < value.length(); i++) {
            char character = value.charAt(i);
            if (Character.isISOControl(character)
                    && character != '\n' && character != '\r' && character != '\t') {
                throw invalid(field, "contains a control character");
            }
        }
        return value;
    }

    static int addText(int total, String value) {
        int result = total + (value == null ? 0 : value.length());
        if (result > MAX_TOTAL_TEXT_LENGTH) {
            throw invalid("text", "combined length exceeds limit");
        }
        return result;
    }
}
