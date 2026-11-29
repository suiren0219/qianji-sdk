package com.qianji.sdk.autorecord;

import java.util.Objects;

/** A host-scoped idempotency key and an immutable candidate, independent of Android. */
public final class AutoRecordRequest {
    private final String requestId;
    private final AutoRecordBill bill;

    public AutoRecordRequest(String requestId, AutoRecordBill bill) {
        if (requestId == null || requestId.length() > 128
                || !requestId.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new IllegalArgumentException("requestId: expected 1..128 ASCII identifier characters");
        }
        this.requestId = requestId;
        this.bill = Objects.requireNonNull(bill, "bill");
    }

    public String getRequestId() { return requestId; }
    public AutoRecordBill getBill() { return bill; }

    /** Does not expose the identifier or bill data. */
    @Override
    public String toString() { return "AutoRecordRequest{}"; }
}
