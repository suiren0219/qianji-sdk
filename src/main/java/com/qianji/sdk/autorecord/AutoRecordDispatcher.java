package com.qianji.sdk.autorecord;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Bounded, process-local request suppression and synchronous host dispatch.
 * One instance belongs to one authenticated host scope. IDs and source labels
 * never authenticate callers. This cache is not a durable exactly-once ledger.
 */
public final class AutoRecordDispatcher {
    private final AutoRecordHost host;
    private final int capacity;
    private final long retentionMillis;
    private final LongSupplier elapsedMillis;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public AutoRecordDispatcher(AutoRecordHost host, int capacity, long retentionMillis) {
        this(host, capacity, retentionMillis, () -> System.nanoTime() / 1_000_000L);
    }

    /** Clock must be monotonic milliseconds; injectable for deterministic host tests. */
    public AutoRecordDispatcher(AutoRecordHost host, int capacity, long retentionMillis,
                                LongSupplier elapsedMillis) {
        this.host = Objects.requireNonNull(host, "host");
        this.elapsedMillis = Objects.requireNonNull(elapsedMillis, "elapsedMillis");
        if (capacity < 1 || capacity > 10000 || retentionMillis < 1 || retentionMillis > 86400000L) {
            throw new IllegalArgumentException("cache: capacity 1..10000 and retention 1..86400000 ms required");
        }
        this.capacity = capacity;
        this.retentionMillis = retentionMillis;
    }

    /**
     * Same ID/content in flight returns BUSY, different content returns ID_CONFLICT.
     * SAVED, CANCELED and UNKNOWN_OUTCOME are retained from completion time without
     * refreshing on retries. Other host outcomes release the ID for retry. Full
     * capacity returns BUSY instead of evicting unexpired outcomes. Host exceptions,
     * null or invalid outcomes become retained UNKNOWN_OUTCOME, since a side effect
     * may already have happened. Expiry, process restart or a new instance permits
     * redispatch: durable idempotency must be part of the host's storage transaction.
     */
    public AutoRecordResult dispatch(AutoRecordRequest request) {
        if (request == null) { return AutoRecordResult.of(AutoRecordResult.Status.INVALID_REQUEST); }
        byte[] fingerprint = fingerprint(request.getBill());
        Entry entry;
        synchronized (entries) {
            long now = elapsedMillis.getAsLong();
            Iterator<Entry> iterator = entries.values().iterator();
            while (iterator.hasNext()) {
                Entry existing = iterator.next();
                if (!existing.inFlight && now - existing.completedAt >= retentionMillis) { iterator.remove(); }
            }
            Entry existing = entries.get(request.getRequestId());
            if (existing != null) {
                if (!Arrays.equals(existing.fingerprint, fingerprint)) {
                    return AutoRecordResult.of(AutoRecordResult.Status.ID_CONFLICT);
                }
                return existing.inFlight ? AutoRecordResult.of(AutoRecordResult.Status.BUSY)
                        : AutoRecordResult.duplicate(existing.status);
            }
            if (entries.size() >= capacity) { return AutoRecordResult.of(AutoRecordResult.Status.BUSY); }
            entry = new Entry(fingerprint);
            entries.put(request.getRequestId(), entry);
        }
        AutoRecordResult result = AutoRecordResult.of(AutoRecordResult.Status.UNKNOWN_OUTCOME);
        try {
            result = host.onRecord(request);
            if (result == null || !isHostStatus(result.getStatus())) {
                result = AutoRecordResult.of(AutoRecordResult.Status.UNKNOWN_OUTCOME);
            }
        } catch (RuntimeException failure) {
            // A host may throw after committing. Do not imply that it is safe to retry.
            result = AutoRecordResult.of(AutoRecordResult.Status.UNKNOWN_OUTCOME);
        } finally {
            // Error propagates, but must not leave a permanently in-flight entry.
            synchronized (entries) {
                entry.status = result.getStatus();
                if (entry.status == AutoRecordResult.Status.SAVED || entry.status == AutoRecordResult.Status.CANCELED
                        || entry.status == AutoRecordResult.Status.UNKNOWN_OUTCOME) {
                    entry.completedAt = elapsedMillis.getAsLong();
                    entry.inFlight = false;
                } else {
                    entries.remove(request.getRequestId());
                }
            }
        }
        return result;
    }

    private static boolean isHostStatus(AutoRecordResult.Status status) {
        return status == AutoRecordResult.Status.SAVED || status == AutoRecordResult.Status.CANCELED
                || status == AutoRecordResult.Status.BUSY || status == AutoRecordResult.Status.VALIDATION_ERROR
                || status == AutoRecordResult.Status.INFRASTRUCTURE_ERROR || status == AutoRecordResult.Status.UNKNOWN_OUTCOME;
    }

    private static byte[] fingerprint(AutoRecordBill bill) {
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream(buffer);
            for (Map.Entry<String, Object> field : AutoRecordProtocol.encode(bill).entrySet()) {
                output.writeUTF(field.getKey());
                Object value = field.getValue();
                if (value instanceof String) { output.writeByte(1); writeText(output, (String) value); }
                else if (value instanceof Integer) { output.writeByte(2); output.writeInt((Integer) value); }
                else if (value instanceof Long) { output.writeByte(3); output.writeLong((Long) value); }
                else if (value instanceof String[]) {
                    output.writeByte(4);
                    String[] array = (String[]) value;
                    output.writeInt(array.length);
                    for (String item : array) {
                        output.writeBoolean(item != null);
                        if (item != null) { writeText(output, item); }
                    }
                } else if (value instanceof int[]) {
                    output.writeByte(5);
                    int[] array = (int[]) value;
                    output.writeInt(array.length);
                    for (int item : array) { output.writeInt(item); }
                } else { throw new IllegalStateException("protocol: unsupported fingerprint type"); }
            }
            output.flush();
            return MessageDigest.getInstance("SHA-256").digest(buffer.toByteArray());
        } catch (IOException | NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("fingerprint: unavailable");
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        output.writeInt(value.length());
        for (int i = 0; i < value.length(); i++) { output.writeChar(value.charAt(i)); }
    }

    private static final class Entry {
        private final byte[] fingerprint;
        private boolean inFlight = true;
        private long completedAt;
        private AutoRecordResult.Status status;
        private Entry(byte[] fingerprint) { this.fingerprint = fingerprint; }
    }
}
