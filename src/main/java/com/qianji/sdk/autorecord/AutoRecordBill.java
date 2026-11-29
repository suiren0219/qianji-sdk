package com.qianji.sdk.autorecord;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * An immutable, validated automatic-recording candidate. Amounts are positive
 * decimal magnitudes; the type describes their direction. Asset names and matcher
 * labels are unresolved hints, never account IDs or executable regular expressions.
 * The host owns confirmation, asset resolution, duplicate detection and persistence.
 *
 * <p>This independent DTO deliberately excludes legacy Parcelable layout, the
 * unidentified legacy boolean, screenshot file access and service/UI behavior.
 * Source labels and node package names do not authenticate a caller. Time text is
 * display-only; {@code timestampMillis} is the authoritative UTC epoch timestamp.
 */
public final class AutoRecordBill {
    public static final int TYPE_EXPENSE = 0;
    public static final int TYPE_INCOME = 1;
    public static final int TYPE_TRANSFER = 2;
    public static final int TYPE_CREDIT_REPAYMENT = 3;
    public static final int TYPE_REIMBURSEMENT = 5;

    private final BigDecimal amount;
    private final int type;
    private final long timestampMillis;
    private final String sourceApp;
    private final BigDecimal fee;
    private final String description;
    private final String from;
    private final String outAsset;
    private final String inAsset;
    private final String merchantName;
    private final String timeText;
    private final String outAssetMatcher;
    private final String inAssetMatcher;
    private final List<AutoRecordNode> nodes;

    private AutoRecordBill(Builder builder) {
        amount = AutoRecordChecks.money("amount", builder.amount, true);
        if (!builder.hasType) {
            throw AutoRecordChecks.invalid("type", "required");
        }
        type = AutoRecordChecks.billType(builder.type);
        if (!builder.hasTimestamp) {
            throw AutoRecordChecks.invalid("timestampMillis", "required");
        }
        timestampMillis = AutoRecordChecks.timestamp(builder.timestampMillis);
        sourceApp = AutoRecordChecks.text("sourceApp", builder.sourceApp, 128, true);
        fee = AutoRecordChecks.money("fee", builder.fee, false);
        if (fee.compareTo(amount) > 0) {
            throw AutoRecordChecks.invalid("fee", "must not exceed amount");
        }
        description = AutoRecordChecks.text("description", builder.description, 4096, false);
        from = AutoRecordChecks.text("from", builder.from, 256, false);
        outAsset = AutoRecordChecks.text("outAsset", builder.outAsset, 256, false);
        inAsset = AutoRecordChecks.text("inAsset", builder.inAsset, 256, false);
        merchantName = AutoRecordChecks.text("merchantName", builder.merchantName, 512, false);
        timeText = AutoRecordChecks.text("timeText", builder.timeText, 128, false);
        outAssetMatcher = AutoRecordChecks.text("outAssetMatcher", builder.outAssetMatcher, 512, false);
        inAssetMatcher = AutoRecordChecks.text("inAssetMatcher", builder.inAssetMatcher, 512, false);

        int total = AutoRecordChecks.addText(0, sourceApp);
        total = AutoRecordChecks.addText(total, description);
        total = AutoRecordChecks.addText(total, from);
        total = AutoRecordChecks.addText(total, outAsset);
        total = AutoRecordChecks.addText(total, inAsset);
        total = AutoRecordChecks.addText(total, merchantName);
        total = AutoRecordChecks.addText(total, timeText);
        total = AutoRecordChecks.addText(total, outAssetMatcher);
        total = AutoRecordChecks.addText(total, inAssetMatcher);
        List<AutoRecordNode> copy = new ArrayList<>(builder.nodes.size());
        for (AutoRecordNode node : builder.nodes) {
            if (node == null) {
                throw AutoRecordChecks.invalid("nodes", "null element");
            }
            if (copy.size() >= AutoRecordChecks.MAX_NODES) {
                throw AutoRecordChecks.invalid("nodes", "too many elements");
            }
            total = node.addTextLength(total);
            copy.add(node);
        }
        nodes = Collections.unmodifiableList(copy);
    }

    public static Builder builder() { return new Builder(); }

    public BigDecimal getAmount() { return amount; }
    public int getType() { return type; }
    public long getTimestampMillis() { return timestampMillis; }
    public String getSourceApp() { return sourceApp; }
    public BigDecimal getFee() { return fee; }
    public String getDescription() { return description; }
    public String getFrom() { return from; }
    public String getOutAsset() { return outAsset; }
    public String getInAsset() { return inAsset; }
    public String getMerchantName() { return merchantName; }
    public String getTimeText() { return timeText; }
    public String getOutAssetMatcher() { return outAssetMatcher; }
    public String getInAssetMatcher() { return inAssetMatcher; }
    public List<AutoRecordNode> getNodes() { return nodes; }

