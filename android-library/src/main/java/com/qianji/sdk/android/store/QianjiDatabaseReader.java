package com.qianji.sdk.android.store;

import android.database.Cursor;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteDatabaseCorruptException;
import android.database.sqlite.SQLiteException;

import com.qianji.sdk.data.Bill;
import com.qianji.sdk.data.Book;
import com.qianji.sdk.data.Budget;
import com.qianji.sdk.data.Category;
import com.qianji.sdk.data.Scope;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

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
public final class QianjiDatabaseReader implements AutoCloseable {
    private static final int MAX_LIMIT = 1000;

    private static final String[] BOOK_COLUMNS = {
            "_id", "BOOK_ID", "USERID", "NAME", "COVER", "createtime", "updatetime",
            "TYPE", "VISIBLE", "SORT", "MEMBER_COUNT", "MEMBER_ID", "TYPENAME",
            "EXPIRED", "CONFIG"
    };
    private static final String[] CATEGORY_COLUMNS = {
            "_id", "NAME", "TYPE", "SORT", "ICON", "EDITABLE", "bookid", "USER_ID",
            "PARENT_ID", "LEVEL"
    };
    private static final String[] BILL_COLUMNS = {
            "_id", "billid", "USERID", "TIME", "TYPE", "REMARK", "MONEY", "STATUS",
            "CATEGORY_ID", "IMAGES", "PAYTYPE", "updatetime", "createtime", "PLATFORM",
            "ASSETID", "FROMID", "TARGETID", "EXTRA", "DESCINFO", "bookid", "USERNAME",
            "FROMACT", "TARGETACT", "IMPORT_PACK_ID", "BOOK_NAME"
    };
    private static final String[] BUDGET_COLUMNS = {
            "_ID", "BOOK_ID", "USERID", "TYPE", "TYPE_INFO", "FLAG", "CATEGORY_ID",
            "CREATETIME", "MONEY"
    };

    // 第二个绑定参数是字符串 '0'（共享）或 '1'（默认），避免将 TEXT 参数与整数 -1 比较。
    private static final String BOOKS_SQL = select("user_book", BOOK_COLUMNS)
            + " WHERE \"BOOK_ID\" = ? AND (? = '0' OR \"USERID\" = ?)"
            + " ORDER BY \"SORT\" ASC, \"_id\" ASC LIMIT ?";
    private static final String CATEGORIES_SQL = select("category", CATEGORY_COLUMNS)
            + " WHERE \"bookid\" = ? AND (? = '0' OR \"USER_ID\" = ?)"
            + " ORDER BY \"SORT\" ASC, \"_id\" ASC LIMIT ?";
    private static final String BILLS_SQL = select("user_bill", BILL_COLUMNS)
            + " WHERE \"bookid\" = ? AND (? = '0' OR \"USERID\" = ?)"
            + " AND \"STATUS\" <> 0 AND \"TIME\" >= ? AND \"TIME\" < ?"
            + " ORDER BY \"TIME\" DESC, \"_id\" DESC LIMIT ?";
    private static final String BUDGETS_SQL = select("user_budget", BUDGET_COLUMNS)
            + " WHERE \"BOOK_ID\" = ? AND (? = '0' OR \"USERID\" = ?)"
            + " ORDER BY \"CREATETIME\" DESC, \"_ID\" DESC LIMIT ?";

    // Android 的默认损坏处理器可能删除数据库；副本损坏时只抛出错误。
    private static final DatabaseErrorHandler READ_ONLY_ERROR_HANDLER =
            new DatabaseErrorHandler() {
                @Override
                public void onCorruption(SQLiteDatabase database) {
                    throw new SQLiteDatabaseCorruptException("The supplied SQLite snapshot is corrupt");
                }
            };

    private final SQLiteDatabase database;
    private final int sourceSchemaVersion;
    private boolean closed;

    private QianjiDatabaseReader(SQLiteDatabase database, int sourceSchemaVersion) {
        this.database = database;
        this.sourceSchemaVersion = sourceSchemaVersion;
    }

