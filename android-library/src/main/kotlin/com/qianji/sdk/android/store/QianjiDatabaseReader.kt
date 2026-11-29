package com.qianji.sdk.android.store

import android.database.Cursor
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import com.qianji.sdk.data.Bill
import com.qianji.sdk.data.Book
import com.qianji.sdk.data.Budget
import com.qianji.sdk.data.Category
import com.qianji.sdk.data.Scope
import java.io.File
import java.util.ArrayList
import java.util.Collections
import java.util.HashSet
import java.util.Locale
import java.util.Objects

/**
 * 读取调用者显式提供的数据库副本，不查找原应用文件、初始化账号或修改 schema。
 *
 * <p>调用者应提供已一致化且不再变化的 SQLite 副本；单独复制正在使用 WAL 的主文件
 * 可能遗漏已提交数据。OPEN_READONLY 不构成对恶意文件或底层文件系统的沙箱隔离。
 * 作用域只用于过滤，不验证调用者身份、账本所有权或成员资格。</p>
 *
 * <p>默认账本按 bookId 和 userId 过滤，共享账本只按 bookId 过滤，因此包括不同
 * 记账人的记录。不使用 MEMBER_ID 子串匹配作为授权依据。查询和关闭在同一实例上
 * 串行执行；每次查询在返回前关闭 Cursor，返回的 DTO 列表不依赖数据库句柄。</p>
 *
 * <p>金额按 SQLite 原始 major-unit double 读取，交由 DTO 使用 BigDecimal.valueOf
 * 适配；这不恢复原始十进制精度。与 DTO 的 primitive 字段对应的 SQL NULL 数值
 * 采用 Cursor 的零值语义；可空 ID 和文本则保留 null。</p>
 */
