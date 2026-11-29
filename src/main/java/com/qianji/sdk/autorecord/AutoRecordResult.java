package com.qianji.sdk.autorecord;

import java.util.Objects;

/** Synchronous local outcome; it is never an automatic cross-app acknowledgement. */
public final class AutoRecordResult {
    public enum Status {
        SAVED, CANCELED, DUPLICATE, BUSY, VALIDATION_ERROR, INFRASTRUCTURE_ERROR,
        INVALID_REQUEST, ID_CONFLICT, UNKNOWN_OUTCOME
    }

    private final Status status;
    private final Status originalStatus;

    private AutoRecordResult(Status status, Status originalStatus) {
        this.status = Objects.requireNonNull(status, "status");
        this.originalStatus = originalStatus;
    }

    public static AutoRecordResult of(Status status) {
        if (status == Status.DUPLICATE) {
            throw new IllegalArgumentException("status: duplicate is produced by the dispatcher");
        }
        return new AutoRecordResult(status, null);
    }

    static AutoRecordResult duplicate(Status originalStatus) {
        return new AutoRecordResult(Status.DUPLICATE, originalStatus);
    }

    public Status getStatus() { return status; }

    /** Nonnull only for DUPLICATE; preserves SAVED/CANCELED/UNKNOWN_OUTCOME distinction. */
    public Status getOriginalStatus() { return originalStatus; }

    @Override
    public String toString() {
        return "AutoRecordResult{status=" + status + ", originalStatus=" + originalStatus + "}";
    }
}
