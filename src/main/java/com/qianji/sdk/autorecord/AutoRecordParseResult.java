package com.qianji.sdk.autorecord;

/** Result of parsing untrusted host-supplied payment text. */
public final class AutoRecordParseResult {
    public enum Code {
        NONE,
        INVALID_SOURCE,
        EMPTY_TEXT,
        INVALID_TEXT,
        INVALID_TIMESTAMP,
        UNSUPPORTED_TRANSACTION,
        UNSUCCESSFUL_TRANSACTION,
        TYPE_NOT_RECOGNIZED,
        AMOUNT_NOT_FOUND,
        AMBIGUOUS_AMOUNT,
        INVALID_AMOUNT,
        INSUFFICIENT_EVIDENCE,
        SUSPECTED_LIST,
        INVALID_ORDER_ID,
        INVALID_DETAILS,
        INVALID_NODES,
        INVALID_BILL
    }

    private final AutoRecordBill bill;
    private final Code code;
    private final String orderId;

    private AutoRecordParseResult(AutoRecordBill bill, Code code, String orderId) {
        this.bill = bill;
        this.code = code;
        this.orderId = orderId;
    }

    static AutoRecordParseResult success(AutoRecordBill bill) {
        return success(bill, null);
    }

    static AutoRecordParseResult success(AutoRecordBill bill, String orderId) {
        return new AutoRecordParseResult(bill, Code.NONE, orderId);
    }

    static AutoRecordParseResult failure(Code code) {
        if (code == null || code == Code.NONE) {
            throw new IllegalArgumentException("code: failure required");
        }
        return new AutoRecordParseResult(null, code, null);
    }

    public boolean isSuccess() { return bill != null; }
    public AutoRecordBill getBill() { return bill; }
    public Code getCode() { return code; }

    /** Explicit labeled order ID, or null when absent; not sender authentication. */
    public String getOrderId() { return orderId; }

    /** Redacts the parsed candidate and any source text. */
    @Override
    public String toString() {
        return "AutoRecordParseResult{success=" + isSuccess() + ", code=" + code + "}";
    }
}
