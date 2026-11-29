package com.qianji.sdk.data

/**
 * Normalized, Android-free ledger-book record.
 *
 * Source schema is `user_book`; see original BookDao.createTable at
 * `base-re/out_java/sources/com/mutangtech/qianji/data/model/BookDao.java:53`.
 * userId is the owner, memberId the current member, and timestamps ending in
 * InSec are seconds. Nullable rowId and bookId preserve nullable SQLite BOOK_ID.
 * configJson remains raw JSON.
 */
class Book private constructor(
    private val rowId: Long?,
    private val bookId: Long?,
    private val userId: String?,
    private val name: String?,
    private val cover: String?,
    private val createTimeInSec: Long,
    private val updateTimeInSec: Long,
    private val type: Int,
    private val visible: Int,
    private val sort: Int,
    private val memberCount: Int,
    private val memberId: String?,
    private val typeName: String?,
    private val expired: Int,
    private val configJson: String?
) {
    fun getRowId(): Long? = rowId
    fun getBookId(): Long? = bookId
    fun getUserId(): String? = userId
    fun getName(): String? = name
    fun getCover(): String? = cover
    fun getCreateTimeInSec(): Long = createTimeInSec
    fun getUpdateTimeInSec(): Long = updateTimeInSec
    fun getType(): Int = type
    fun getVisible(): Int = visible
    fun getSort(): Int = sort
    fun getMemberCount(): Int = memberCount
    fun getMemberId(): String? = memberId
    fun getTypeName(): String? = typeName
    fun getExpired(): Int = expired
    fun getConfigJson(): String? = configJson

    /** True only for an explicit owner or member ID match; not an authorization check. */
    fun isAccessibleTo(candidateUserId: String?): Boolean =
        candidateUserId != null && (candidateUserId == userId || candidateUserId == memberId)

    /** Visibility is a UI flag; it is not a deletion marker. */
    fun isVisible(): Boolean = visible == 1

    class Builder private constructor() {
        private var rowId: Long? = null
        private var bookId: Long? = Scope.DEFAULT_BOOK_ID
        private var userId: String? = null
        private var name: String? = null
        private var cover: String? = null
        private var memberId: String? = null
        private var typeName: String? = null
        private var configJson: String? = null
        private var createTimeInSec: Long = 0L
        private var updateTimeInSec: Long = 0L
        private var type: Int = -1
        private var visible: Int = 1
        private var sort: Int = 0
        private var memberCount: Int = 1
        private var expired: Int = 0

        fun rowId(v: Long?): Builder = apply { rowId = v }
        fun bookId(v: Long?): Builder = apply { bookId = v }
        fun userId(v: String?): Builder = apply { userId = v }
        fun name(v: String?): Builder = apply { name = v }
        fun cover(v: String?): Builder = apply { cover = v }
        fun createTimeInSec(v: Long): Builder = apply { createTimeInSec = v }
        fun updateTimeInSec(v: Long): Builder = apply { updateTimeInSec = v }
        fun type(v: Int): Builder = apply { type = v }
        fun visible(v: Int): Builder = apply { visible = v }
        fun sort(v: Int): Builder = apply { sort = v }
        fun memberCount(v: Int): Builder = apply { memberCount = v }
        fun memberId(v: String?): Builder = apply { memberId = v }
        fun typeName(v: String?): Builder = apply { typeName = v }
        fun expired(v: Int): Builder = apply { expired = v }
        fun configJson(v: String?): Builder = apply { configJson = v }
        fun build(): Book = Book(
            rowId, bookId, userId, name, cover, createTimeInSec, updateTimeInSec,
            type, visible, sort, memberCount, memberId, typeName, expired, configJson
        )

        companion object {
            @JvmSynthetic
            internal fun create(): Builder = Builder()
        }
    }

    companion object {
        @JvmStatic
        fun builder(): Builder = Builder.create()
    }
}