    /**
     * 以 OPEN_READONLY 打开已存在、可读的普通文件，并校验四张原表及必需列。
     * 不执行迁移或初始化；兼容性以表和列为准，不要求 user_version 等于 128。
     *
     * @throws NullPointerException snapshot 为 null
     * @throws IllegalArgumentException snapshot 不是已存在且可读的普通文件
     * @throws SQLiteException 打开失败、文件损坏，或必需对象不是表／缺少必需列
     */
    public static QianjiDatabaseReader openReadOnly(File snapshot) {
        File file = Objects.requireNonNull(snapshot, "snapshot").getAbsoluteFile();
        if (!file.isFile() || !file.canRead()) {
            throw new IllegalArgumentException("snapshot must be an existing readable regular file");
        }

        SQLiteDatabase database = SQLiteDatabase.openDatabase(
                file.getPath(), null, SQLiteDatabase.OPEN_READONLY, READ_ONLY_ERROR_HANDLER);
        try {
            if (!database.isReadOnly()) {
                throw new SQLiteException("The snapshot was not opened read-only");
            }
            verifyTable(database, "user_book", BOOK_COLUMNS);
            verifyTable(database, "category", CATEGORY_COLUMNS);
            verifyTable(database, "user_bill", BILL_COLUMNS);
            verifyTable(database, "user_budget", BUDGET_COLUMNS);
            return new QianjiDatabaseReader(database, database.getVersion());
        } catch (RuntimeException | Error failure) {
            try {
                database.close();
            } catch (RuntimeException | Error closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    /** 返回打开时读取的原数据库 PRAGMA user_version，不是本 SDK 的 schema 版本。 */
    public synchronized int getSourceSchemaVersion() {
        ensureOpen();
        return sourceSchemaVersion;
    }

    /**
     * 按 scope 读取原 user_book 行，SORT 升序、_id 升序。
     * 默认账本没有存储行时返回空列表，不合成账本，不检查成员资格。
     *
     * @param limit 1..1000；不提供分页游标
     */
    public synchronized List<Book> readBooks(Scope scope, int limit) {
        ensureOpen();
        checkArguments(scope, limit);
        List<Book> result = new ArrayList<>();
        try (Cursor cursor = database.rawQuery(BOOKS_SQL,
                scopeArguments(scope, Integer.toString(limit)))) {
            while (cursor.moveToNext()) {
                result.add(Book.builder()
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
                        .build());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * 读取 [startInclusiveSec, endExclusiveSec) 内 STATUS 非 0 的账单，
     * TIME 降序、_id 降序；STATUS 为 SQL NULL 的行也不满足条件。
     *
     * @param limit 1..1000；不提供分页游标
     * @throws IllegalArgumentException limit 越界，或结束时间早于开始时间
     */
    public synchronized List<Bill> readBills(
            Scope scope, long startInclusiveSec, long endExclusiveSec, int limit) {
        ensureOpen();
        checkArguments(scope, limit);
        if (endExclusiveSec < startInclusiveSec) {
            throw new IllegalArgumentException("endExclusiveSec must not precede startInclusiveSec");
        }
        List<Bill> result = new ArrayList<>();
        try (Cursor cursor = database.rawQuery(BILLS_SQL, scopeArguments(scope,
                Long.toString(startInclusiveSec), Long.toString(endExclusiveSec),
                Integer.toString(limit)))) {
            while (cursor.moveToNext()) {
                result.add(Bill.builder()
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
                        .build());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 按 scope 读取分类，SORT 升序、_id 升序；limit 必须为 1..1000。 */
    public synchronized List<Category> readCategories(Scope scope, int limit) {
        ensureOpen();
        checkArguments(scope, limit);
        List<Category> result = new ArrayList<>();
        try (Cursor cursor = database.rawQuery(CATEGORIES_SQL,
                scopeArguments(scope, Integer.toString(limit)))) {
            while (cursor.moveToNext()) {
                result.add(Category.builder()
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
                        .build());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 按 scope 读取预算，CREATETIME 降序、_ID 降序；limit 必须为 1..1000。 */
    public synchronized List<Budget> readBudgets(Scope scope, int limit) {
        ensureOpen();
        checkArguments(scope, limit);
        List<Budget> result = new ArrayList<>();
        try (Cursor cursor = database.rawQuery(BUDGETS_SQL,
                scopeArguments(scope, Integer.toString(limit)))) {
            while (cursor.moveToNext()) {
                result.add(Budget.builder()
                        .budgetId(nullableLong(cursor, 0))
                        .bookId(cursor.getLong(1))
                        .userId(cursor.getString(2))
                        .type(cursor.getInt(3))
                        .typeInfo(cursor.getString(4))
                        .flag(cursor.getInt(5))
                        .categoryId(cursor.getLong(6))
                        .createTimeInSec(cursor.getLong(7))
                        .money(cursor.getDouble(8))
                        .build());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * 等待当前查询完成后关闭；重复调用无操作。
     * 关闭异常原样传播，实例仍标为已关闭，后续读取抛出 IllegalStateException。
     */
    @Override
    public synchronized void close() {
        if (!closed) {
            closed = true;
            database.close();
        }
    }

    private void ensureOpen() {
        if (closed || !database.isOpen()) {
            throw new IllegalStateException("QianjiDatabaseReader is closed");
        }
    }

    private static void checkArguments(Scope scope, int limit) {
        Objects.requireNonNull(scope, "scope");
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and 1000");
        }
    }

    private static Long nullableLong(Cursor cursor, int index) {
        return cursor.isNull(index) ? null : Long.valueOf(cursor.getLong(index));
    }

    private static String[] scopeArguments(Scope scope, String... remaining) {
        String[] arguments = new String[3 + remaining.length];
        arguments[0] = Long.toString(scope.getBookId());
        arguments[1] = scope.isDefaultBook() ? "1" : "0";
        arguments[2] = scope.getUserId();
        System.arraycopy(remaining, 0, arguments, 3, remaining.length);
        return arguments;
    }

    // 标识符只来自本类固定常量，不接受来自调用者的 SQL 或列名。
    private static String select(String table, String[] columns) {
        StringBuilder sql = new StringBuilder("SELECT ");
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append('"').append(columns[i]).append('"');
        }
        return sql.append(" FROM main.\"").append(table).append('"').toString();
    }

    private static void verifyTable(SQLiteDatabase database, String table, String[] requiredColumns) {
        try (Cursor cursor = database.rawQuery(
                "SELECT type FROM main.sqlite_master WHERE name = ? COLLATE NOCASE",
                new String[] {table})) {
            if (!cursor.moveToFirst() || !"table".equals(cursor.getString(0))) {
                throw new SQLiteException("Required SQLite table is missing or is not a table: " + table);
            }
        }

        Set<String> actualColumns = new HashSet<>();
        try (Cursor cursor = database.rawQuery("PRAGMA main.table_info(\"" + table + "\")", null)) {
            int nameColumn = cursor.getColumnIndexOrThrow("name");
            while (cursor.moveToNext()) {
                actualColumns.add(cursor.getString(nameColumn).toLowerCase(Locale.ROOT));
            }
        }
        for (String column : requiredColumns) {
            if (!actualColumns.contains(column.toLowerCase(Locale.ROOT))) {
                throw new SQLiteException("Required column is missing: " + table + "." + column);
            }
        }
    }
}
