package com.qianji.sdk.android

import android.content.Intent
import com.qianji.sdk.autorecord.AutoRecordBill
import com.qianji.sdk.autorecord.AutoRecordProtocol
import java.util.Objects

/**
 * Synchronous, local receive contract, not an Android component. This class registers
 * nothing, declares no permissions, and never saves a bill, sends a reply or starts UI.
 * The host owns transport authentication, consent, scheduling and any persistence.
 */
class AutoRecordReceiver private constructor() {
    /** Fixed local outcomes only; no payload, exception text or bill diagnostics. */
    enum class ReceiveResult {
        ACCEPTED, DUPLICATE, UNTRUSTED, UNSUPPORTED_ACTION, INVALID_PAYLOAD,
        CALLBACK_FAILED, HOST_CHECK_FAILED
    }

    interface Host {
        /**
         * Called before any Intent access, even getAction(), and also for a null Intent.
         * Implement using trusted transport facts established by the host, for example
         * its own non-exported receiver registration. The Intent is deliberately not
         * passed here: reading extras can unparcel attacker-controlled values on older
         * Android versions. Neither a target package nor sourceApp authenticates a sender.
         * Broadcast callbacks must not infer sender identity from Binder.getCallingUid().
         */
        fun isTrusted(): Boolean

        /**
         * Called only after trust and strict decoding. True suppresses onBill(). The host
         * supplies duplicate detection; this adapter creates no cache. Atomicity, retention
         * and whether a failed callback permits retry belong to that policy. Observing a
         * candidate here is not proof of a successful save: a policy that remembers before
         * onBill must account for failed or uncertain outcomes instead of permanently
         * treating them as saved. This candidate hook does not replace the separate
         * requestId gate in AutoRecordDispatcher.
         */
        fun isDuplicate(bill: AutoRecordBill): Boolean

        /**
         * Receives only a validated immutable candidate, synchronously on the caller's
         * thread. Returning normally means ACCEPTED, not saved. An exception may follow
         * a host side effect, so CALLBACK_FAILED does not mean it is safe to retry.
         */
        fun onBill(bill: AutoRecordBill)
    }

    companion object {
        /**
         * Receives the existing v1 bill payload, with or without a requestId. Request dispatch
         * remains available separately through AutoRecordIntents.handle(). Runtime failures
         * are reduced to fixed outcomes; VM errors propagate. No exception object is retained.
         * A null host is a programming error; a null Intent is INVALID_PAYLOAD after trust.
         */
        @JvmStatic
        fun receive(intent: Intent?, host: Host?): ReceiveResult {
            val checkedHost = Objects.requireNonNull(host, "host")!!
            try {
                if (!checkedHost.isTrusted()) return ReceiveResult.UNTRUSTED
            } catch (failure: RuntimeException) {
                return ReceiveResult.HOST_CHECK_FAILED
            }
            if (intent == null) return ReceiveResult.INVALID_PAYLOAD

            val bill: AutoRecordBill = try {
                if (AutoRecordProtocol.ACTION_RECORD != intent.action) {
                    return ReceiveResult.UNSUPPORTED_ACTION
                }
                AutoRecordIntents.decode(intent)
            } catch (failure: RuntimeException) {
                return ReceiveResult.INVALID_PAYLOAD
            }
            try {
                if (checkedHost.isDuplicate(bill)) return ReceiveResult.DUPLICATE
            } catch (failure: RuntimeException) {
                return ReceiveResult.HOST_CHECK_FAILED
            }
            try {
                checkedHost.onBill(bill)
                return ReceiveResult.ACCEPTED
            } catch (failure: RuntimeException) {
                return ReceiveResult.CALLBACK_FAILED
            }
        }
    }
}
