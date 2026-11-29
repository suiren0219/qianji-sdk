package com.qianji.sdk.autorecord;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Bounded, thread-safe, process-local suppression of observed candidates. One
 * instance belongs to one host/account scope. This is not persistent, cross-process
 * or an exactly-once save ledger. Remembering occurs immediately, independently of
 * host callbacks; use {@link AutoRecordDispatcher} for request/outcome retry rules.
 */
public final class AutoRecordDeduplicator {
    private final int capacity;
    private final long retentionMillis;
    private final LongSupplier elapsedMillis;
    private final Map<String, Long> entries = new LinkedHashMap<>();
    private long lastNow;
    private boolean hasNow;

    public AutoRecordDeduplicator(int capacity, long retentionMillis) {
        this(capacity, retentionMillis, () -> System.nanoTime() / 1_000_000L);
    }

    /**
     * Capacity is 1..10000; retention is 1..86400000 ms. The injectable clock uses
     * monotonic milliseconds, with arbitrary origin. Backward steps are clamped.
     */
    public AutoRecordDeduplicator(int capacity, long retentionMillis, LongSupplier elapsedMillis) {
        if (capacity < 1 || capacity > 10000 || retentionMillis < 1 || retentionMillis > 86400000L) {
            throw new IllegalArgumentException("cache: capacity 1..10000 and retention 1..86400000 ms required");
        }
        this.capacity = capacity;
        this.retentionMillis = retentionMillis;
        this.elapsedMillis = Objects.requireNonNull(elapsedMillis, "elapsedMillis");
    }

    /** Rejects null or failed parse results without retaining any input. */
    public boolean isDuplicateAndRemember(AutoRecordParseResult result) {
        if (result == null || !result.isSuccess()) {
            throw AutoRecordChecks.invalid("result", "successful parse required");
        }
        return isDuplicateAndRemember(result.getBill(), result.getOrderId());
    }

    /**
     * Atomically returns true for an unexpired observation; false remembers it.
     * A supplied order ID must match the detail parser's 1..128 ASCII identifier
     * format and contain a digit. Source + order ID takes precedence over all other
     * fields, even when bill content changes. Otherwise the key hashes source,
     * amount, type, epoch timestamp, fee, description, from, assets, merchant and
     * time text, preserving exact text (including null/empty). Nodes and matcher
     * labels are excluded. Only SHA-256 keys and observation times are retained.
     *
     * <p>Expiry is at age >= retention, from the first observation. Hits do not
     * refresh TTL or insertion order. At capacity the earliest observation is
     * evicted; thus an unexpired evicted candidate may be observed again. Failed
     * persistence does not undo an observation. Hosts needing save retries should
     * place this filter accordingly or use durable transactional idempotency.
     */
    public synchronized boolean isDuplicateAndRemember(AutoRecordBill bill, String orderId) {
        if (bill == null) { throw AutoRecordChecks.invalid("bill", "required"); }
        if (orderId != null && !AutoRecordParser.validOrderId(orderId)) {
            throw AutoRecordChecks.invalid("orderId", "invalid identifier");
        }
        String key = fingerprint(bill, orderId);
        long now = now();
        expire(now);
        if (entries.containsKey(key)) { return true; }
        if (entries.size() == capacity) {
            Iterator<String> oldest = entries.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        entries.put(key, now);
        return false;
    }

    /** Returns the number of live observations, removing expired entries first. */
    public synchronized int size() {
        expire(now());
        return entries.size();
    }

    /** Forgets this instance's observations; it has no effect on saved host data. */
    public synchronized void clear() { entries.clear(); }

    private long now() {
        long now;
        try {
            now = elapsedMillis.getAsLong();
        } catch (RuntimeException unavailable) {
            throw new IllegalStateException("clock: unavailable");
        }
        if (hasNow && now - lastNow < 0) { now = lastNow; }
        hasNow = true;
        lastNow = now;
        return now;
    }

    private void expire(long now) {
        Iterator<Long> times = entries.values().iterator();
        while (times.hasNext()) {
            if (now - times.next() >= retentionMillis) { times.remove(); }
        }
    }

    private static String fingerprint(AutoRecordBill bill, String orderId) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream(buffer);
            output.writeByte(orderId == null ? 0 : 1);
            writeText(output, bill.getSourceApp());
            if (orderId != null) {
                writeText(output, orderId);
            } else {
                writeText(output, bill.getAmount().toPlainString());
                output.writeInt(bill.getType());
                output.writeLong(bill.getTimestampMillis());
                writeText(output, bill.getFee().toPlainString());
                writeText(output, bill.getDescription());
                writeText(output, bill.getFrom());
                writeText(output, bill.getOutAsset());
                writeText(output, bill.getInAsset());
                writeText(output, bill.getMerchantName());
                writeText(output, bill.getTimeText());
            }
            output.flush();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(buffer.toByteArray());
            char[] key = new char[digest.length * 2];
            char[] hex = "0123456789abcdef".toCharArray();
            for (int i = 0; i < digest.length; i++) {
                key[i * 2] = hex[(digest[i] & 255) >>> 4];
                key[i * 2 + 1] = hex[digest[i] & 15];
            }
            return new String(key);
        } catch (IOException | NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("fingerprint: unavailable");
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        output.writeInt(value == null ? -1 : value.length());
        if (value != null) {
            for (int i = 0; i < value.length(); i++) { output.writeChar(value.charAt(i)); }
        }
    }
}
