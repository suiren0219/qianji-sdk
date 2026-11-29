package com.qianji.sdk.data

import java.math.BigDecimal
import java.util.Objects

/**
 * Normalized budget row plus observed display/statistics values.
 *
 * Persisted schema is `user_budget`; see `BudgetDao.createTable:43`. MONEY is
 * SQLite REAL / original Java double, kept in its original major unit via
 * BigDecimal. CREATETIME's epoch-second unit is inferred from neighboring
 * naming, not independently confirmed. TYPE_INFO month is year,month (1-based);
 * year is decimal text. Date-range type encoding is ambiguous.
 */
class Budget private constructor(
    private val budgetId: Long?,
    private val bookId: Long,
    private val userId: String?,
    private val type: Int,
    private val typeInfo: String?,
    private val flag: Int,
    private val categoryId: Long,
    private val createTimeInSec: Long,
    private val money: BigDecimal,
    private val used: BigDecimal,
    private val count: Int,
    private val totalCategoryLimit: BigDecimal,
    private val totalCategoryUsed: BigDecimal,
    private val totalNotBudget: BigDecimal
) {
    fun getBudgetId(): Long? = budgetId
    fun getBookId(): Long = bookId
    fun getUserId(): String? = userId
    fun getType(): Int = type
    fun getTypeInfo(): String? = typeInfo
    fun getFlag(): Int = flag
    fun getCategoryId(): Long = categoryId
    fun getCreateTimeInSec(): Long = createTimeInSec
    fun getMoney(): BigDecimal = money
    fun getUsed(): BigDecimal = used
    fun getCount(): Int = count
    fun getTotalCategoryLimit(): BigDecimal = totalCategoryLimit
    fun getTotalCategoryUsed(): BigDecimal = totalCategoryUsed
    fun getTotalNotBudget(): BigDecimal = totalNotBudget
    fun getLeft(): BigDecimal = Money.subtract(money, used)
    fun isCategoryBudget(): Boolean = flag == FLAG_CATEGORY
    fun isFullBudget(): Boolean = flag == FLAG_FULL
    fun isMonth(): Boolean = type == TYPE_MONTH
    fun isYear(): Boolean = type == TYPE_YEAR
    fun hasSetButDelete(): Boolean = isFullBudget() && money.signum() == 0
    fun hasSetTotalLimit(): Boolean = money.compareTo(totalCategoryLimit) > 0
    fun matches(scope: Scope?): Boolean = scope != null && scope.matchesRecord(bookId, userId)

    class Builder private constructor() {
        private var budgetId: Long? = null
        private var bookId: Long = Scope.DEFAULT_BOOK_ID
        private var categoryId: Long = -1L
        private var createTimeInSec: Long = 0L
        private var userId: String? = null
        private var typeInfo: String? = null
        private var type: Int = TYPE_MONTH
        private var flag: Int = FLAG_CATEGORY
        private var count: Int = 0
        private var money: BigDecimal = BigDecimal.ZERO
        private var used: BigDecimal = BigDecimal.ZERO
        private var totalCategoryLimit: BigDecimal = BigDecimal.ZERO
        private var totalCategoryUsed: BigDecimal = BigDecimal.ZERO
        private var totalNotBudget: BigDecimal = BigDecimal.ZERO

        fun budgetId(v: Long?): Builder = apply { budgetId = v }
        fun bookId(v: Long): Builder = apply { bookId = v }
        fun userId(v: String?): Builder = apply { userId = v }
        fun type(v: Int): Builder = apply { type = v }
        fun typeInfo(v: String?): Builder = apply { typeInfo = v }
        fun flag(v: Int): Builder = apply { flag = v }
        fun categoryId(v: Long): Builder = apply { categoryId = v }
        fun createTimeInSec(v: Long): Builder = apply { createTimeInSec = v }
        fun money(v: BigDecimal?): Builder = apply { money = Objects.requireNonNull(v, "money")!! }
        fun money(v: Double): Builder = apply { money = BigDecimal.valueOf(v) }
        fun used(v: BigDecimal?): Builder = apply { used = Objects.requireNonNull(v, "used")!! }
        fun used(v: Double): Builder = apply { used = BigDecimal.valueOf(v) }
        fun count(v: Int): Builder = apply { count = v }
        fun totalCategoryLimit(v: BigDecimal?): Builder = apply {
            totalCategoryLimit = Objects.requireNonNull(v, "totalCategoryLimit")!!
        }
        fun totalCategoryLimit(v: Double): Builder = apply { totalCategoryLimit = BigDecimal.valueOf(v) }
        fun totalCategoryUsed(v: BigDecimal?): Builder = apply {
            totalCategoryUsed = Objects.requireNonNull(v, "totalCategoryUsed")!!
        }
        fun totalCategoryUsed(v: Double): Builder = apply { totalCategoryUsed = BigDecimal.valueOf(v) }
        fun totalNotBudget(v: BigDecimal?): Builder = apply {
            totalNotBudget = Objects.requireNonNull(v, "totalNotBudget")!!
        }
        fun totalNotBudget(v: Double): Builder = apply { totalNotBudget = BigDecimal.valueOf(v) }
        fun build(): Budget = Budget(
            budgetId, bookId, userId, type, typeInfo, flag, categoryId, createTimeInSec,
            money, used, count, totalCategoryLimit, totalCategoryUsed, totalNotBudget
        )

        companion object {
            @JvmSynthetic
            internal fun create(): Builder = Builder()
        }
    }

    companion object {
        const val FLAG_FULL: Int = 1
        const val FLAG_CATEGORY: Int = 2
        const val TYPE_MONTH: Int = 1
        const val TYPE_YEAR: Int = 2
        const val TYPE_DATE_RANGE: Int = 3

        @JvmStatic
        fun builder(): Builder = Builder.create()
    }
}
