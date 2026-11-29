package com.qianji.sdk.data

import java.math.BigDecimal
import java.util.Objects

/**
 * Small verified amount-selection rules requiring explicit source data and currency.
 * Does not reproduce the application's full BillStatItem or budget rollup.
 */
class BillAmounts private constructor() {
    companion object {
        /**
         * Matching order is source, target, base. For a source match, the absolute
         * transfer fee is subtracted. Without a matching currency extra, the
         * original bill amount is returned, even for an unknown requested symbol.
         * Symbol is explicit; the SDK never reads a global base-currency preference.
         */
        @JvmStatic
        fun moneyForStat(
            bill: Bill?,
            values: CurrencyValues?,
            transferFee: BigDecimal?,
            symbol: String?
        ): BigDecimal {
            Objects.requireNonNull(bill, "bill")
            Objects.requireNonNull(transferFee, "transferFee")
            Objects.requireNonNull(symbol, "symbol must be explicit")
            if (values != null) {
                if (symbol == values.getSourceSymbol()) {
                    return Money.subtract(values.getSourceValue(), transferFee!!.abs())
                }
                if (symbol == values.getTargetSymbol()) return values.getTargetValue()
                if (symbol == values.getBaseSymbol()) return values.getBaseValue()
            }
            return bill!!.getMoney()
        }

        /**
         * All values must already use the same source currency. No clamping occurs;
         * over-refunds may produce negative amounts. This does not resolve related
         * bills, detect reimbursement versions, or parse extra JSON.
         */
        @JvmStatic
        fun realMoney(
            sourceStatMoney: BigDecimal?,
            refundTotal: BigDecimal?,
            reimbursedV2Total: BigDecimal?
        ): BigDecimal = Money.subtract(sourceStatMoney, refundTotal, reimbursedV2Total)
    }
}
