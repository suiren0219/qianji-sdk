package com.qianji.sdk.autorecord

/** A host-scoped idempotency key and an immutable candidate, independent of Android. */
class AutoRecordRequest(requestId: String?, bill: AutoRecordBill?) {
    private val requestId: String
    private val bill: AutoRecordBill

    init {
        if (requestId == null || requestId.length > 128
            || !requestId.matches(Regex("[A-Za-z0-9._:-]{1,128}"))
        ) {
            throw IllegalArgumentException("requestId: expected 1..128 ASCII identifier characters")
        }
        this.requestId = requestId
        this.bill = bill ?: throw NullPointerException("bill")
    }

    fun getRequestId(): String = requestId
    fun getBill(): AutoRecordBill = bill

    /** Does not expose the identifier or bill data. */
    override fun toString(): String = "AutoRecordRequest{}"
}
