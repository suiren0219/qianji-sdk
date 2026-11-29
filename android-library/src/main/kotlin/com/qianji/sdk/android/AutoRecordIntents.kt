package com.qianji.sdk.android

import android.content.Intent
import com.qianji.sdk.autorecord.AutoRecordBill
import com.qianji.sdk.autorecord.AutoRecordDispatcher
import com.qianji.sdk.autorecord.AutoRecordProtocol
import com.qianji.sdk.autorecord.AutoRecordRequest
import com.qianji.sdk.autorecord.AutoRecordResult
import java.util.LinkedHashMap
import java.util.Objects

/**
 * Android adapter for the SDK's versioned primitive-extra protocol.
 * The receiving app owns registration, caller verification, consent and persistence.
 * An explicit target package only selects a recipient; it does not authenticate a sender.
 */
class AutoRecordIntents private constructor() {
    companion object {
        private const val LEGACY_ACTION = "com.mutangtech.qianji.auto.GET_BILL_INFO"
        private val KEYS = arrayOf(
            AutoRecordProtocol.EXTRA_REQUEST_ID, AutoRecordProtocol.EXTRA_VERSION,
            AutoRecordProtocol.EXTRA_AMOUNT, AutoRecordProtocol.EXTRA_TYPE,
            AutoRecordProtocol.EXTRA_TIMESTAMP_MILLIS, AutoRecordProtocol.EXTRA_SOURCE_APP,
            AutoRecordProtocol.EXTRA_DESCRIPTION, AutoRecordProtocol.EXTRA_FROM,
            AutoRecordProtocol.EXTRA_OUT_ASSET, AutoRecordProtocol.EXTRA_IN_ASSET,
            AutoRecordProtocol.EXTRA_MERCHANT_NAME, AutoRecordProtocol.EXTRA_TIME_TEXT,
            AutoRecordProtocol.EXTRA_OUT_ASSET_MATCHER, AutoRecordProtocol.EXTRA_IN_ASSET_MATCHER,
            AutoRecordProtocol.EXTRA_FEE, AutoRecordProtocol.EXTRA_NODE_CLASS_NAMES,
            AutoRecordProtocol.EXTRA_NODE_VIEW_IDS, AutoRecordProtocol.EXTRA_NODE_TEXTS,
            AutoRecordProtocol.EXTRA_NODE_CONTENT_DESCRIPTIONS, AutoRecordProtocol.EXTRA_NODE_DEPTHS,
            AutoRecordProtocol.EXTRA_NODE_INDICES, AutoRecordProtocol.EXTRA_NODE_PACKAGE_NAMES
        )

        /** Builds a candidate Intent without sending it or registering any component. */
        @JvmStatic
        fun createIntent(targetPackage: String?, bill: AutoRecordBill?): Intent =
            create(targetPackage, AutoRecordProtocol.encode(bill))

        /** Builds the same v1 payload plus a required requestId for local host dispatch. */
        @JvmStatic
        fun createRequestIntent(targetPackage: String?, request: AutoRecordRequest?): Intent =
            create(targetPackage, AutoRecordProtocol.encodeRequest(request))

        private fun create(targetPackage: String?, extras: Map<String, *>): Intent {
            if (targetPackage == null || targetPackage.length > 255 ||
                !targetPackage.matches(Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+"))) {
                throw IllegalArgumentException("targetPackage: invalid package name")
            }
            val result = Intent(AutoRecordProtocol.ACTION_RECORD).setPackage(targetPackage)
            for ((key, value) in extras) {
                when {
                    value is String -> result.putExtra(key, value)
                    value is Int -> result.putExtra(key, value)
                    value is Long -> result.putExtra(key, value)
                    value is Array<*> && value.isArrayOf<String>() -> {
                        @Suppress("UNCHECKED_CAST")
                        val strings = value as Array<String?>
                        result.putExtra(key, strings.clone())
                    }
                    value is IntArray -> result.putExtra(key, value.clone())
                    else -> throw IllegalArgumentException("extras: unsupported value type")
                }
            }
            return result
        }

        /**
         * Decodes the new SDK protocol. The original BillInfo Parcelable is not compatible.
         * Call only after the host has verified its transport and caller: Android may unparcel
         * the entire Bundle while accessing extras, especially on older platform versions.
         */
        @JvmStatic
        fun decode(intent: Intent?): AutoRecordBill =
            AutoRecordProtocol.decode(intent?.action, readExtras(intent))

        /** Strict request decoding; no host callback or storage access occurs. */
        @JvmStatic
        fun decodeRequest(intent: Intent?): AutoRecordRequest =
            AutoRecordProtocol.decodeRequest(intent?.action, readExtras(intent))

        /**
         * Decode and synchronously dispatch on the caller's thread after caller verification.
         * Malformed input returns INVALID_REQUEST without invoking the host. The returned
         * value is local only, never a broadcast acknowledgement. Registration, background
         * scheduling and confirmation UI remain the host's responsibility.
         */
        @JvmStatic
        fun handle(intent: Intent?, dispatcher: AutoRecordDispatcher?): AutoRecordResult {
            val checkedDispatcher = Objects.requireNonNull(dispatcher, "dispatcher")!!
            val request = try {
                decodeRequest(intent)
            } catch (invalid: IllegalArgumentException) {
                return AutoRecordResult.of(AutoRecordResult.Status.INVALID_REQUEST)
            }
            return checkedDispatcher.dispatch(request)
        }

        @Suppress("DEPRECATION")
        private fun readExtras(intent: Intent?): Map<String, Any?> {
            if (intent == null) throw IllegalArgumentException("intent: required")
            val action = intent.action
            if (LEGACY_ACTION == action) {
                throw IllegalArgumentException("action: legacy Parcelable protocol is unsupported")
            }
            if (AutoRecordProtocol.ACTION_RECORD != action) {
                throw IllegalArgumentException("action: unsupported action")
            }
            val values = LinkedHashMap<String, Any?>()
            try {
                val extras = intent.extras
                if (extras != null) {
                    for (key in KEYS) {
                        if (extras.containsKey(key)) {
                            val value = extras.get(key)
                            if (value != null && value !is String && value !is Int && value !is Long &&
                                !(value is Array<*> && value.isArrayOf<String>()) && value !is IntArray) {
                                throw IllegalArgumentException("extras: unsupported value type")
                            }
                            values[key] = value
                        }
                    }
                }
            } catch (failure: RuntimeException) {
                // Do not echo source text, arbitrary exception messages or parcel contents.
                throw IllegalArgumentException("extras: invalid primitive bundle")
            }
            return values
        }
    }
}
