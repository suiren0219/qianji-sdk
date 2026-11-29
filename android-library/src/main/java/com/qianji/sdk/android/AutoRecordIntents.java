package com.qianji.sdk.android;

import android.content.Intent;
import android.os.Bundle;

import com.qianji.sdk.autorecord.AutoRecordBill;
import com.qianji.sdk.autorecord.AutoRecordDispatcher;
import com.qianji.sdk.autorecord.AutoRecordProtocol;
import com.qianji.sdk.autorecord.AutoRecordRequest;
import com.qianji.sdk.autorecord.AutoRecordResult;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Android adapter for the SDK's versioned primitive-extra protocol.
 * The receiving app owns registration, caller verification, consent and persistence.
 * An explicit target package only selects a recipient; it does not authenticate a sender.
 */
public final class AutoRecordIntents {
    private static final String LEGACY_ACTION = "com.mutangtech.qianji.auto.GET_BILL_INFO";
    private static final String[] KEYS = {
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
    };

    private AutoRecordIntents() {}

    /** Builds a candidate Intent without sending it or registering any component. */
    public static Intent createIntent(String targetPackage, AutoRecordBill bill) {
        return create(targetPackage, AutoRecordProtocol.encode(bill));
    }

    /** Builds the same v1 payload plus a required requestId for local host dispatch. */
    public static Intent createRequestIntent(String targetPackage, AutoRecordRequest request) {
        return create(targetPackage, AutoRecordProtocol.encodeRequest(request));
    }

    private static Intent create(String targetPackage, Map<String, Object> extras) {
        if (targetPackage == null || targetPackage.length() > 255
                || !targetPackage.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")) {
            throw new IllegalArgumentException("targetPackage: invalid package name");
        }
        Intent result = new Intent(AutoRecordProtocol.ACTION_RECORD).setPackage(targetPackage);
        for (Map.Entry<String, Object> entry : extras.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) {
                result.putExtra(key, (String) value);
            } else if (value instanceof Integer) {
                result.putExtra(key, ((Integer) value).intValue());
            } else if (value instanceof Long) {
                result.putExtra(key, ((Long) value).longValue());
            } else if (value instanceof String[]) {
                result.putExtra(key, ((String[]) value).clone());
            } else if (value instanceof int[]) {
                result.putExtra(key, ((int[]) value).clone());
            } else {
                throw new IllegalArgumentException("extras: unsupported value type");
            }
        }
        return result;
    }

    /**
     * Decodes the new SDK protocol. The original BillInfo Parcelable is not compatible.
     * Call only after the host has verified its transport and caller: Android may unparcel
     * the entire Bundle while accessing extras, especially on older platform versions.
     */
    public static AutoRecordBill decode(Intent intent) {
        return AutoRecordProtocol.decode(intent == null ? null : intent.getAction(), readExtras(intent));
    }

    /** Strict request decoding; no host callback or storage access occurs. */
    public static AutoRecordRequest decodeRequest(Intent intent) {
        return AutoRecordProtocol.decodeRequest(intent == null ? null : intent.getAction(), readExtras(intent));
    }

    /**
     * Decode and synchronously dispatch on the caller's thread after caller verification.
     * Malformed input returns INVALID_REQUEST without invoking the host. The returned
     * value is local only, never a broadcast acknowledgement. Registration, background
     * scheduling and confirmation UI remain the host's responsibility.
     */
    public static AutoRecordResult handle(Intent intent, AutoRecordDispatcher dispatcher) {
        Objects.requireNonNull(dispatcher, "dispatcher");
        AutoRecordRequest request;
        try {
            request = decodeRequest(intent);
        } catch (IllegalArgumentException invalid) {
            return AutoRecordResult.of(AutoRecordResult.Status.INVALID_REQUEST);
        }
        return dispatcher.dispatch(request);
    }

    @SuppressWarnings("deprecation")
    private static Map<String, Object> readExtras(Intent intent) {
        if (intent == null) { throw new IllegalArgumentException("intent: required"); }
        String action = intent.getAction();
        if (LEGACY_ACTION.equals(action)) {
            throw new IllegalArgumentException("action: legacy Parcelable protocol is unsupported");
        }
        if (!AutoRecordProtocol.ACTION_RECORD.equals(action)) {
            throw new IllegalArgumentException("action: unsupported action");
        }
        Map<String, Object> values = new LinkedHashMap<>();
        try {
            Bundle extras = intent.getExtras();
            if (extras != null) {
                for (String key : KEYS) {
                    if (extras.containsKey(key)) {
                        Object value = extras.get(key);
                        if (value != null && !(value instanceof String)
                                && !(value instanceof Integer) && !(value instanceof Long)
                                && !(value instanceof String[]) && !(value instanceof int[])) {
                            throw new IllegalArgumentException("extras: unsupported value type");
                        }
                        values.put(key, value);
                    }
                }
            }
        } catch (RuntimeException failure) {
            // Do not echo source text, arbitrary exception messages or parcel contents.
            throw new IllegalArgumentException("extras: invalid primitive bundle");
        }
        return values;
    }
}
