package com.qianji.sdk.data

import java.math.BigDecimal

/**
 * Normalized ledger-bill row. No Android, JSON, account, network, or database behavior.
 *
 * Source table `user_bill`, see `BillDao.java:85`. TIME, updatetime, and createtime
 * are epoch seconds, confirmed by Bill.timeInSec and display conversions in
 * `Bill.java:103-160,751,1244-1247`. SQLite MONEY is REAL / original Java double;
 * this API preserves major units as BigDecimal, not integer minor units.
 * extraJson and imagesJson remain opaque. Status 0 is soft-deleted, 1 normal,
 * 2 pending sync (`Bill.java:71-74`).
 */
class Bill private constructor(
    private val rowId: Long?,
    private val billId: Long,
    private val userId: String?,
    private val timeInSec: Long,
    private val type: Int,
    private val remark: String?,
    private val money: BigDecimal,
    private val status: Int,
    private val categoryId: Long,
    private val imagesJson: String?,
    private val payType: Int,
    private val updateTimeInSec: Long,
    private val createTimeInSec: Long,
    private val platform: Int,
    private val assetId: Long,
    private val fromId: Long,
    private val targetId: Long,
    private val extraJson: String?,
    private val descInfo: String?,
    private val bookId: Long,
    private val username: String?,
    private val fromAccount: String?,
    private val targetAccount: String?,
    private val importPackId: Long,
    private val bookName: String?
) {
    fun getRowId(): Long? = rowId
    fun getBillId(): Long = billId
    fun getUserId(): String? = userId
    fun getTimeInSec(): Long = timeInSec
    fun getType(): Int = type
    fun getRemark(): String? = remark
    fun getMoney(): BigDecimal = money
    fun getStatus(): Int = status
    fun getCategoryId(): Long = categoryId
    fun getImagesJson(): String? = imagesJson
    fun getPayType(): Int = payType
    fun getUpdateTimeInSec(): Long = updateTimeInSec
    fun getCreateTimeInSec(): Long = createTimeInSec
    fun getPlatform(): Int = platform
    fun getAssetId(): Long = assetId
    fun getFromId(): Long = fromId
    fun getTargetId(): Long = targetId
    fun getExtraJson(): String? = extraJson
    fun getDescInfo(): String? = descInfo
    fun getBookId(): Long = bookId
    fun getUsername(): String? = username
    fun getFromAccount(): String? = fromAccount
    fun getTargetAccount(): String? = targetAccount
    fun getImportPackId(): Long = importPackId
    fun getBookName(): String? = bookName
    fun isSoftDeleted(): Boolean = status == 0
    fun isActive(): Boolean = status != 0
    fun matches(scope: Scope?): Boolean = scope != null && scope.matchesRecord(bookId, userId)

    class Builder private constructor() {
        private var rowId: Long? = null
        private var billId: Long = 0L
        private var timeInSec: Long = 0L
        private var updateTimeInSec: Long = 0L
        private var createTimeInSec: Long = 0L
        private var categoryId: Long = -1L
        private var assetId: Long = -1L
        private var fromId: Long = -1L
        private var targetId: Long = -1L
        private var bookId: Long = Scope.DEFAULT_BOOK_ID
        private var importPackId: Long = 0L
        private var type: Int = 0
        private var status: Int = 1
        private var payType: Int = 0
        private var platform: Int = 0
        private var userId: String? = null
        private var remark: String? = null
        private var imagesJson: String? = null
        private var extraJson: String? = null
        private var descInfo: String? = null
        private var username: String? = null
        private var fromAccount: String? = null
        private var targetAccount: String? = null
        private var bookName: String? = null
        private var money: BigDecimal = BigDecimal.ZERO

        fun rowId(v: Long?): Builder = apply { rowId = v }
        fun billId(v: Long): Builder = apply { billId = v }
        fun userId(v: String?): Builder = apply { userId = v }
        fun timeInSec(v: Long): Builder = apply { timeInSec = v }
        fun type(v: Int): Builder = apply { type = v }
        fun remark(v: String?): Builder = apply { remark = v }
        fun money(v: BigDecimal?): Builder = apply {
            money = java.util.Objects.requireNonNull(v, "money")!!
        }
        /** Accepts original major-unit MONEY; no implicit ×100 conversion. */
        fun money(v: Double): Builder = apply { money = BigDecimal.valueOf(v) }
        fun status(v: Int): Builder = apply { status = v }
        fun categoryId(v: Long): Builder = apply { categoryId = v }
        fun imagesJson(v: String?): Builder = apply { imagesJson = v }
        fun payType(v: Int): Builder = apply { payType = v }
        fun updateTimeInSec(v: Long): Builder = apply { updateTimeInSec = v }
        fun createTimeInSec(v: Long): Builder = apply { createTimeInSec = v }
        fun platform(v: Int): Builder = apply { platform = v }
        fun assetId(v: Long): Builder = apply { assetId = v }
        fun fromId(v: Long): Builder = apply { fromId = v }
        fun targetId(v: Long): Builder = apply { targetId = v }
        fun extraJson(v: String?): Builder = apply { extraJson = v }
        fun descInfo(v: String?): Builder = apply { descInfo = v }
        fun bookId(v: Long): Builder = apply { bookId = v }
        fun username(v: String?): Builder = apply { username = v }
        fun fromAccount(v: String?): Builder = apply { fromAccount = v }
        fun targetAccount(v: String?): Builder = apply { targetAccount = v }
        fun importPackId(v: Long): Builder = apply { importPackId = v }
        fun bookName(v: String?): Builder = apply { bookName = v }
        fun build(): Bill = Bill(
            rowId, billId, userId, timeInSec, type, remark, money, status, categoryId,
            imagesJson, payType, updateTimeInSec, createTimeInSec, platform, assetId,
            fromId, targetId, extraJson, descInfo, bookId, username, fromAccount,
            targetAccount, importPackId, bookName
        )

        companion object {
            @JvmSynthetic
            internal fun create(): Builder = Builder()
        }
    }

    companion object {
        @JvmStatic
        fun builder(): Builder = Builder.create()
    }
}