class QianjiDatabaseReader private constructor(
    private val database: SQLiteDatabase,
    private val sourceSchemaVersion: Int
) : AutoCloseable {
    private var closed = false

    /** 返回打开时读取的原数据库 PRAGMA user_version，不是本 SDK 的 schema 版本。 */
    @Synchronized
    fun getSourceSchemaVersion(): Int {
        ensureOpen()
        return sourceSchemaVersion
    }

    /**
     * 按 scope 读取原 user_book 行，SORT 升序、_id 升序。
     * 默认账本没有存储行时返回空列表，不合成账本，不检查成员资格。
     *
     * @param limit 1..1000；不提供分页游标
     */
    @Synchronized
    fun readBooks(scope: Scope?, limit: Int): List<Book> {
        ensureOpen()
        val checkedScope = checkArguments(scope, limit)
        val result = ArrayList<Book>()
        database.rawQuery(BOOKS_SQL, scopeArguments(checkedScope, limit.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    Book.builder()
                        .rowId(nullableLong(cursor, 0))
                        .bookId(nullableLong(cursor, 1))
                        .userId(cursor.getString(2))
                        .name(cursor.getString(3))
                        .cover(cursor.getString(4))
                        .createTimeInSec(cursor.getLong(5))
                        .updateTimeInSec(cursor.getLong(6))
                        .type(cursor.getInt(7))
                        .visible(cursor.getInt(8))
                        .sort(cursor.getInt(9))
                        .memberCount(cursor.getInt(10))
                        .memberId(cursor.getString(11))
                        .typeName(cursor.getString(12))
                        .expired(cursor.getInt(13))
                        .configJson(cursor.getString(14))
                        .build()
                )
            }
        }
        return Collections.unmodifiableList(result)
    }

    /**
     * 读取 [startInclusiveSec, endExclusiveSec) 内 STATUS 非 0 的账单，
     * TIME 降序、_id 降序；STATUS 为 SQL NULL 的行也不满足条件。
     *
     * @param limit 1..1000；不提供分页游标
     * @throws IllegalArgumentException limit 越界，或结束时间早于开始时间
     */
    @Synchronized
    fun readBills(
        scope: Scope?, startInclusiveSec: Long, endExclusiveSec: Long, limit: Int
    ): List<Bill> {
        ensureOpen()
        val checkedScope = checkArguments(scope, limit)
        if (endExclusiveSec < startInclusiveSec) {
            throw IllegalArgumentException("endExclusiveSec must not precede startInclusiveSec")
        }
        val result = ArrayList<Bill>()
        database.rawQuery(
            BILLS_SQL,
            scopeArguments(
                checkedScope,
                startInclusiveSec.toString(),
                endExclusiveSec.toString(),
                limit.toString()
            )
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    Bill.builder()
                        .rowId(nullableLong(cursor, 0))
                        .billId(cursor.getLong(1))
                        .userId(cursor.getString(2))
                        .timeInSec(cursor.getLong(3))
                        .type(cursor.getInt(4))
                        .remark(cursor.getString(5))
                        .money(cursor.getDouble(6))
                        .status(cursor.getInt(7))
                        .categoryId(cursor.getLong(8))
                        .imagesJson(cursor.getString(9))
                        .payType(cursor.getInt(10))
                        .updateTimeInSec(cursor.getLong(11))
                        .createTimeInSec(cursor.getLong(12))
                        .platform(cursor.getInt(13))
                        .assetId(cursor.getLong(14))
                        .fromId(cursor.getLong(15))
                        .targetId(cursor.getLong(16))
                        .extraJson(cursor.getString(17))
                        .descInfo(cursor.getString(18))
                        .bookId(cursor.getLong(19))
                        .username(cursor.getString(20))
                        .fromAccount(cursor.getString(21))
                        .targetAccount(cursor.getString(22))
                        .importPackId(cursor.getLong(23))
                        .bookName(cursor.getString(24))
                        .build()
                )
            }
        }
        return Collections.unmodifiableList(result)
    }

    /** 按 scope 读取分类，SORT 升序、_id 升序；limit 必须为 1..1000。 */
    @Synchronized
    fun readCategories(scope: Scope?, limit: Int): List<Category> {
        ensureOpen()
        val checkedScope = checkArguments(scope, limit)
        val result = ArrayList<Category>()
        database.rawQuery(CATEGORIES_SQL, scopeArguments(checkedScope, limit.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    Category.builder()
                        .id(cursor.getLong(0))
                        .name(cursor.getString(1))
                        .type(cursor.getInt(2))
                        .sort(cursor.getInt(3))
                        .icon(cursor.getString(4))
                        .editable(cursor.getInt(5))
                        .bookId(cursor.getLong(6))
                        .userId(cursor.getString(7))
                        .parentId(cursor.getLong(8))
                        .level(cursor.getInt(9))
                        .build()
                )
            }
        }
        return Collections.unmodifiableList(result)
    }

    /** 按 scope 读取预算，CREATETIME 降序、_ID 降序；limit 必须为 1..1000。 */
    @Synchronized
    fun readBudgets(scope: Scope?, limit: Int): List<Budget> {
        ensureOpen()
        val checkedScope = checkArguments(scope, limit)
        val result = ArrayList<Budget>()
        database.rawQuery(BUDGETS_SQL, scopeArguments(checkedScope, limit.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    Budget.builder()
                        .budgetId(nullableLong(cursor, 0))
                        .bookId(cursor.getLong(1))
                        .userId(cursor.getString(2))
                        .type(cursor.getInt(3))
                        .typeInfo(cursor.getString(4))
                        .flag(cursor.getInt(5))
                        .categoryId(cursor.getLong(6))
                        .createTimeInSec(cursor.getLong(7))
                        .money(cursor.getDouble(8))
                        .build()
                )
            }
        }
        return Collections.unmodifiableList(result)
    }

    /**
     * 等待当前查询完成后关闭；重复调用无操作。
     * 关闭异常原样传播，实例仍标为已关闭，后续读取抛出 IllegalStateException。
     */
    @Synchronized
    override fun close() {
        if (!closed) {
            closed = true
            database.close()
        }
    }

    private fun ensureOpen() {
        if (closed || !database.isOpen) {
            throw IllegalStateException("QianjiDatabaseReader is closed")
        }
    }

    private fun nullableLong(cursor: Cursor, index: Int): Long? =
        if (cursor.isNull(index)) null else cursor.getLong(index)

    companion object {
        private const val MAX_LIMIT = 1000

        private val BOOK_COLUMNS = arrayOf(
            "_id", "BOOK_ID", "USERID", "NAME", "COVER", "createtime", "updatetime",
            "TYPE", "VISIBLE", "SORT", "MEMBER_COUNT", "MEMBER_ID", "TYPENAME",
            "EXPIRED", "CONFIG"
        )
        private val CATEGORY_COLUMNS = arrayOf(
            "_id", "NAME", "TYPE", "SORT", "ICON", "EDITABLE", "bookid", "USER_ID",
            "PARENT_ID", "LEVEL"
        )
        private val BILL_COLUMNS = arrayOf(
            "_id", "billid", "USERID", "TIME", "TYPE", "REMARK", "MONEY", "STATUS",
            "CATEGORY_ID", "IMAGES", "PAYTYPE", "updatetime", "createtime", "PLATFORM",
            "ASSETID", "FROMID", "TARGETID", "EXTRA", "DESCINFO", "bookid", "USERNAME",
            "FROMACT", "TARGETACT", "IMPORT_PACK_ID", "BOOK_NAME"
        )
        private val BUDGET_COLUMNS = arrayOf(
            "_ID", "BOOK_ID", "USERID", "TYPE", "TYPE_INFO", "FLAG", "CATEGORY_ID",
            "CREATETIME", "MONEY"
        )

        // 第二个绑定参数是字符串 '0'（共享）或 '1'（默认），避免将 TEXT 参数与整数 -1 比较。
        private val BOOKS_SQL = select("user_book", BOOK_COLUMNS) +
            " WHERE \"BOOK_ID\" = ? AND (? = '0' OR \"USERID\" = ?)" +
            " ORDER BY \"SORT\" ASC, \"_id\" ASC LIMIT ?"
        private val CATEGORIES_SQL = select("category", CATEGORY_COLUMNS) +
            " WHERE \"bookid\" = ? AND (? = '0' OR \"USER_ID\" = ?)" +
            " ORDER BY \"SORT\" ASC, \"_id\" ASC LIMIT ?"
        private val BILLS_SQL = select("user_bill", BILL_COLUMNS) +
            " WHERE \"bookid\" = ? AND (? = '0' OR \"USERID\" = ?)" +
            " AND \"STATUS\" <> 0 AND \"TIME\" >= ? AND \"TIME\" < ?" +
            " ORDER BY \"TIME\" DESC, \"_id\" DESC LIMIT ?"
        private val BUDGETS_SQL = select("user_budget", BUDGET_COLUMNS) +
            " WHERE \"BOOK_ID\" = ? AND (? = '0' OR \"USERID\" = ?)" +
            " ORDER BY \"CREATETIME\" DESC, \"_ID\" DESC LIMIT ?"

        // Android 的默认损坏处理器可能删除数据库；副本损坏时只抛出错误。
        private val READ_ONLY_ERROR_HANDLER = object : DatabaseErrorHandler {
            override fun onCorruption(database: SQLiteDatabase) {
                throw SQLiteDatabaseCorruptException("The supplied SQLite snapshot is corrupt")
            }
        }

        /**
         * 以 OPEN_READONLY 打开已存在、可读的普通文件，并校验四张原表及必需列。
         * 不执行迁移或初始化；兼容性以表和列为准，不要求 user_version 等于 128。
         *
         * @throws NullPointerException snapshot 为 null
         * @throws IllegalArgumentException snapshot 不是已存在且可读的普通文件
         * @throws SQLiteException 打开失败、文件损坏，或必需对象不是表／缺少必需列
         */
        @JvmStatic
        fun openReadOnly(snapshot: File?): QianjiDatabaseReader {
            val file = Objects.requireNonNull(snapshot, "snapshot")!!.absoluteFile
            if (!file.isFile || !file.canRead()) {
                throw IllegalArgumentException("snapshot must be an existing readable regular file")
            }

            val database = SQLiteDatabase.openDatabase(
                file.path, null, SQLiteDatabase.OPEN_READONLY, READ_ONLY_ERROR_HANDLER
            )
            try {
                if (!database.isReadOnly) {
                    throw SQLiteException("The snapshot was not opened read-only")
                }
                verifyTable(database, "user_book", BOOK_COLUMNS)
                verifyTable(database, "category", CATEGORY_COLUMNS)
                verifyTable(database, "user_bill", BILL_COLUMNS)
                verifyTable(database, "user_budget", BUDGET_COLUMNS)
                return QianjiDatabaseReader(database, database.version)
            } catch (failure: RuntimeException) {
                closeAfterFailure(database, failure)
                throw failure
            } catch (failure: Error) {
                closeAfterFailure(database, failure)
                throw failure
            }
        }

        private fun closeAfterFailure(database: SQLiteDatabase, failure: Throwable) {
            try {
                database.close()
            } catch (closeFailure: RuntimeException) {
                failure.addSuppressed(closeFailure)
            } catch (closeFailure: Error) {
                failure.addSuppressed(closeFailure)
            }
        }

        private fun checkArguments(scope: Scope?, limit: Int): Scope {
            val checkedScope = Objects.requireNonNull(scope, "scope")!!
            if (limit < 1 || limit > MAX_LIMIT) {
                throw IllegalArgumentException("limit must be between 1 and 1000")
            }
            return checkedScope
        }

        private fun scopeArguments(scope: Scope, vararg remaining: String): Array<String> = arrayOf(
            scope.getBookId().toString(),
            if (scope.isDefaultBook()) "1" else "0",
            scope.getUserId(),
            *remaining
        )

        // 标识符只来自本类固定常量，不接受来自调用者的 SQL 或列名。
        private fun select(table: String, columns: Array<String>): String {
            val sql = StringBuilder("SELECT ")
            for (index in columns.indices) {
                if (index > 0) sql.append(", ")
                sql.append('"').append(columns[index]).append('"')
            }
            return sql.append(" FROM main.\"").append(table).append('"').toString()
        }

        private fun verifyTable(database: SQLiteDatabase, table: String, requiredColumns: Array<String>) {
            database.rawQuery(
                "SELECT type FROM main.sqlite_master WHERE name = ? COLLATE NOCASE",
                arrayOf(table)
            ).use { cursor ->
                if (!cursor.moveToFirst() || "table" != cursor.getString(0)) {
                    throw SQLiteException("Required SQLite table is missing or is not a table: $table")
                }
            }

            val actualColumns = HashSet<String>()
            database.rawQuery("PRAGMA main.table_info(\"$table\")", null).use { cursor ->
                val nameColumn = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) {
                    actualColumns.add(cursor.getString(nameColumn).lowercase(Locale.ROOT))
                }
            }
            for (column in requiredColumns) {
                if (!actualColumns.contains(column.lowercase(Locale.ROOT))) {
                    throw SQLiteException("Required column is missing: $table.$column")
                }
            }
        }
    }
}
