package com.qianji.sdk.autorecord

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.util.LinkedHashMap
import java.util.function.LongSupplier

/**
 * Bounded, thread-safe, process-local suppression of observed candidates. One
 * instance belongs to one host/account scope. This is not persistent, cross-process
 * or an exactly-once save ledger. Remembering occurs independently of host callbacks;
 * use [AutoRecordDispatcher] for request/outcome retry rules.
 */
class AutoRecordDeduplicator(
    private val capacity: Int,
    private val retentionMillis: Long,
    elapsedMillis: LongSupplier?
) {
    private val elapsedMillis: LongSupplier
    private val entries = LinkedHashMap<String, Long>()
    private var lastNow = 0L
    private var hasNow = false

    constructor(capacity: Int, retentionMillis: Long) :
        this(capacity, retentionMillis, LongSupplier { System.nanoTime() / 1_000_000L })

    /** Capacity is 1..10000; retention is 1..86400000 ms. Clock rollback is clamped. */
    init {
        if (capacity < 1 || capacity > 10000 || retentionMillis < 1 || retentionMillis > 86400000L) {
            throw IllegalArgumentException("cache: capacity 1..10000 and retention 1..86400000 ms required")
        }
        this.elapsedMillis = elapsedMillis ?: throw NullPointerException("elapsedMillis")
    }

    /** Rejects null or failed parse results without retaining any input. */
    fun isDuplicateAndRemember(result: AutoRecordParseResult?): Boolean {
        if (result == null || !result.isSuccess()) {
            throw AutoRecordChecks.invalid("result", "successful parse required")
        }
        return isDuplicateAndRemember(result.getBill(), result.getOrderId())
    }

    /**
     * Atomically checks and remembers observations. Source + explicit order ID takes
     * precedence even if other bill fields change. Otherwise hashes source, amount,
     * type, timestamp, fee, description, from, assets, merchant and time text; nodes
     * and matchers are excluded. Text preserves null/empty differences.
     *
     * Only SHA-256 keys and observation times are retained. Hits do not refresh TTL
     * or insertion order. At capacity the earliest observation is evicted. Failed
     * persistence does not undo an observation; durable save retries remain host-owned.
     */
    @Synchronized
    fun isDuplicateAndRemember(bill: AutoRecordBill?, orderId: String?): Boolean {
        if (bill == null) throw AutoRecordChecks.invalid("bill", "required")
        if (orderId != null && !AutoRecordParser.validOrderId(orderId)) {
            throw AutoRecordChecks.invalid("orderId", "invalid identifier")
        }
        val key = fingerprint(bill, orderId)
        val now = now()
        expire(now)
        if (entries.containsKey(key)) return true
        if (entries.size == capacity) {
            val oldest = entries.keys.iterator()
            oldest.next()
            oldest.remove()
        }
        entries[key] = now
        return false
    }

    /** Counts live observations, removing expired entries first. */
    @Synchronized
    fun size(): Int {
        expire(now())
        return entries.size
    }

    /** Forgets observations without affecting saved host data. */
    @Synchronized
    fun clear() { entries.clear() }

    private fun now(): Long {
        var now = try {
            elapsedMillis.asLong
        } catch (unavailable: RuntimeException) {
            throw IllegalStateException("clock: unavailable")
        }
        if (hasNow && now - lastNow < 0) now = lastNow
        hasNow = true
        lastNow = now
        return now
    }

    private fun expire(now: Long) {
        val times = entries.values.iterator()
        while (times.hasNext()) {
            if (now - times.next() >= retentionMillis) times.remove()
        }
    }

    companion object {
        private fun fingerprint(bill: AutoRecordBill, orderId: String?): String {
            try {
                val buffer = ByteArrayOutputStream()
                val output = DataOutputStream(buffer)
                output.writeByte(if (orderId == null) 0 else 1)
                writeText(output, bill.getSourceApp())
                if (orderId != null) writeText(output, orderId)
                else {
                    writeText(output, bill.getAmount().toPlainString())
                    output.writeInt(bill.getType())
                    output.writeLong(bill.getTimestampMillis())
                    writeText(output, bill.getFee().toPlainString())
                    writeText(output, bill.getDescription())
                    writeText(output, bill.getFrom())
                    writeText(output, bill.getOutAsset())
                    writeText(output, bill.getInAsset())
                    writeText(output, bill.getMerchantName())
                    writeText(output, bill.getTimeText())
                }
                output.flush()
                val digest = MessageDigest.getInstance("SHA-256").digest(buffer.toByteArray())
                val key = CharArray(digest.size * 2)
                val hex = "0123456789abcdef".toCharArray()
                for (i in digest.indices) {
                    key[i * 2] = hex[(digest[i].toInt() and 255) ushr 4]
                    key[i * 2 + 1] = hex[digest[i].toInt() and 15]
                }
                return String(key)
            } catch (unavailable: IOException) {
                throw IllegalStateException("fingerprint: unavailable")
            } catch (unavailable: NoSuchAlgorithmException) {
                throw IllegalStateException("fingerprint: unavailable")
            }
        }

        private fun writeText(output: DataOutputStream, value: String?) {
            output.writeInt(value?.length ?: -1)
            if (value != null) for (character in value) output.writeChar(character.code)
        }
    }
}
