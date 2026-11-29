package com.qianji.sdk.data;

import java.math.BigDecimal;
import java.util.TimeZone;

/**
 * Minimal self-contained usage example; needs only the Java 8 standard library.
 * Compile this package using javac --release 8 and run
 * {@code java -cp <classes> com.qianji.sdk.data.DataExample}.
 */
public final class DataExample {
    private DataExample(){}
    public static void main(String[] args){
        Scope scope=Scope.of("example-user",Scope.DEFAULT_BOOK_ID);
        BudgetPeriod period=BudgetPeriod.month(2026,11);
        TimeRange range=period.toTimeRange(TimeZone.getTimeZone("UTC"),1);
        Bill bill=Bill.builder().billId(42L).bookId(scope.getBookId()).userId(scope.getUserId())
                .timeInSec(range.getStartInSec()).type(BillTypes.SPEND).money(12.50).status(1).build();
        Budget budget=Budget.builder().bookId(scope.getBookId()).userId(scope.getUserId())
                .type(period.getType()).typeInfo(period.toTypeInfo()).flag(Budget.FLAG_FULL)
                .money(new BigDecimal("100.00")).used(bill.getMoney()).build();
        if(!bill.matches(scope)||!budget.matches(scope)||!range.contains(bill.getTimeInSec())){
            throw new IllegalStateException("Scope or period did not match");
        }
        if(budget.getLeft().compareTo(new BigDecimal("87.50"))!=0){
            throw new IllegalStateException("Unexpected budget remainder");
        }
        System.out.println("period="+period.toTypeInfo()+"; money="+bill.getMoney().toPlainString()
                +"; remaining="+budget.getLeft().toPlainString());
    }
}
