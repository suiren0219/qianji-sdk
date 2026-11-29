package com.qianji.sdk.data;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Small, verified amount-selection rules requiring explicit source data and currency.
 * Does not reproduce the application's full BillStatItem or budget rollup.
 */
public final class BillAmounts {
    private BillAmounts(){}
    /**
     * Source: {@code Bill.getValueFromCurrency}, Bill.java:527-547 and getMoneyForStat:1180-1182.
     * Matching order is source, target, base. For a source match, positive fee is
     * subtracted and negative fee added (equivalently subtract abs(fee)); fees
     * supplied here must be in source major units. For a target/base match the
     * stored corresponding value is used. With no matching currency extra, the
     * original MONEY is returned, even if the requested symbol is unknown.
     *
     * <p>Unlike the legacy null-symbol default, symbol must be explicit; the SDK
     * never reads a global base-currency preference. A null CurrencyValues means
     * no extra was decoded, not zero money. Fallback is legacy behavior and does
     * not imply that an exchange conversion succeeded.</p>
     */
    public static BigDecimal moneyForStat(Bill bill,CurrencyValues values,BigDecimal transferFee,String symbol){
        Objects.requireNonNull(bill,"bill");
        Objects.requireNonNull(transferFee,"transferFee");
        Objects.requireNonNull(symbol,"symbol must be explicit");
        if(values!=null){
            if(symbol.equals(values.getSourceSymbol())){return Money.subtract(values.getSourceValue(),transferFee.abs());}
            if(symbol.equals(values.getTargetSymbol())){return values.getTargetValue();}
            if(symbol.equals(values.getBaseSymbol())){return values.getBaseValue();}
        }
        return bill.getMoney();
    }
    /**
     * Explicit counterpart of {@code Bill.getRealMoney}, Bill.java:1198-1204.
     * All three inputs must already be in the SAME source currency. refundTotal
     * is the adapted refund sum; reimbursedV2Total is zero unless V2 reimbursement
     * is present and relevant. The legacy method subtracts V2 only, not old V1
     * reimbursement. No clamping occurs: over-refunds may produce negative amounts.
     * This helper does not resolve related bills, detect V1/V2, or parse extra JSON.
     */
    public static BigDecimal realMoney(BigDecimal sourceStatMoney,BigDecimal refundTotal,BigDecimal reimbursedV2Total){
        return Money.subtract(sourceStatMoney,refundTotal,reimbursedV2Total);
    }
}
