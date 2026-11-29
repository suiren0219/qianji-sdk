package com.qianji.sdk.autorecord

import java.math.BigDecimal
import java.util.ArrayList
import java.util.Collections
import java.util.Objects

/**
 * An immutable, validated automatic-recording candidate. Amounts are positive
 * decimal magnitudes; the type describes their direction. Asset names and matcher
 * labels are unresolved hints, never account IDs or executable regular expressions.
 * The host owns confirmation, asset resolution, duplicate detection and persistence.
 *
 * This independent DTO deliberately excludes legacy Parcelable layout, the
 * unidentified legacy boolean, screenshot file access and service/UI behavior.
 * Source labels and node package names do not authenticate a caller. Time text is
 * display-only; timestampMillis is the authoritative UTC epoch timestamp.
 */
class AutoRecordBill private constructor(builder: Builder) {
    private val amount: BigDecimal = AutoRecordChecks.money("amount", builder.amount, true)
    private val type: Int
    private val timestampMillis: Long
    private val sourceApp: String
    private val fee: BigDecimal
    private val description: String?
    private val from: String?
    private val outAsset: String?
    private val inAsset: String?
    private val merchantName: String?
    private val timeText: String?
    private val outAssetMatcher: String?
    private val inAssetMatcher: String?
    private val nodes: List<AutoRecordNode>

    init {
        if (!builder.hasType) throw AutoRecordChecks.invalid("type", "required")
        type = AutoRecordChecks.billType(builder.type)
        if (!builder.hasTimestamp) throw AutoRecordChecks.invalid("timestampMillis", "required")
        timestampMillis = AutoRecordChecks.timestamp(builder.timestampMillis)
        sourceApp = AutoRecordChecks.text("sourceApp", builder.sourceApp, 128, true)!!
        fee = AutoRecordChecks.money("fee", builder.fee, false)
        if (fee.compareTo(amount) > 0) throw AutoRecordChecks.invalid("fee", "must not exceed amount")
        description = AutoRecordChecks.text("description", builder.description, 4096, false)
        from = AutoRecordChecks.text("from", builder.from, 256, false)
        outAsset = AutoRecordChecks.text("outAsset", builder.outAsset, 256, false)
        inAsset = AutoRecordChecks.text("inAsset", builder.inAsset, 256, false)
        merchantName = AutoRecordChecks.text("merchantName", builder.merchantName, 512, false)
        timeText = AutoRecordChecks.text("timeText", builder.timeText, 128, false)
        outAssetMatcher = AutoRecordChecks.text("outAssetMatcher", builder.outAssetMatcher, 512, false)
        inAssetMatcher = AutoRecordChecks.text("inAssetMatcher", builder.inAssetMatcher, 512, false)

        var total = AutoRecordChecks.addText(0, sourceApp)
        total = AutoRecordChecks.addText(total, description)
        total = AutoRecordChecks.addText(total, from)
        total = AutoRecordChecks.addText(total, outAsset)
        total = AutoRecordChecks.addText(total, inAsset)
        total = AutoRecordChecks.addText(total, merchantName)
        total = AutoRecordChecks.addText(total, timeText)
        total = AutoRecordChecks.addText(total, outAssetMatcher)
        total = AutoRecordChecks.addText(total, inAssetMatcher)
        val copy = ArrayList<AutoRecordNode>(builder.nodes.size)
        for (node in builder.nodes) {
            if (node == null) throw AutoRecordChecks.invalid("nodes", "null element")
            if (copy.size >= AutoRecordChecks.MAX_NODES) throw AutoRecordChecks.invalid("nodes", "too many elements")
            total = node.addTextLength(total)
            copy.add(node)
        }
        nodes = Collections.unmodifiableList(copy)
    }

