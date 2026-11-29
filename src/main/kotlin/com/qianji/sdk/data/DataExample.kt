package com.qianji.sdk.data

import java.math.BigDecimal
import java.util.TimeZone

/**
 * Minimal self-contained usage example. Run the compiled Kotlin SDK with its
 * runtime on the classpath using `com.qianji.sdk.data.DataExample`.
 */
class DataExample private constructor() {
    companion object {
        @JvmStatic
        fun main(args: Array<String?>?) {
            val scope = Scope.of("example-user", Scope.DEFAULT_BOOK_ID)
            val period = BudgetPeriod.month(2026, 11)
            val range = period.toTimeRange(TimeZone.getTimeZone("UTC"), 1)
            val bill = Bill.builder().billId(42L).bookId(scope.getBookId()).userId(scope.getUserId())
                .timeInSec(range.getStartInSec()).type(BillTypes.SPEND).money(12.50).status(1).build()
            val budget = Budget.builder().bookId(scope.getBookId()).userId(scope.getUserId())
                .type(period.getType()).typeInfo(period.toTypeInfo()).flag(Budget.FLAG_FULL)
                .money(BigDecimal("100.00")).used(bill.getMoney()).build()
            if (!bill.matches(scope) || !budget.matches(scope) || !range.contains(bill.getTimeInSec())) {
                throw IllegalStateException("Scope or period did not match")
            }
            if (budget.getLeft().compareTo(BigDecimal("87.50")) != 0) {
                throw IllegalStateException("Unexpected budget remainder")
            }
            System.out.println(
                "period=" + period.toTypeInfo() + "; money=" + bill.getMoney().toPlainString() +
                    "; remaining=" + budget.getLeft().toPlainString()
            )
        }
    }
}
