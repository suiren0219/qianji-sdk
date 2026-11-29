package com.qianji.sdk.data

/**
 * Normalized category record; contains persisted columns only.
 *
 * Source table `category`, column spellings from original
 * `CategoryDao.createTable:46`. USER_ID scopes default-book categories;
 * shared-book lookups use bookId. Type 0 is spend, 1 income; special UI
 * categories are not persisted here.
 */
class Category private constructor(
    private val id: Long,
    private val name: String?,
    private val type: Int,
    private val sort: Int,
    private val icon: String?,
    private val editable: Int,
    private val bookId: Long,
    private val userId: String?,
    private val parentId: Long,
    private val level: Int
) {
    fun getId(): Long = id
    fun getName(): String? = name
    fun getType(): Int = type
    fun getSort(): Int = sort
    fun getIcon(): String? = icon
    fun getEditable(): Int = editable
    fun getBookId(): Long = bookId
    fun getUserId(): String? = userId
    fun getParentId(): Long = parentId
    fun getLevel(): Int = level
    fun isEditable(): Boolean = editable == 1
    fun isParentCategory(): Boolean = level == LEVEL_1 && parentId == NON_PARENT_ID
    fun isSubCategory(): Boolean = level == LEVEL_2 && parentId != NON_PARENT_ID
    fun isSpend(): Boolean = type == 0
    fun isIncome(): Boolean = type == 1
    fun matches(scope: Scope?): Boolean = scope != null && scope.matchesRecord(bookId, userId)

    class Builder private constructor() {
        private var id: Long = 0L
        private var bookId: Long = Scope.DEFAULT_BOOK_ID
        private var parentId: Long = NON_PARENT_ID
        private var name: String? = null
        private var icon: String? = null
        private var userId: String? = null
        private var type: Int = 0
        private var sort: Int = 50
        private var editable: Int = 1
        private var level: Int = LEVEL_1

        fun id(v: Long): Builder = apply { id = v }
        fun name(v: String?): Builder = apply { name = v }
        fun type(v: Int): Builder = apply { type = v }
        fun sort(v: Int): Builder = apply { sort = v }
        fun icon(v: String?): Builder = apply { icon = v }
        fun editable(v: Int): Builder = apply { editable = v }
        fun bookId(v: Long): Builder = apply { bookId = v }
        fun userId(v: String?): Builder = apply { userId = v }
        fun parentId(v: Long): Builder = apply { parentId = v }
        fun level(v: Int): Builder = apply { level = v }
        fun build(): Category = Category(id, name, type, sort, icon, editable, bookId, userId, parentId, level)

        companion object {
            @JvmSynthetic
            internal fun create(): Builder = Builder()
        }
    }

    companion object {
        const val NON_PARENT_ID: Long = -1L
        const val LEVEL_1: Int = 1
        const val LEVEL_2: Int = 2

        @JvmStatic
        fun builder(): Builder = Builder.create()
    }
}