    @Override
    public boolean equals(Object other) {
        if (this == other) { return true; }
        if (!(other instanceof AutoRecordBill)) { return false; }
        AutoRecordBill bill = (AutoRecordBill) other;
        return type == bill.type && timestampMillis == bill.timestampMillis
                && amount.equals(bill.amount) && fee.equals(bill.fee)
                && sourceApp.equals(bill.sourceApp)
                && Objects.equals(description, bill.description)
                && Objects.equals(from, bill.from)
                && Objects.equals(outAsset, bill.outAsset)
                && Objects.equals(inAsset, bill.inAsset)
                && Objects.equals(merchantName, bill.merchantName)
                && Objects.equals(timeText, bill.timeText)
                && Objects.equals(outAssetMatcher, bill.outAssetMatcher)
                && Objects.equals(inAssetMatcher, bill.inAssetMatcher)
                && nodes.equals(bill.nodes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(amount, type, timestampMillis, sourceApp, fee, description,
                from, outAsset, inAsset, merchantName, timeText, outAssetMatcher,
                inAssetMatcher, nodes);
    }

    /** Omits financial values and caller text to avoid leaking data through logs. */
    @Override
    public String toString() {
        return "AutoRecordBill{type=" + type + ", nodeCount=" + nodes.size() + "}";
    }

    /**
     * Builds a candidate. Amount, type, timestamp and source must be explicitly set.
     * Epoch zero and expense type zero are accepted only when explicitly supplied.
     * Fee defaults to 0.00, strings to null and nodes to an empty list. All validation
     * is completed by {@link #build()}; collection setters also enforce size/null limits.
     */
    public static final class Builder {
        private BigDecimal amount;
        private int type;
        private boolean hasType;
        private long timestampMillis;
        private boolean hasTimestamp;
        private String sourceApp;
        private BigDecimal fee = new BigDecimal("0.00");
        private String description;
        private String from;
        private String outAsset;
        private String inAsset;
        private String merchantName;
        private String timeText;
        private String outAssetMatcher;
        private String inAssetMatcher;
        private final List<AutoRecordNode> nodes = new ArrayList<>();

        private Builder() {
        }

        public Builder amount(BigDecimal value) { amount = value; return this; }
        public Builder type(int value) { type = value; hasType = true; return this; }
        public Builder timestampMillis(long value) {
            timestampMillis = value;
            hasTimestamp = true;
            return this;
        }
        public Builder sourceApp(String value) { sourceApp = value; return this; }
        public Builder fee(BigDecimal value) { fee = value; return this; }
        public Builder description(String value) { description = value; return this; }
        public Builder from(String value) { from = value; return this; }
        public Builder outAsset(String value) { outAsset = value; return this; }
        public Builder inAsset(String value) { inAsset = value; return this; }
        public Builder merchantName(String value) { merchantName = value; return this; }
        public Builder timeText(String value) { timeText = value; return this; }
        public Builder outAssetMatcher(String value) { outAssetMatcher = value; return this; }
        public Builder inAssetMatcher(String value) { inAssetMatcher = value; return this; }

        /** Replaces nodes with a defensive copy, preserving original order and indices. */
        public Builder nodes(List<AutoRecordNode> values) {
            if (values == null) {
                throw AutoRecordChecks.invalid("nodes", "required list");
            }
            List<AutoRecordNode> copy = new ArrayList<>();
            for (AutoRecordNode node : values) {
                if (copy.size() >= AutoRecordChecks.MAX_NODES) {
                    throw AutoRecordChecks.invalid("nodes", "too many elements");
                }
                if (node == null) {
                    throw AutoRecordChecks.invalid("nodes", "null element");
                }
                copy.add(node);
            }
            nodes.clear();
            nodes.addAll(copy);
            return this;
        }

        public Builder addNode(AutoRecordNode value) {
            if (value == null) {
                throw AutoRecordChecks.invalid("nodes", "null element");
            }
            if (nodes.size() >= AutoRecordChecks.MAX_NODES) {
                throw AutoRecordChecks.invalid("nodes", "too many elements");
            }
            nodes.add(value);
            return this;
        }

        /** @throws IllegalArgumentException if required data or limits are invalid */
        public AutoRecordBill build() { return new AutoRecordBill(this); }
    }
}
