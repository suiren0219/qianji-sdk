package com.qianji.sdk.autorecord;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Versioned primitive transport for caller-supplied recording candidates.
 * This codec has no Android, storage, network or component-registration dependency.
 *
 * <p>The five required extras are version (Integer), amount (decimal String), type
 * (Integer), timestampMillis (Long), and sourceApp (String). Fee is an optional
 * decimal String, defaulting to 0.00. All other scalar extras are nullable Strings.
 * Decimal strings must be unsigned, contain no exponent/grouping/whitespace/leading
 * zeros, and have at most two fractional digits. Values are not silently rounded.
 *
 * <p>Nodes use seven parallel arrays: five String[] arrays and two int[] arrays.
 * They must be all absent or all present with equal length, at most 256. Nullable
 * node text/content-description/package entries are permitted; class/view entries
 * are nonnull. At least one text/content-description entry must be nonblank per node.
 * The DTOs also enforce field lengths and a combined text limit of 32768 UTF-16 units.
 *
 * <p>Only this SDK action and version are decoded. The old
 * {@code com.mutangtech.qianji.auto.GET_BILL_INFO} action with its {@code billInfo}
 * Parcelable requires the original binary class name and parcel layout; renaming
 * that class cannot preserve compatibility. This SDK supplies no shadow legacy
 * classes. A host that owns such objects must explicitly translate their fields.
 *
 * <p>Unrecognized keys are ignored, never coerced or evaluated. This is validation
 * of a payload, not sender authentication, replay prevention or permission to save.
 * Keep receivers non-exported for in-app use; cross-app hosts must choose and verify
 * an authenticated transport before inspecting extras. Explicit target packages and
 * source labels alone do not establish sender identity.
 */
public final class AutoRecordProtocol {
    public static final String ACTION_RECORD = "com.qianji.sdk.autorecord.RECORD";
    public static final int VERSION = 1;

    public static final String EXTRA_REQUEST_ID = "requestId";
    public static final String EXTRA_VERSION = "version";
    public static final String EXTRA_AMOUNT = "amount";
    public static final String EXTRA_TYPE = "type";
    public static final String EXTRA_TIMESTAMP_MILLIS = "timestampMillis";
    public static final String EXTRA_SOURCE_APP = "sourceApp";
    public static final String EXTRA_DESCRIPTION = "description";
    public static final String EXTRA_FROM = "from";
    public static final String EXTRA_OUT_ASSET = "outAsset";
    public static final String EXTRA_IN_ASSET = "inAsset";
    public static final String EXTRA_MERCHANT_NAME = "merchantName";
    public static final String EXTRA_TIME_TEXT = "timeText";
    public static final String EXTRA_OUT_ASSET_MATCHER = "outAssetMatcher";
    public static final String EXTRA_IN_ASSET_MATCHER = "inAssetMatcher";
    public static final String EXTRA_FEE = "fee";
    public static final String EXTRA_NODE_CLASS_NAMES = "nodeClassNames";
    public static final String EXTRA_NODE_VIEW_IDS = "nodeViewIds";
    public static final String EXTRA_NODE_TEXTS = "nodeTexts";
    public static final String EXTRA_NODE_CONTENT_DESCRIPTIONS = "nodeContentDescriptions";
    public static final String EXTRA_NODE_DEPTHS = "nodeDepths";
    public static final String EXTRA_NODE_INDICES = "nodeIndices";
    public static final String EXTRA_NODE_PACKAGE_NAMES = "nodePackageNames";

    private static final String[] NODE_KEYS = {
        EXTRA_NODE_CLASS_NAMES, EXTRA_NODE_VIEW_IDS, EXTRA_NODE_TEXTS,
        EXTRA_NODE_CONTENT_DESCRIPTIONS, EXTRA_NODE_DEPTHS, EXTRA_NODE_INDICES,
        EXTRA_NODE_PACKAGE_NAMES
    };

    private AutoRecordProtocol() {
    }

