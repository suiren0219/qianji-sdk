package com.qianji.sdk.data;

/**
 * Normalized category record; contains persisted columns only.
 *
 * <p>Source table {@code category}, exact column spellings from original
 * {@code CategoryDao.createTable}: {@code CategoryDao.java:46}. {@code USER_ID}
 * scopes default-book categories; shared-book lookups use bookId. Type 0 is spend,
 * 1 income in the observed model; special UI categories are not persisted here.</p>
 */
public final class Category {
    public static final long NON_PARENT_ID = -1L;
    public static final int LEVEL_1 = 1, LEVEL_2 = 2;
    private final long id, bookId, parentId;
    private final String name, icon, userId;
    private final int type, sort, editable, level;
    private Category(Builder b){
        id=b.id;name=b.name;type=b.type;sort=b.sort;icon=b.icon;editable=b.editable;
        bookId=b.bookId;userId=b.userId;parentId=b.parentId;level=b.level;
    }
    public static Builder builder(){return new Builder();}
    public long getId(){return id;} public String getName(){return name;} public int getType(){return type;}
    public int getSort(){return sort;} public String getIcon(){return icon;} public int getEditable(){return editable;}
    public long getBookId(){return bookId;} public String getUserId(){return userId;}
    public long getParentId(){return parentId;} public int getLevel(){return level;}
    public boolean isEditable(){return editable==1;}
    public boolean isParentCategory(){return level==LEVEL_1&&parentId==NON_PARENT_ID;}
    public boolean isSubCategory(){return level==LEVEL_2&&parentId!=NON_PARENT_ID;}
    public boolean isSpend(){return type==0;} public boolean isIncome(){return type==1;}
    public boolean matches(Scope scope){return scope!=null&&scope.matchesRecord(bookId,userId);}
    public static final class Builder {
        private long id,bookId=Scope.DEFAULT_BOOK_ID,parentId=NON_PARENT_ID;
        private String name,icon,userId;
        private int type,sort=50,editable=1,level=LEVEL_1;
        private Builder(){}
        public Builder id(long v){id=v;return this;} public Builder name(String v){name=v;return this;}
        public Builder type(int v){type=v;return this;} public Builder sort(int v){sort=v;return this;}
        public Builder icon(String v){icon=v;return this;} public Builder editable(int v){editable=v;return this;}
        public Builder bookId(long v){bookId=v;return this;} public Builder userId(String v){userId=v;return this;}
        public Builder parentId(long v){parentId=v;return this;} public Builder level(int v){level=v;return this;}
        public Category build(){return new Category(this);}
    }
}
