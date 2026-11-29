package com.qianji.sdk.autorecord

import java.math.BigDecimal
import java.util.Collections
import java.util.LinkedHashMap
import java.util.regex.Pattern

/**
 * Versioned primitive transport for caller-supplied recording candidates.
 * This codec has no Android, storage, network or component-registration dependency.
 *
 * The five required extras are version (Integer), amount (decimal String), type
 * (Integer), timestampMillis (Long), and sourceApp (String). Fee is optional and
 * defaults to 0.00. Decimal strings are unsigned, without exponent, grouping,
 * whitespace or leading zeros, and have at most two fractional digits.
 *
 * Nodes use five String arrays and two Int arrays, all absent or all present with
 * equal lengths up to 256. Nullable text, content-description and package entries
 * are permitted; class and view entries are nonnull. DTO limits still apply.
 *
 * The old com.mutangtech.qianji.auto.GET_BILL_INFO / billInfo Parcelable requires
 * the original binary class name and parcel layout. Hosts must explicitly translate
 * legacy objects; this SDK supplies no shadow classes. Unknown keys are ignored.
 * Payload validation does not authenticate senders or authorize saving. Verify the
 * transport before inspecting extras; source labels and target packages are data.
 */
class AutoRecordProtocol private constructor() {
    companion object {
        const val ACTION_RECORD = "com.qianji.sdk.autorecord.RECORD"
        const val VERSION = 1
        const val EXTRA_REQUEST_ID = "requestId"
        const val EXTRA_VERSION = "version"
        const val EXTRA_AMOUNT = "amount"
        const val EXTRA_TYPE = "type"
        const val EXTRA_TIMESTAMP_MILLIS = "timestampMillis"
        const val EXTRA_SOURCE_APP = "sourceApp"
        const val EXTRA_DESCRIPTION = "description"
        const val EXTRA_FROM = "from"
        const val EXTRA_OUT_ASSET = "outAsset"
        const val EXTRA_IN_ASSET = "inAsset"
        const val EXTRA_MERCHANT_NAME = "merchantName"
        const val EXTRA_TIME_TEXT = "timeText"
        const val EXTRA_OUT_ASSET_MATCHER = "outAssetMatcher"
        const val EXTRA_IN_ASSET_MATCHER = "inAssetMatcher"
        const val EXTRA_FEE = "fee"
        const val EXTRA_NODE_CLASS_NAMES = "nodeClassNames"
        const val EXTRA_NODE_VIEW_IDS = "nodeViewIds"
        const val EXTRA_NODE_TEXTS = "nodeTexts"
        const val EXTRA_NODE_CONTENT_DESCRIPTIONS = "nodeContentDescriptions"
        const val EXTRA_NODE_DEPTHS = "nodeDepths"
        const val EXTRA_NODE_INDICES = "nodeIndices"
        const val EXTRA_NODE_PACKAGE_NAMES = "nodePackageNames"

        private val NODE_KEYS = arrayOf(
            EXTRA_NODE_CLASS_NAMES, EXTRA_NODE_VIEW_IDS, EXTRA_NODE_TEXTS,
            EXTRA_NODE_CONTENT_DESCRIPTIONS, EXTRA_NODE_DEPTHS, EXTRA_NODE_INDICES,
            EXTRA_NODE_PACKAGE_NAMES
        )
        private val DECIMAL = Pattern.compile("(?:0|[1-9][0-9]{0,9})(?:\\.[0-9]{1,2})?")

        /**
         * Returns an unmodifiable map of primitive transport values. Arrays are fresh
         * snapshots and may be changed without mutating the candidate. Sends nothing.
         * @throws IllegalArgumentException when bill is null
         */
        @JvmStatic
        fun encode(bill: AutoRecordBill?): Map<String, Any> {
            if (bill == null) throw AutoRecordChecks.invalid("bill", "required")
            val values = LinkedHashMap<String, Any>()
            values[EXTRA_VERSION] = VERSION
            values[EXTRA_AMOUNT] = bill.getAmount().toPlainString()
            values[EXTRA_TYPE] = bill.getType()
            values[EXTRA_TIMESTAMP_MILLIS] = bill.getTimestampMillis()
            values[EXTRA_SOURCE_APP] = bill.getSourceApp()
            values[EXTRA_FEE] = bill.getFee().toPlainString()
            putText(values, EXTRA_DESCRIPTION, bill.getDescription())
            putText(values, EXTRA_FROM, bill.getFrom())
            putText(values, EXTRA_OUT_ASSET, bill.getOutAsset())
            putText(values, EXTRA_IN_ASSET, bill.getInAsset())
            putText(values, EXTRA_MERCHANT_NAME, bill.getMerchantName())
            putText(values, EXTRA_TIME_TEXT, bill.getTimeText())
            putText(values, EXTRA_OUT_ASSET_MATCHER, bill.getOutAssetMatcher())
            putText(values, EXTRA_IN_ASSET_MATCHER, bill.getInAssetMatcher())
            val nodes = bill.getNodes()
            if (nodes.isNotEmpty()) {
                val count = nodes.size
                val classNames = arrayOfNulls<String>(count)
                val viewIds = arrayOfNulls<String>(count)
                val texts = arrayOfNulls<String>(count)
                val descriptions = arrayOfNulls<String>(count)
                val depths = IntArray(count)
                val indices = IntArray(count)
                val packages = arrayOfNulls<String>(count)
                for (i in 0 until count) {
                    val node = nodes[i]
                    classNames[i] = node.getClassName()
                    viewIds[i] = node.getViewId()
                    texts[i] = node.getText()
                    descriptions[i] = node.getContentDescription()
                    depths[i] = node.getDepth()
                    indices[i] = node.getIndex()
                    packages[i] = node.getPackageName()
                }
                values[EXTRA_NODE_CLASS_NAMES] = classNames
                values[EXTRA_NODE_VIEW_IDS] = viewIds
                values[EXTRA_NODE_TEXTS] = texts
                values[EXTRA_NODE_CONTENT_DESCRIPTIONS] = descriptions
                values[EXTRA_NODE_DEPTHS] = depths
                values[EXTRA_NODE_INDICES] = indices
                values[EXTRA_NODE_PACKAGE_NAMES] = packages
            }
            return Collections.unmodifiableMap(values)
        }

        /**
         * Strict decoding without string or numeric coercion. Errors identify fields
         * without echoing values. Timestamps are UTC epoch milliseconds; amounts use
         * major units. Unsupported action/version, partial arrays and invalid DTOs fail.
         */
        @JvmStatic
        fun decode(action: String?, extras: Map<String, *>?): AutoRecordBill {
            if (ACTION_RECORD != action) throw AutoRecordChecks.invalid("action", "unsupported action")
            if (extras == null) throw AutoRecordChecks.invalid("extras", "required")
            if (required(extras, EXTRA_VERSION, Int::class.javaObjectType) != VERSION) {
                throw AutoRecordChecks.invalid(EXTRA_VERSION, "unsupported version")
            }
            val builder = AutoRecordBill.builder()
                .amount(decimal(extras, EXTRA_AMOUNT))
                .type(required(extras, EXTRA_TYPE, Int::class.javaObjectType))
                .timestampMillis(required(extras, EXTRA_TIMESTAMP_MILLIS, Long::class.javaObjectType))
                .sourceApp(required(extras, EXTRA_SOURCE_APP, String::class.java))
                .description(optionalText(extras, EXTRA_DESCRIPTION))
                .from(optionalText(extras, EXTRA_FROM))
                .outAsset(optionalText(extras, EXTRA_OUT_ASSET))
                .inAsset(optionalText(extras, EXTRA_IN_ASSET))
                .merchantName(optionalText(extras, EXTRA_MERCHANT_NAME))
                .timeText(optionalText(extras, EXTRA_TIME_TEXT))
                .outAssetMatcher(optionalText(extras, EXTRA_OUT_ASSET_MATCHER))
                .inAssetMatcher(optionalText(extras, EXTRA_IN_ASSET_MATCHER))
            if (extras.containsKey(EXTRA_FEE)) builder.fee(decimal(extras, EXTRA_FEE))
            decodeNodes(extras, builder)
            return builder.build()
        }

        /** Encodes the v1 candidate plus requestId; no credentials or reply channel. */
        @JvmStatic
        fun encodeRequest(request: AutoRecordRequest?): Map<String, Any> {
            if (request == null) throw AutoRecordChecks.invalid("request", "required")
            val values = LinkedHashMap(encode(request.getBill()))
            values[EXTRA_REQUEST_ID] = request.getRequestId()
            return Collections.unmodifiableMap(values)
        }

        /** Strict request decoding, including ID validation, with no host invocation. */
        @JvmStatic
        fun decodeRequest(action: String?, extras: Map<String, *>?): AutoRecordRequest {
            val bill = decode(action, extras)
            return AutoRecordRequest(required(extras!!, EXTRA_REQUEST_ID, String::class.java), bill)
        }

        private fun decodeNodes(extras: Map<String, *>, builder: AutoRecordBill.Builder) {
            val present = NODE_KEYS.count { extras.containsKey(it) }
            if (present == 0) return
            if (present != NODE_KEYS.size) throw AutoRecordChecks.invalid("nodes", "all seven arrays required")
            val classNames = stringArray(extras, EXTRA_NODE_CLASS_NAMES)
            val count = classNames.size
            if (count > AutoRecordChecks.MAX_NODES) throw AutoRecordChecks.invalid("nodes", "too many elements")
            val viewIds = stringArray(extras, EXTRA_NODE_VIEW_IDS)
            val texts = stringArray(extras, EXTRA_NODE_TEXTS)
            val descriptions = stringArray(extras, EXTRA_NODE_CONTENT_DESCRIPTIONS)
            val depths = required(extras, EXTRA_NODE_DEPTHS, IntArray::class.java)
            val indices = required(extras, EXTRA_NODE_INDICES, IntArray::class.java)
            val packages = stringArray(extras, EXTRA_NODE_PACKAGE_NAMES)
            if (viewIds.size != count || texts.size != count || descriptions.size != count
                || depths.size != count || indices.size != count || packages.size != count
            ) throw AutoRecordChecks.invalid("nodes", "array lengths must match")
            for (i in 0 until count) {
                builder.addNode(AutoRecordNode(classNames[i], viewIds[i], texts[i],
                    descriptions[i], depths[i], indices[i], packages[i]))
            }
        }

        @Suppress("UNCHECKED_CAST")
        private fun stringArray(extras: Map<String, *>, key: String): Array<String?> =
            required(extras, key, Array<String>::class.java) as Array<String?>

        private fun decimal(extras: Map<String, *>, key: String): BigDecimal {
            val value = required(extras, key, String::class.java)
            if (value.length > 13 || !DECIMAL.matcher(value).matches()) {
                throw AutoRecordChecks.invalid(key, "invalid decimal format")
            }
            return BigDecimal(value)
        }

        private fun <T> required(extras: Map<String, *>, key: String, expected: Class<T>): T {
            val value = extras[key]
            if (!expected.isInstance(value)) {
                throw AutoRecordChecks.invalid(key, "required value has wrong type or is missing")
            }
            return expected.cast(value)
        }

        private fun optionalText(extras: Map<String, *>, key: String): String? {
            val value = extras[key]
            if (value != null && value !is String) throw AutoRecordChecks.invalid(key, "expected string")
            return value as String?
        }

        private fun putText(values: MutableMap<String, Any>, key: String, value: String?) {
            if (value != null) values[key] = value
        }
    }
}
