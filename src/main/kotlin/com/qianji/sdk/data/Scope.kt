package com.qianji.sdk.data

import java.util.Objects

/**
 * 调用者显式提供的用户与账本作用域，不读取原应用的登录状态。
 *
 * 原查询语义见 dbhelper/s.java:38-58、q.java:108-117：默认账本 -1 按用户分区，
 * 共享账本按 bookId 包含各记账人的记录。这里不把空用户替换为原分类辅助类使用的
 * u10001；离线用户空串、SQL NULL 与真实用户 ID 保持不同。本对象只表达过滤条件，
 * 不证明访问授权，也不触发数据库访问。
 */
class Scope private constructor(userId: String?, private val bookId: Long) {
    private val userId: String = Objects.requireNonNull(
        userId, "userId must be explicit; use empty string for an offline user"
    )!!

    fun getUserId(): String = userId
    fun getBookId(): Long = bookId
    fun isDefaultBook(): Boolean = bookId == DEFAULT_BOOK_ID

    /** 用于 Bill、Category、Budget；Book 的拥有者／成员规则另见 Book.isAccessibleTo。 */
    fun matchesRecord(recordBookId: Long, recordUserId: String?): Boolean =
        bookId == recordBookId && (!isDefaultBook() || userId == recordUserId)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Scope) return false
        return bookId == other.bookId && userId == other.userId
    }

    override fun hashCode(): Int = Objects.hash(userId, bookId)

    companion object {
        const val DEFAULT_BOOK_ID: Long = -1L

        @JvmStatic
        fun of(userId: String?, bookId: Long): Scope = Scope(userId, bookId)
    }
}