    fun getAmount(): BigDecimal = amount
    fun getType(): Int = type
    fun getTimestampMillis(): Long = timestampMillis
    fun getSourceApp(): String = sourceApp
    fun getFee(): BigDecimal = fee
    fun getDescription(): String? = description
    fun getFrom(): String? = from
    fun getOutAsset(): String? = outAsset
    fun getInAsset(): String? = inAsset
    fun getMerchantName(): String? = merchantName
    fun getTimeText(): String? = timeText
    fun getOutAssetMatcher(): String? = outAssetMatcher
    fun getInAssetMatcher(): String? = inAssetMatcher
    fun getNodes(): List<AutoRecordNode> = nodes

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AutoRecordBill) return false
        return type == other.type && timestampMillis == other.timestampMillis
            && amount == other.amount && fee == other.fee && sourceApp == other.sourceApp
            && description == other.description && from == other.from
            && outAsset == other.outAsset && inAsset == other.inAsset
            && merchantName == other.merchantName && timeText == other.timeText
            && outAssetMatcher == other.outAssetMatcher && inAssetMatcher == other.inAssetMatcher
            && nodes == other.nodes
    }

    override fun hashCode(): Int = Objects.hash(
        amount, type, timestampMillis, sourceApp, fee, description, from, outAsset,
        inAsset, merchantName, timeText, outAssetMatcher, inAssetMatcher, nodes
    )

    /** Omits financial values and caller text to avoid leaking data through logs. */
    override fun toString(): String = "AutoRecordBill{type=$type, nodeCount=${nodes.size}}"

    /** Builds a validated candidate using the source Java Builder API. */
    class Builder private constructor() {
        internal var amount: BigDecimal? = null
        internal var type: Int = 0
        internal var hasType: Boolean = false
        internal var timestampMillis: Long = 0L
        internal var hasTimestamp: Boolean = false
        internal var sourceApp: String? = null
        internal var fee: BigDecimal? = BigDecimal("0.00")
        internal var description: String? = null
        internal var from: String? = null
        internal var outAsset: String? = null
        internal var inAsset: String? = null
        internal var merchantName: String? = null
        internal var timeText: String? = null
        internal var outAssetMatcher: String? = null
        internal var inAssetMatcher: String? = null
        internal val nodes: MutableList<AutoRecordNode?> = ArrayList()

        fun amount(value: BigDecimal?): Builder { amount = value; return this }
        fun type(value: Int): Builder { type = value; hasType = true; return this }
        fun timestampMillis(value: Long): Builder { timestampMillis = value; hasTimestamp = true; return this }
        fun sourceApp(value: String?): Builder { sourceApp = value; return this }
        fun fee(value: BigDecimal?): Builder { fee = value; return this }
        fun description(value: String?): Builder { description = value; return this }
        fun from(value: String?): Builder { from = value; return this }
        fun outAsset(value: String?): Builder { outAsset = value; return this }
        fun inAsset(value: String?): Builder { inAsset = value; return this }
        fun merchantName(value: String?): Builder { merchantName = value; return this }
        fun timeText(value: String?): Builder { timeText = value; return this }
        fun outAssetMatcher(value: String?): Builder { outAssetMatcher = value; return this }
        fun inAssetMatcher(value: String?): Builder { inAssetMatcher = value; return this }

        /** Replaces nodes with a defensive copy, preserving original order and indices. */
        fun nodes(values: List<AutoRecordNode?>?): Builder {
            if (values == null) throw AutoRecordChecks.invalid("nodes", "required list")
            val copy = ArrayList<AutoRecordNode?>()
            for (node in values) {
                if (copy.size >= AutoRecordChecks.MAX_NODES) throw AutoRecordChecks.invalid("nodes", "too many elements")
                if (node == null) throw AutoRecordChecks.invalid("nodes", "null element")
                copy.add(node)
            }
            nodes.clear()
            nodes.addAll(copy)
            return this
        }

        fun addNode(value: AutoRecordNode?): Builder {
            if (value == null) throw AutoRecordChecks.invalid("nodes", "null element")
            if (nodes.size >= AutoRecordChecks.MAX_NODES) throw AutoRecordChecks.invalid("nodes", "too many elements")
            nodes.add(value)
            return this
        }

        /** @throws IllegalArgumentException if required data or limits are invalid */
        fun build(): AutoRecordBill = AutoRecordBill(this)

        companion object {
            @JvmSynthetic
            internal fun create(): Builder = Builder()
        }
    }

    companion object {
        const val TYPE_EXPENSE: Int = 0
        const val TYPE_INCOME: Int = 1
        const val TYPE_TRANSFER: Int = 2
        const val TYPE_CREDIT_REPAYMENT: Int = 3
        const val TYPE_REIMBURSEMENT: Int = 5

        @JvmStatic
        fun builder(): Builder = Builder.create()
    }
}
