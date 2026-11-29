package com.qianji.sdk.data;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Normalized budget row plus observed display/statistics values.
 *
 * <p>Persisted schema is {@code user_budget}; see original BudgetDao.createTable
 * at {@code BudgetDao.java:43}. MONEY is SQLite REAL / original Java double and is
 * kept in its original major unit via BigDecimal; no minor-unit scale is assumed.
 * CREATETIME's epoch-second unit is inferred from neighboring model naming, not
 * independently confirmed for this table. TYPE_INFO month is {@code year,month}
 * (month is 1-based); year is decimal text. Date-range type encoding is ambiguous.</p>
 */
public final class Budget {
    public static final int FLAG_FULL=1, FLAG_CATEGORY=2;
    public static final int TYPE_MONTH=1, TYPE_YEAR=2, TYPE_DATE_RANGE=3;
    private final Long budgetId;
    private final long bookId,categoryId,createTimeInSec;
    private final String userId,typeInfo;
    private final int type,flag,count;
    private final BigDecimal money,used,totalCategoryLimit,totalCategoryUsed,totalNotBudget;
    private Budget(Builder b){
        budgetId=b.budgetId;bookId=b.bookId;userId=b.userId;type=b.type;typeInfo=b.typeInfo;flag=b.flag;
        categoryId=b.categoryId;createTimeInSec=b.createTimeInSec;money=b.money;used=b.used;count=b.count;
        totalCategoryLimit=b.totalCategoryLimit;totalCategoryUsed=b.totalCategoryUsed;totalNotBudget=b.totalNotBudget;
    }
    public static Builder builder(){return new Builder();}
    public Long getBudgetId(){return budgetId;} public long getBookId(){return bookId;} public String getUserId(){return userId;}
    public int getType(){return type;} public String getTypeInfo(){return typeInfo;} public int getFlag(){return flag;}
    public long getCategoryId(){return categoryId;} public long getCreateTimeInSec(){return createTimeInSec;}
    public BigDecimal getMoney(){return money;} public BigDecimal getUsed(){return used;} public int getCount(){return count;}
    public BigDecimal getTotalCategoryLimit(){return totalCategoryLimit;} public BigDecimal getTotalCategoryUsed(){return totalCategoryUsed;}
    public BigDecimal getTotalNotBudget(){return totalNotBudget;}
    public BigDecimal getLeft(){return Money.subtract(money,used);}
    public boolean isCategoryBudget(){return flag==FLAG_CATEGORY;} public boolean isFullBudget(){return flag==FLAG_FULL;}
    public boolean isMonth(){return type==TYPE_MONTH;} public boolean isYear(){return type==TYPE_YEAR;}
    public boolean hasSetButDelete(){return isFullBudget()&&money.signum()==0;}
    public boolean hasSetTotalLimit(){return money.compareTo(totalCategoryLimit)>0;}
    public boolean matches(Scope scope){return scope!=null&&scope.matchesRecord(bookId,userId);}

    public static final class Builder {
        private Long budgetId;
        private long bookId=Scope.DEFAULT_BOOK_ID,categoryId=-1L,createTimeInSec;
        private String userId,typeInfo;
        private int type=TYPE_MONTH,flag=FLAG_CATEGORY,count;
        private BigDecimal money=BigDecimal.ZERO,used=BigDecimal.ZERO,totalCategoryLimit=BigDecimal.ZERO;
        private BigDecimal totalCategoryUsed=BigDecimal.ZERO,totalNotBudget=BigDecimal.ZERO;
        private Builder(){}
        public Builder budgetId(Long v){budgetId=v;return this;} public Builder bookId(long v){bookId=v;return this;}
        public Builder userId(String v){userId=v;return this;} public Builder type(int v){type=v;return this;}
        public Builder typeInfo(String v){typeInfo=v;return this;} public Builder flag(int v){flag=v;return this;}
        public Builder categoryId(long v){categoryId=v;return this;} public Builder createTimeInSec(long v){createTimeInSec=v;return this;}
        public Builder money(BigDecimal v){money=Objects.requireNonNull(v,"money");return this;}
        public Builder money(double v){money=BigDecimal.valueOf(v);return this;}
        public Builder used(BigDecimal v){used=Objects.requireNonNull(v,"used");return this;}
        public Builder used(double v){used=BigDecimal.valueOf(v);return this;}
        public Builder count(int v){count=v;return this;}
        public Builder totalCategoryLimit(BigDecimal v){totalCategoryLimit=Objects.requireNonNull(v,"totalCategoryLimit");return this;}
        public Builder totalCategoryLimit(double v){totalCategoryLimit=BigDecimal.valueOf(v);return this;}
        public Builder totalCategoryUsed(BigDecimal v){totalCategoryUsed=Objects.requireNonNull(v,"totalCategoryUsed");return this;}
        public Builder totalCategoryUsed(double v){totalCategoryUsed=BigDecimal.valueOf(v);return this;}
        public Builder totalNotBudget(BigDecimal v){totalNotBudget=Objects.requireNonNull(v,"totalNotBudget");return this;}
        public Builder totalNotBudget(double v){totalNotBudget=BigDecimal.valueOf(v);return this;}
        public Budget build(){return new Budget(this);}
    }
}
