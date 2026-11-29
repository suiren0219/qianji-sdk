package com.qianji.sdk.data;

import java.util.Objects;

/**
 * 调用者显式提供的用户与账本作用域，不读取原应用的登录状态。
 *
 * <p>原查询语义见 dbhelper/s.java:38-58、q.java:108-117：默认账本 -1
 * 按用户分区，共享账本按 bookId 包含各记账人的记录。这里不把空用户替换为
 * 原分类辅助类使用的 u10001；离线用户空串、SQL NULL 与真实用户 ID 保持不同。
 * 本对象只表达过滤条件，不证明访问授权，也不触发数据库访问。</p>
 */
public final class Scope {
    public static final long DEFAULT_BOOK_ID = -1L;

    private final String userId;
    private final long bookId;

    private Scope(String userId, long bookId) {
        this.userId = Objects.requireNonNull(userId, "userId must be explicit; use empty string for an offline user");
        this.bookId = bookId;
    }

    public static Scope of(String userId, long bookId) {
        return new Scope(userId, bookId);
    }

    public String getUserId() { return userId; }
    public long getBookId() { return bookId; }
    public boolean isDefaultBook() { return bookId == DEFAULT_BOOK_ID; }

    /** 用于 Bill、Category、Budget；Book 的拥有者／成员规则另见 Book.isAccessibleTo。 */
    public boolean matchesRecord(long recordBookId, String recordUserId) {
        return bookId == recordBookId && (!isDefaultBook() || userId.equals(recordUserId));
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) { return true; }
        if (!(other instanceof Scope)) { return false; }
        Scope scope = (Scope) other;
        return bookId == scope.bookId && userId.equals(scope.userId);
    }

    @Override
    public int hashCode() { return Objects.hash(userId, bookId); }
}
