package com.qianji.sdk.data;

/**
 * Normalized, Android-free ledger-book record.
 *
 * <p>Source schema is {@code user_book}; see the original BookDao.createTable at
 * {@code base-re/out_java/sources/com/mutangtech/qianji/data/model/BookDao.java:53}.
 * {@code userId} is the owner, {@code memberId} the current member, and timestamps
 * ending in {@code InSec} are explicitly seconds. Nullable {@code rowId} and
 * {@code bookId} preserve nullable SQLite BOOK_ID. {@code configJson} remains raw JSON.</p>
 */
public final class Book {
    private final Long rowId, bookId;
    private final String userId, name, cover, memberId, typeName, configJson;
    private final long createTimeInSec, updateTimeInSec;
    private final int type, visible, sort, memberCount, expired;

    private Book(Builder b) {
        rowId=b.rowId; bookId=b.bookId; userId=b.userId; name=b.name; cover=b.cover;
        createTimeInSec=b.createTimeInSec; updateTimeInSec=b.updateTimeInSec;
        type=b.type; visible=b.visible; sort=b.sort; memberCount=b.memberCount;
        memberId=b.memberId; typeName=b.typeName; expired=b.expired; configJson=b.configJson;
    }
    public static Builder builder() { return new Builder(); }
    public Long getRowId(){return rowId;} public Long getBookId(){return bookId;}
    public String getUserId(){return userId;} public String getName(){return name;}
    public String getCover(){return cover;} public long getCreateTimeInSec(){return createTimeInSec;}
    public long getUpdateTimeInSec(){return updateTimeInSec;} public int getType(){return type;}
    public int getVisible(){return visible;} public int getSort(){return sort;}
    public int getMemberCount(){return memberCount;} public String getMemberId(){return memberId;}
    public String getTypeName(){return typeName;} public int getExpired(){return expired;}
    public String getConfigJson(){return configJson;}
    /** True only for an explicit owner or member ID match; this is not an authorization check. */
    public boolean isAccessibleTo(String candidateUserId) {
        return candidateUserId != null && (candidateUserId.equals(userId) || candidateUserId.equals(memberId));
    }
    /** Visibility is a UI flag; it is not a deletion marker. */
    public boolean isVisible(){return visible==1;}

    public static final class Builder {
        private Long rowId, bookId=Long.valueOf(Scope.DEFAULT_BOOK_ID);
        private String userId, name, cover, memberId, typeName, configJson;
        private long createTimeInSec, updateTimeInSec;
        private int type=-1, visible=1, sort, memberCount=1, expired;
        private Builder(){}
        public Builder rowId(Long v){rowId=v;return this;} public Builder bookId(Long v){bookId=v;return this;}
        public Builder userId(String v){userId=v;return this;} public Builder name(String v){name=v;return this;}
        public Builder cover(String v){cover=v;return this;} public Builder createTimeInSec(long v){createTimeInSec=v;return this;}
        public Builder updateTimeInSec(long v){updateTimeInSec=v;return this;} public Builder type(int v){type=v;return this;}
        public Builder visible(int v){visible=v;return this;} public Builder sort(int v){sort=v;return this;}
        public Builder memberCount(int v){memberCount=v;return this;} public Builder memberId(String v){memberId=v;return this;}
        public Builder typeName(String v){typeName=v;return this;} public Builder expired(int v){expired=v;return this;}
        public Builder configJson(String v){configJson=v;return this;} public Book build(){return new Book(this);}
    }
}
