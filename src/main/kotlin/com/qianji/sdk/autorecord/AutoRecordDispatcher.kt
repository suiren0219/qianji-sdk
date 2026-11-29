package com.qianji.sdk.autorecord

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.Arrays
import java.util.LinkedHashMap
import java.util.function.LongSupplier

/**
 * Bounded, process-local request suppression and synchronous host dispatch.
 * One instance belongs to one authenticated host scope. IDs and source labels
 * never authenticate callers. This cache is not a durable exactly-once ledger.
 */
class AutoRecordDispatcher(
    host: AutoRecordHost?,
    private val capacity: Int,
    private val retentionMillis: Long,
    elapsedMillis: LongSupplier?
) {
    private val host = host ?: throw NullPointerException("host")
    private val elapsedMillis = elapsedMillis ?: throw NullPointerException("elapsedMillis")
    private val entries = LinkedHashMap<String, Entry>()

    constructor(host: AutoRecordHost?, capacity: Int, retentionMillis: Long) :
        this(host, capacity, retentionMillis, LongSupplier { System.nanoTime() / 1_000_000L })

    /** Clock must be monotonic milliseconds; injectable for deterministic host tests. */
    init {
        if (capacity < 1 || capacity > 10000 || retentionMillis < 1 || retentionMillis > 86400000L) {
            throw IllegalArgumentException("cache: capacity 1..10000 and retention 1..86400000 ms required")
        }
    }

    /**
     * Same ID/content in flight returns BUSY; different content returns ID_CONFLICT.
     * SAVED, CANCELED and UNKNOWN_OUTCOME are retained from completion without
     * refreshing on retries. Other host outcomes release the ID. Full capacity
     * returns BUSY rather than evicting unexpired outcomes. Host exceptions, null
     * or invalid outcomes retain UNKNOWN_OUTCOME because effects may have occurred.
     * Durable idempotency must be part of the host's storage transaction.
     */
    fun dispatch(request: AutoRecordRequest?): AutoRecordResult {
        if (request == null) return AutoRecordResult.of(AutoRecordResult.Status.INVALID_REQUEST)
        val fingerprint = fingerprint(request.getBill())
        val entry: Entry
        synchronized(entries) {
            val now = elapsedMillis.asLong
            val iterator = entries.values.iterator()
            while (iterator.hasNext()) {
                val existing = iterator.next()
                if (!existing.inFlight && now - existing.completedAt >= retentionMillis) iterator.remove()
            }
            val existing = entries[request.getRequestId()]
            if (existing != null) {
                if (!Arrays.equals(existing.fingerprint, fingerprint)) {
                    return AutoRecordResult.of(AutoRecordResult.Status.ID_CONFLICT)
                }
                return if (existing.inFlight) AutoRecordResult.of(AutoRecordResult.Status.BUSY)
                else AutoRecordResult.duplicate(existing.status)
            }
            if (entries.size >= capacity) return AutoRecordResult.of(AutoRecordResult.Status.BUSY)
            entry = Entry(fingerprint)
            entries[request.getRequestId()] = entry
        }
        var result = AutoRecordResult.of(AutoRecordResult.Status.UNKNOWN_OUTCOME)
        try {
            val outcome = host.onRecord(request)
            result = if (outcome == null || !isHostStatus(outcome.getStatus())) {
                AutoRecordResult.of(AutoRecordResult.Status.UNKNOWN_OUTCOME)
            } else outcome
        } catch (failure: RuntimeException) {
            // A host may throw after committing. Never imply that retry is safe.
            result = AutoRecordResult.of(AutoRecordResult.Status.UNKNOWN_OUTCOME)
        } finally {
            // Error propagates, but must not leave a permanently in-flight entry.
            synchronized(entries) {
                entry.status = result.getStatus()
                if (entry.status == AutoRecordResult.Status.SAVED || entry.status == AutoRecordResult.Status.CANCELED
                    || entry.status == AutoRecordResult.Status.UNKNOWN_OUTCOME
                ) {
                    entry.completedAt = elapsedMillis.asLong
                    entry.inFlight = false
                } else entries.remove(request.getRequestId())
            }
        }
        return result
    }

    private class Entry(val fingerprint: ByteArray) {
        var inFlight = true
        var completedAt = 0L
        var status: AutoRecordResult.Status? = null
    }

    companion object {
        private fun isHostStatus(status: AutoRecordResult.Status): Boolean =
            status == AutoRecordResult.Status.SAVED || status == AutoRecordResult.Status.CANCELED
                || status == AutoRecordResult.Status.BUSY || status == AutoRecordResult.Status.VALIDATION_ERROR
                || status == AutoRecordResult.Status.INFRASTRUCTURE_ERROR || status == AutoRecordResult.Status.UNKNOWN_OUTCOME

        private fun fingerprint(bill: AutoRecordBill): ByteArray {
            try {
                val buffer = ByteArrayOutputStream()
                val output = DataOutputStream(buffer)
                for ((key, value) in AutoRecordProtocol.encode(bill)) {
                    output.writeUTF(key)
                    when (value) {
                        is String -> { output.writeByte(1); writeText(output, value) }
                        is Int -> { output.writeByte(2); output.writeInt(value) }
                        is Long -> { output.writeByte(3); output.writeLong(value) }
                        is Array<*> -> {
                            if (!Array<String>::class.java.isInstance(value)) {
                                throw IllegalStateException("protocol: unsupported fingerprint type")
                            }
                            output.writeByte(4)
                            output.writeInt(value.size)
                            for (item in value) {
                                output.writeBoolean(item != null)
                                if (item != null) writeText(output, item as String)
                            }
                        }
                        is IntArray -> {
                            output.writeByte(5)
                            output.writeInt(value.size)
                            for (item in value) output.writeInt(item)
                        }
                        else -> throw IllegalStateException("protocol: unsupported fingerprint type")
                    }
                }
                output.flush()
                return MessageDigest.getInstance("SHA-256").digest(buffer.toByteArray())
            } catch (unavailable: IOException) {
                throw IllegalStateException("fingerprint: unavailable")
            } catch (unavailable: NoSuchAlgorithmException) {
                throw IllegalStateException("fingerprint: unavailable")
            }
        }

        private fun writeText(output: DataOutputStream, value: String) {
            output.writeInt(value.length)
            for (character in value) output.writeChar(character.code)
        }
    }
}