    /**
     * Returns a new map containing only String/Integer/Long/String[]/int[] values.
     * Optional null strings and empty node lists are omitted. The map is unmodifiable;
     * its arrays are fresh transport snapshots and may be mutated without changing
     * the original bill. No broadcast is sent.
     *
     * @throws IllegalArgumentException when bill is null
     */
    public static Map<String, Object> encode(AutoRecordBill bill) {
        if (bill == null) {
            throw AutoRecordChecks.invalid("bill", "required");
        }
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(EXTRA_VERSION, VERSION);
        values.put(EXTRA_AMOUNT, bill.getAmount().toPlainString());
        values.put(EXTRA_TYPE, bill.getType());
        values.put(EXTRA_TIMESTAMP_MILLIS, bill.getTimestampMillis());
        values.put(EXTRA_SOURCE_APP, bill.getSourceApp());
        values.put(EXTRA_FEE, bill.getFee().toPlainString());
        putText(values, EXTRA_DESCRIPTION, bill.getDescription());
        putText(values, EXTRA_FROM, bill.getFrom());
        putText(values, EXTRA_OUT_ASSET, bill.getOutAsset());
        putText(values, EXTRA_IN_ASSET, bill.getInAsset());
        putText(values, EXTRA_MERCHANT_NAME, bill.getMerchantName());
        putText(values, EXTRA_TIME_TEXT, bill.getTimeText());
        putText(values, EXTRA_OUT_ASSET_MATCHER, bill.getOutAssetMatcher());
        putText(values, EXTRA_IN_ASSET_MATCHER, bill.getInAssetMatcher());

        int count = bill.getNodes().size();
        if (count != 0) {
            String[] classNames = new String[count];
            String[] viewIds = new String[count];
            String[] texts = new String[count];
            String[] descriptions = new String[count];
            int[] depths = new int[count];
            int[] indices = new int[count];
            String[] packages = new String[count];
            for (int i = 0; i < count; i++) {
                AutoRecordNode node = bill.getNodes().get(i);
                classNames[i] = node.getClassName();
                viewIds[i] = node.getViewId();
                texts[i] = node.getText();
                descriptions[i] = node.getContentDescription();
                depths[i] = node.getDepth();
                indices[i] = node.getIndex();
                packages[i] = node.getPackageName();
            }
            values.put(EXTRA_NODE_CLASS_NAMES, classNames);
            values.put(EXTRA_NODE_VIEW_IDS, viewIds);
            values.put(EXTRA_NODE_TEXTS, texts);
            values.put(EXTRA_NODE_CONTENT_DESCRIPTIONS, descriptions);
            values.put(EXTRA_NODE_DEPTHS, depths);
            values.put(EXTRA_NODE_INDICES, indices);
            values.put(EXTRA_NODE_PACKAGE_NAMES, packages);
        }
        return Collections.unmodifiableMap(values);
    }

    /**
     * Strictly decodes recognized fields without numeric or string type coercion.
     * Missing required fields, partial arrays and unsupported action/version fail
     * with IllegalArgumentException. Errors identify fields without echoing values.
     * Timestamp is UTC epoch milliseconds in [0, 253402300799999]. Amount is in
     * (0, 9999999999.99]; fee is in [0, amount]. Type is one of 0, 1, 2, 3, 5.
     */
    public static AutoRecordBill decode(String action, Map<String, ?> extras) {
        if (!ACTION_RECORD.equals(action)) {
            throw AutoRecordChecks.invalid("action", "unsupported action");
        }
        if (extras == null) {
            throw AutoRecordChecks.invalid("extras", "required");
        }
        if (required(extras, EXTRA_VERSION, Integer.class) != VERSION) {
            throw AutoRecordChecks.invalid(EXTRA_VERSION, "unsupported version");
        }
        AutoRecordBill.Builder builder = AutoRecordBill.builder()
                .amount(decimal(extras, EXTRA_AMOUNT))
                .type(required(extras, EXTRA_TYPE, Integer.class))
                .timestampMillis(required(extras, EXTRA_TIMESTAMP_MILLIS, Long.class))
                .sourceApp(required(extras, EXTRA_SOURCE_APP, String.class))
                .description(optionalText(extras, EXTRA_DESCRIPTION))
                .from(optionalText(extras, EXTRA_FROM))
                .outAsset(optionalText(extras, EXTRA_OUT_ASSET))
                .inAsset(optionalText(extras, EXTRA_IN_ASSET))
                .merchantName(optionalText(extras, EXTRA_MERCHANT_NAME))
                .timeText(optionalText(extras, EXTRA_TIME_TEXT))
                .outAssetMatcher(optionalText(extras, EXTRA_OUT_ASSET_MATCHER))
                .inAssetMatcher(optionalText(extras, EXTRA_IN_ASSET_MATCHER));
        if (extras.containsKey(EXTRA_FEE)) {
            builder.fee(decimal(extras, EXTRA_FEE));
        }
        decodeNodes(extras, builder);
        return builder.build();
    }

