package com.qianji.sdk.data;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Normalized ledger-bill row. No Android, JSON, account, network, or database behavior.
 *
 * <p>Source table {@code user_bill}, see {@code BillDao.java:85}. {@code TIME},
 * {@code updatetime}, and {@code createtime} are represented as epoch seconds, as
 * confirmed by Bill.timeInSec and conversion to milliseconds for display in
 * {@code Bill.java:103-160, 751, 1244-1247}. SQLite {@code MONEY} is REAL and the
 * original entity uses double; this API preserves that major-unit value as
 * BigDecimal, not integer minor units. {@code extraJson} and {@code imagesJson} are
 * opaque source text; currency/refund/reimbursement details are not decoded here.
 * Status 0 is soft-deleted, 1 normal, 2 pending sync (Bill.java:71-74).</p>
 */
public final class Bill {
    private final Long rowId;
    private final long billId, timeInSec, updateTimeInSec, createTimeInSec;
    private final long categoryId, assetId, fromId, targetId, bookId, importPackId;
    private final int type, status, payType, platform;
    private final String userId, remark, imagesJson, extraJson, descInfo, username;
    private final String fromAccount, targetAccount, bookName;
    private final BigDecimal money;
    private Bill(Builder b){
        rowId=b.rowId;billId=b.billId;userId=b.userId;timeInSec=b.timeInSec;type=b.type;
        remark=b.remark;money=b.money;status=b.status;categoryId=b.categoryId;imagesJson=b.imagesJson;
        payType=b.payType;updateTimeInSec=b.updateTimeInSec;createTimeInSec=b.createTimeInSec;
        platform=b.platform;assetId=b.assetId;fromId=b.fromId;targetId=b.targetId;
        extraJson=b.extraJson;descInfo=b.descInfo;bookId=b.bookId;username=b.username;
        fromAccount=b.fromAccount;targetAccount=b.targetAccount;importPackId=b.importPackId;bookName=b.bookName;
    }
    public static Builder builder(){return new Builder();}
    public Long getRowId(){return rowId;} public long getBillId(){return billId;} public String getUserId(){return userId;}
    public long getTimeInSec(){return timeInSec;} public int getType(){return type;} public String getRemark(){return remark;}
    public BigDecimal getMoney(){return money;} public int getStatus(){return status;} public long getCategoryId(){return categoryId;}
    public String getImagesJson(){return imagesJson;} public int getPayType(){return payType;}
    public long getUpdateTimeInSec(){return updateTimeInSec;} public long getCreateTimeInSec(){return createTimeInSec;}
    public int getPlatform(){return platform;} public long getAssetId(){return assetId;} public long getFromId(){return fromId;}
    public long getTargetId(){return targetId;} public String getExtraJson(){return extraJson;} public String getDescInfo(){return descInfo;}
    public long getBookId(){return bookId;} public String getUsername(){return username;} public String getFromAccount(){return fromAccount;}
    public String getTargetAccount(){return targetAccount;} public long getImportPackId(){return importPackId;} public String getBookName(){return bookName;}
    public boolean isSoftDeleted(){return status==0;} public boolean isActive(){return status!=0;}
    public boolean matches(Scope scope){return scope!=null&&scope.matchesRecord(bookId,userId);}

    public static final class Builder {
        private Long rowId;
        private long billId,timeInSec,updateTimeInSec,createTimeInSec;
        private long categoryId=-1L,assetId=-1L,fromId=-1L,targetId=-1L,bookId=Scope.DEFAULT_BOOK_ID,importPackId;
        private int type,status=1,payType,platform;
        private String userId,remark,imagesJson,extraJson,descInfo,username,fromAccount,targetAccount,bookName;
        private BigDecimal money=BigDecimal.ZERO;
        private Builder(){}
        public Builder rowId(Long v){rowId=v;return this;} public Builder billId(long v){billId=v;return this;}
        public Builder userId(String v){userId=v;return this;} public Builder timeInSec(long v){timeInSec=v;return this;}
        public Builder type(int v){type=v;return this;} public Builder remark(String v){remark=v;return this;}
        public Builder money(BigDecimal v){money=Objects.requireNonNull(v,"money");return this;}
        /** Accepts original major-unit MONEY; no implicit ×100 conversion. */
        public Builder money(double v){money=BigDecimal.valueOf(v);return this;}
        public Builder status(int v){status=v;return this;} public Builder categoryId(long v){categoryId=v;return this;}
        public Builder imagesJson(String v){imagesJson=v;return this;} public Builder payType(int v){payType=v;return this;}
        public Builder updateTimeInSec(long v){updateTimeInSec=v;return this;} public Builder createTimeInSec(long v){createTimeInSec=v;return this;}
        public Builder platform(int v){platform=v;return this;} public Builder assetId(long v){assetId=v;return this;}
        public Builder fromId(long v){fromId=v;return this;} public Builder targetId(long v){targetId=v;return this;}
        public Builder extraJson(String v){extraJson=v;return this;} public Builder descInfo(String v){descInfo=v;return this;}
        public Builder bookId(long v){bookId=v;return this;} public Builder username(String v){username=v;return this;}
        public Builder fromAccount(String v){fromAccount=v;return this;} public Builder targetAccount(String v){targetAccount=v;return this;}
        public Builder importPackId(long v){importPackId=v;return this;} public Builder bookName(String v){bookName=v;return this;}
        public Bill build(){return new Bill(this);}
    }
}
