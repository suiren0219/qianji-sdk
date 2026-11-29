package com.qianji.sdk.autorecord

/** Synchronous local outcome; it is never an automatic cross-app acknowledgement. */
class AutoRecordResult private constructor(status: Status, originalStatus: Status?) {
    private val status: Status = status
    private val originalStatus: Status? = originalStatus

    enum class Status {
        SAVED, CANCELED, DUPLICATE, BUSY, VALIDATION_ERROR, INFRASTRUCTURE_ERROR,
        INVALID_REQUEST, ID_CONFLICT, UNKNOWN_OUTCOME
    }

    fun getStatus(): Status = status

    /** Nonnull only for DUPLICATE; preserves SAVED/CANCELED/UNKNOWN_OUTCOME distinction. */
    fun getOriginalStatus(): Status? = originalStatus

    override fun toString(): String = "AutoRecordResult{status=$status, originalStatus=$originalStatus}"

    companion object {
        @JvmStatic
        fun of(status: Status?): AutoRecordResult {
            if (status == null) throw NullPointerException("status")
            if (status == Status.DUPLICATE) {
                throw IllegalArgumentException("status: duplicate is produced by the dispatcher")
            }
            return AutoRecordResult(status, null)
        }

        @JvmStatic
        internal fun duplicate(originalStatus: Status?): AutoRecordResult =
            AutoRecordResult(Status.DUPLICATE, originalStatus)
    }
}
