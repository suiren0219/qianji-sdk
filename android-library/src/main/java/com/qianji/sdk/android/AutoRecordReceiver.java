package com.qianji.sdk.android;

import android.content.Intent;

import com.qianji.sdk.autorecord.AutoRecordBill;
import com.qianji.sdk.autorecord.AutoRecordProtocol;

import java.util.Objects;

/**
 * Synchronous, local receive contract, not an Android component. This class registers
 * nothing, declares no permissions, and never saves a bill, sends a reply or starts UI.
 * The host owns transport authentication, consent, scheduling and any persistence.
 */
public final class AutoRecordReceiver {
    /** Fixed local outcomes only; no payload, exception text or bill diagnostics. */
    public enum ReceiveResult {
        ACCEPTED, DUPLICATE, UNTRUSTED, UNSUPPORTED_ACTION, INVALID_PAYLOAD,
        CALLBACK_FAILED, HOST_CHECK_FAILED
    }

    public interface Host {
        /**
         * Called before any Intent access, even getAction(), and also for a null Intent.
         * Implement using trusted transport facts established by the host, for example
         * its own non-exported receiver registration. The Intent is deliberately not
         * passed here: reading extras can unparcel attacker-controlled values on older
         * Android versions. Neither a target package nor sourceApp authenticates a sender.
         * Broadcast callbacks must not infer sender identity from Binder.getCallingUid().
         */
        boolean isTrusted();

        /**
         * Called only after trust and strict decoding. True suppresses onBill(). The host
         * supplies duplicate detection; this adapter creates no cache. Atomicity, retention
         * and whether a failed callback permits retry belong to that policy. Observing a
         * candidate here is not proof of a successful save: a policy that remembers before
         * onBill must account for failed or uncertain outcomes instead of permanently
         * treating them as saved. This candidate hook does not replace the separate
         * requestId gate in AutoRecordDispatcher.
         */
        boolean isDuplicate(AutoRecordBill bill);

        /**
         * Receives only a validated immutable candidate, synchronously on the caller's
         * thread. Returning normally means ACCEPTED, not saved. An exception may follow
         * a host side effect, so CALLBACK_FAILED does not mean it is safe to retry.
         */
        void onBill(AutoRecordBill bill);
    }

    private AutoRecordReceiver() {}

    /**
     * Receives the existing v1 bill payload, with or without a requestId. Request dispatch
     * remains available separately through AutoRecordIntents.handle(). Runtime failures
     * are reduced to fixed outcomes; VM errors propagate. No exception object is retained.
     * A null host is a programming error; a null Intent is INVALID_PAYLOAD after trust.
     */
    public static ReceiveResult receive(Intent intent, Host host) {
        Objects.requireNonNull(host, "host");
        try {
            if (!host.isTrusted()) { return ReceiveResult.UNTRUSTED; }
        } catch (RuntimeException failure) {
            return ReceiveResult.HOST_CHECK_FAILED;
        }
        if (intent == null) { return ReceiveResult.INVALID_PAYLOAD; }
        AutoRecordBill bill;
        try {
            if (!AutoRecordProtocol.ACTION_RECORD.equals(intent.getAction())) {
                return ReceiveResult.UNSUPPORTED_ACTION;
            }
            bill = AutoRecordIntents.decode(intent);
        } catch (RuntimeException failure) {
            return ReceiveResult.INVALID_PAYLOAD;
        }
        try {
            if (host.isDuplicate(bill)) { return ReceiveResult.DUPLICATE; }
        } catch (RuntimeException failure) {
            return ReceiveResult.HOST_CHECK_FAILED;
        }
        try {
            host.onBill(bill);
            return ReceiveResult.ACCEPTED;
        } catch (RuntimeException failure) {
            return ReceiveResult.CALLBACK_FAILED;
        }
    }
}
