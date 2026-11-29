package com.qianji.sdk.autorecord

/** Result of parsing untrusted host-supplied payment text. */
class AutoRecordParseResult private constructor(
    private val bill: AutoRecordBill?,
    private val code: Code,
    private val orderId: String?
) {
    enum class Code {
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

    fun isSuccess(): Boolean = bill != null
    fun getBill(): AutoRecordBill? = bill
    fun getCode(): Code = code

    /** Explicit labeled order ID, or null when absent; not sender authentication. */
    fun getOrderId(): String? = orderId

    /** Redacts the parsed candidate and any source text. */
    override fun toString(): String = "AutoRecordParseResult{success=${isSuccess()}, code=$code}"

    companion object {
        @JvmStatic
        internal fun success(bill: AutoRecordBill?, orderId: String?): AutoRecordParseResult =
            AutoRecordParseResult(bill, Code.NONE, orderId)

        @JvmStatic
        internal fun success(bill: AutoRecordBill?): AutoRecordParseResult = success(bill, null)

        @JvmStatic
        internal fun failure(code: Code?): AutoRecordParseResult {
            if (code == null || code == Code.NONE) throw IllegalArgumentException("code: failure required")
            return AutoRecordParseResult(null, code, null)
        }
    }
}
