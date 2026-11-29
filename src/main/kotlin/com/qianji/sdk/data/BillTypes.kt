package com.qianji.sdk.data

/**
 * Observed legacy bill type IDs, retained as integers for unknown future types.
 * Source: original `Bill.java:39-81,583-632`. Predicates mirror those small
 * methods only; they do not assign an income/spend sign to debt principal,
 * refunds, or reimbursement records.
 */
class BillTypes private constructor() {
    companion object {
        const val SPEND: Int = 0
        const val INCOME: Int = 1
        const val TRANSFER: Int = 2
        const val CREDIT_REPAYMENT: Int = 3
        const val DEBT_COLLECTION: Int = 4
        const val REIMBURSABLE: Int = 5
        const val DEBT: Int = 6
        const val LOAN: Int = 7
        const val DEBT_REPAYMENT: Int = 9
        const val INTEREST_SPEND: Int = 10
        const val INTEREST_INCOME: Int = 11
        const val REFUND: Int = 20
        const val REIMBURSEMENT: Int = 21
        const val REIMBURSEMENT_GROUP: Int = 22

        @JvmStatic
        fun isKnown(type: Int): Boolean = when (type) {
            SPEND, INCOME, TRANSFER, CREDIT_REPAYMENT, DEBT_COLLECTION,
            REIMBURSABLE, DEBT, LOAN, DEBT_REPAYMENT, INTEREST_SPEND,
            INTEREST_INCOME, REFUND, REIMBURSEMENT, REIMBURSEMENT_GROUP -> true
            else -> false
        }

        @JvmStatic
        fun isAllSpend(type: Int): Boolean = type == SPEND || type == INTEREST_SPEND

        @JvmStatic
        fun isAllIncome(type: Int): Boolean = type == INCOME || type == INTEREST_INCOME

        @JvmStatic
        fun isAllTransfer(type: Int): Boolean = type == TRANSFER || type == CREDIT_REPAYMENT

        @JvmStatic
        fun isDebtType(type: Int): Boolean =
            type == DEBT_COLLECTION || type == DEBT || type == LOAN ||
                type == DEBT_REPAYMENT || type == INTEREST_SPEND || type == INTEREST_INCOME

        @JvmStatic
        fun needsCategory(type: Int): Boolean =
            type == SPEND || type == INCOME || type == REIMBURSABLE ||
                type == REFUND || type == REIMBURSEMENT

        /** Original Category.supportByBillType accepts only 0, 1, and 5. */
        @JvmStatic
        fun supportsCategory(type: Int): Boolean = type == SPEND || type == INCOME || type == REIMBURSABLE
    }
}
