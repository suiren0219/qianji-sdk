package com.qianji.sdk.data;

/**
 * Observed legacy bill type IDs, intentionally retained as integers for unknown future types.
 *
 * <p>Source: original {@code Bill.java:39-81, 583-632}. Predicates mirror those
 * small methods only; they do not assign an income/spend sign to debt principal,
 * refunds, or reimbursement records.</p>
 */
public final class BillTypes {
    public static final int SPEND=0, INCOME=1, TRANSFER=2, CREDIT_REPAYMENT=3;
    public static final int DEBT_COLLECTION=4, REIMBURSABLE=5, DEBT=6, LOAN=7;
    public static final int DEBT_REPAYMENT=9, INTEREST_SPEND=10, INTEREST_INCOME=11;
    public static final int REFUND=20, REIMBURSEMENT=21, REIMBURSEMENT_GROUP=22;
    private BillTypes(){}

    public static boolean isKnown(int type){
        switch(type){
            case SPEND:case INCOME:case TRANSFER:case CREDIT_REPAYMENT:case DEBT_COLLECTION:
            case REIMBURSABLE:case DEBT:case LOAN:case DEBT_REPAYMENT:case INTEREST_SPEND:
            case INTEREST_INCOME:case REFUND:case REIMBURSEMENT:case REIMBURSEMENT_GROUP:return true;
            default:return false;
        }
    }
    public static boolean isAllSpend(int type){return type==SPEND||type==INTEREST_SPEND;}
    public static boolean isAllIncome(int type){return type==INCOME||type==INTEREST_INCOME;}
    public static boolean isAllTransfer(int type){return type==TRANSFER||type==CREDIT_REPAYMENT;}
    public static boolean isDebtType(int type){
        return type==DEBT_COLLECTION||type==DEBT||type==LOAN||type==DEBT_REPAYMENT
                ||type==INTEREST_SPEND||type==INTEREST_INCOME;
    }
    public static boolean needsCategory(int type){
        return type==SPEND||type==INCOME||type==REIMBURSABLE||type==REFUND||type==REIMBURSEMENT;
    }
    /** Original Category.supportByBillType accepts only 0, 1, and 5. */
    public static boolean supportsCategory(int type){return type==SPEND||type==INCOME||type==REIMBURSABLE;}
}
