package com.qianji.sdk.autorecord;

/** The host owns consent, account/category resolution, atomic storage, and sync. */
@FunctionalInterface
public interface AutoRecordHost {
    /**
     * Runs synchronously on the caller's thread. Return SAVED only after committing
     * storage; CANCELED is terminal. BUSY, VALIDATION_ERROR and INFRASTRUCTURE_ERROR
     * must mean that no side effect occurred and allow retry. If a commit may have
     * occurred, return UNKNOWN_OUTCOME instead. Throwing or returning null is also
     * UNKNOWN_OUTCOME. This interface must not block a BroadcastReceiver for UI.
     */
    AutoRecordResult onRecord(AutoRecordRequest request);
}