    /**
     * Encodes a request using the v1 candidate format plus requestId. Existing v1
     * bill decoders may ignore the ID; request decoders require it. No credentials
     * or acknowledgement channels are carried in this envelope.
     */
    public static Map<String, Object> encodeRequest(AutoRecordRequest request) {
        if (request == null) { throw AutoRecordChecks.invalid("request", "required"); }
        Map<String, Object> values = new LinkedHashMap<>(encode(request.getBill()));
        values.put(EXTRA_REQUEST_ID, request.getRequestId());
        return Collections.unmodifiableMap(values);
    }

    /** Strict request decoding, including ID validation, with no host invocation. */
    public static AutoRecordRequest decodeRequest(String action, Map<String, ?> extras) {
        AutoRecordBill bill = decode(action, extras);
        return new AutoRecordRequest(required(extras, EXTRA_REQUEST_ID, String.class), bill);
    }

    private static void decodeNodes(Map<String, ?> extras, AutoRecordBill.Builder builder) {
        int present = 0;
        for (String key : NODE_KEYS) {
            if (extras.containsKey(key)) { present++; }
        }
        if (present == 0) { return; }
        if (present != NODE_KEYS.length) {
            throw AutoRecordChecks.invalid("nodes", "all seven arrays required");
        }
        String[] classNames = required(extras, EXTRA_NODE_CLASS_NAMES, String[].class);
        int count = classNames.length;
        if (count > AutoRecordChecks.MAX_NODES) {
            throw AutoRecordChecks.invalid("nodes", "too many elements");
        }
        String[] viewIds = required(extras, EXTRA_NODE_VIEW_IDS, String[].class);
        String[] texts = required(extras, EXTRA_NODE_TEXTS, String[].class);
        String[] descriptions = required(extras, EXTRA_NODE_CONTENT_DESCRIPTIONS, String[].class);
        int[] depths = required(extras, EXTRA_NODE_DEPTHS, int[].class);
        int[] indices = required(extras, EXTRA_NODE_INDICES, int[].class);
        String[] packages = required(extras, EXTRA_NODE_PACKAGE_NAMES, String[].class);
        if (viewIds.length != count || texts.length != count || descriptions.length != count
                || depths.length != count || indices.length != count || packages.length != count) {
            throw AutoRecordChecks.invalid("nodes", "array lengths must match");
        }
        for (int i = 0; i < count; i++) {
            builder.addNode(new AutoRecordNode(classNames[i], viewIds[i], texts[i],
                    descriptions[i], depths[i], indices[i], packages[i]));
        }
    }

    private static BigDecimal decimal(Map<String, ?> extras, String key) {
        String value = required(extras, key, String.class);
        if (value.length() > 13 || !value.matches("(?:0|[1-9][0-9]{0,9})(?:\\.[0-9]{1,2})?")) {
            throw AutoRecordChecks.invalid(key, "invalid decimal format");
        }
        return new BigDecimal(value);
    }

    private static <T> T required(Map<String, ?> extras, String key, Class<T> expected) {
        Object value = extras.get(key);
        if (!expected.isInstance(value)) {
            throw AutoRecordChecks.invalid(key, "required value has wrong type or is missing");
        }
        return expected.cast(value);
    }

    private static String optionalText(Map<String, ?> extras, String key) {
        Object value = extras.get(key);
        if (value != null && !(value instanceof String)) {
            throw AutoRecordChecks.invalid(key, "expected string");
        }
        return (String) value;
    }

    private static void putText(Map<String, Object> values, String key, String value) {
        if (value != null) { values.put(key, value); }
    }
}
