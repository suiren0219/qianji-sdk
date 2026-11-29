package com.qianji.sdk.smoke;

import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.sqlite.SQLiteDatabase;
import android.os.BadParcelableException;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.Parcel;

import com.qianji.sdk.android.AutoRecordIntents;
import com.qianji.sdk.android.AutoRecordReceiver;
import com.qianji.sdk.android.AutoRecordReceiver.ReceiveResult;
import com.qianji.sdk.android.store.QianjiDatabaseReader;
import com.qianji.sdk.autorecord.AutoRecordBill;
import com.qianji.sdk.autorecord.AutoRecordDeduplicator;
import com.qianji.sdk.autorecord.AutoRecordDispatcher;
import com.qianji.sdk.autorecord.AutoRecordNode;
import com.qianji.sdk.autorecord.AutoRecordParseResult;
import com.qianji.sdk.autorecord.AutoRecordParser;
import com.qianji.sdk.autorecord.AutoRecordRequest;
import com.qianji.sdk.autorecord.AutoRecordResult;
import com.qianji.sdk.data.Bill;
import com.qianji.sdk.data.Budget;
import com.qianji.sdk.data.Scope;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Runs only against synthetic files in this consumer's private cache directory. */
public final class SmokeChecks {
    private static int checks;
    private SmokeChecks() {}

    /** Must run off the main thread: broadcast delivery uses the main looper. */
    public static synchronized String run(Context context) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new IllegalStateException("SDK smoke checks require a worker thread");
        }
        checks = 0;
        try {
            intentChecks();
            receiverChecks();
            broadcastChecks(context);
            parserChecks();
            databaseChecks(context);
            return "PASS: " + checks + " Android checks (Intent parcel + receiver + broadcast + parser + read-only SQLite)";
        } catch (Exception | AssertionError failure) {
            throw new IllegalStateException("SDK smoke checks failed", failure);
        }
    }

    private static void intentChecks() {
        AutoRecordBill original = AutoRecordBill.builder().amount(new BigDecimal("12.34"))
                .fee(new BigDecimal("0.34")).type(0).timestampMillis(1000).sourceApp("synthetic")
                .description("商品说明").addNode(new AutoRecordNode("TextView", "price", "12.34", null,
                        1, 0, "example.fixture")).build();
        Intent encoded = AutoRecordIntents.createIntent("com.qianji.sdk.smoke", original);
        check("com.qianji.sdk.smoke".equals(encoded.getPackage()), "explicit destination");
        AutoRecordBill decoded = AutoRecordIntents.decode(parcelRoundTrip(encoded));
        check(original.getAmount().compareTo(decoded.getAmount()) == 0, "amount survives Android Parcel");
        check(decoded.getTimestampMillis() == 1000, "timestamp survives Parcel");
        check("商品说明".equals(decoded.getDescription()), "unicode survives Parcel");
        check(decoded.getNodes().size() == 1 && "12.34".equals(decoded.getNodes().get(0).getText()), "node arrays survive Parcel");
        Intent malformed = new Intent(encoded).putExtra("amount", "1tail");
        rejects(() -> AutoRecordIntents.decode(parcelRoundTrip(malformed)), "invalid decimal");
        rejects(() -> AutoRecordIntents.decode(new Intent("com.mutangtech.qianji.auto.GET_BILL_INFO")), "legacy Parcelable rejected");
        rejects(() -> AutoRecordIntents.decode(new Intent(encoded).putExtra("timestampMillis", 1)), "wrong primitive type");
        rejects(() -> AutoRecordIntents.createIntent("bad package", original), "invalid destination");
        AutoRecordRequest request = new AutoRecordRequest("synthetic-event-1", original);
        Intent requestIntent = AutoRecordIntents.createRequestIntent("com.qianji.sdk.smoke", request);
        AutoRecordRequest received = AutoRecordIntents.decodeRequest(parcelRoundTrip(requestIntent));
        check(request.getRequestId().equals(received.getRequestId()), "request ID survives Parcel");
        check(original.equals(received.getBill()), "complete request candidate survives Parcel");
        check(original.equals(AutoRecordIntents.decode(requestIntent)), "v1 bill decoder accepts request envelope");
        rejects(() -> AutoRecordIntents.decodeRequest(encoded), "bill-only payload cannot dispatch without request ID");
        int[] calls = {0};
        AutoRecordDispatcher dispatcher = new AutoRecordDispatcher(incoming -> {
            calls[0]++;
            return AutoRecordResult.of(AutoRecordResult.Status.SAVED);
        }, 8, 60000);
        check(calls[0] == 0, "creating and decoding Intents never invokes host");
        check(AutoRecordIntents.handle(parcelRoundTrip(requestIntent), dispatcher).getStatus()
                == AutoRecordResult.Status.SAVED, "explicit handler invokes synthetic host");
        AutoRecordResult duplicate = AutoRecordIntents.handle(parcelRoundTrip(requestIntent), dispatcher);
        check(duplicate.getStatus() == AutoRecordResult.Status.DUPLICATE
                && duplicate.getOriginalStatus() == AutoRecordResult.Status.SAVED, "request retry preserves original outcome");
        check(calls[0] == 1, "duplicate never invokes host again");
        Intent wrongIdType = new Intent(requestIntent).putExtra("requestId", 123);
        check(AutoRecordIntents.handle(parcelRoundTrip(wrongIdType), dispatcher).getStatus()
                == AutoRecordResult.Status.INVALID_REQUEST, "wrong request ID type does not dispatch");
        check(AutoRecordIntents.handle(encoded, dispatcher).getStatus()
                == AutoRecordResult.Status.INVALID_REQUEST, "bill-only handle requires request ID");
        check(AutoRecordIntents.handle(null, dispatcher).getStatus()
                == AutoRecordResult.Status.INVALID_REQUEST, "null handle is structured failure");
        check(calls[0] == 1, "invalid requests have no host side effects");
        AutoRecordDispatcher unknownHost = new AutoRecordDispatcher(incoming -> {
            throw new IllegalStateException("synthetic private data");
        }, 8, 60000);
        check(AutoRecordIntents.handle(requestIntent, unknownHost).getStatus()
                == AutoRecordResult.Status.UNKNOWN_OUTCOME, "host exception is uncertain outcome");
        check(AutoRecordIntents.handle(requestIntent, unknownHost).getOriginalStatus()
                == AutoRecordResult.Status.UNKNOWN_OUTCOME, "uncertain outcome suppresses automatic retry");
    }

    private static void receiverChecks() {
        AutoRecordBill bill = AutoRecordBill.builder().amount(new BigDecimal("12.34"))
                .type(0).timestampMillis(1000).sourceApp("synthetic")
                .description("synthetic private data").build();
        Intent encoded = AutoRecordIntents.createIntent("com.qianji.sdk.smoke", bill);
        RecordingHost untrusted = new RecordingHost();
        untrusted.trusted = false;
        ObservedIntent denied = new ObservedIntent(encoded, untrusted);
        denied.failExtras = true;
        check(AutoRecordReceiver.receive(denied, untrusted) == ReceiveResult.UNTRUSTED,
                "untrusted input is rejected before decoding");
        check(untrusted.trustCalls == 1 && denied.actionReads == 0 && denied.extrasReads == 0,
                "untrusted input never reads action or extras");
        check(untrusted.duplicateCalls == 0 && untrusted.callbackCalls == 0,
                "untrusted input never reaches duplicate hook or callback");
        check(AutoRecordReceiver.receive(null, untrusted) == ReceiveResult.UNTRUSTED,
                "trust check also precedes null payload validation");

        RecordingHost trustFailure = new RecordingHost();
        trustFailure.failTrust = true;
        ObservedIntent trustPoison = new ObservedIntent(encoded, trustFailure);
        check(AutoRecordReceiver.receive(trustPoison, trustFailure) == ReceiveResult.HOST_CHECK_FAILED,
                "trust exceptions have a fixed local result");
        check(trustPoison.actionReads == 0 && trustPoison.extrasReads == 0
                && trustFailure.callbackCalls == 0, "trust exception never inspects payload");

        RecordingHost unsupportedHost = new RecordingHost();
        for (String action : new String[]{"synthetic.unsupported", null,
                "com.mutangtech.qianji.auto.GET_BILL_INFO"}) {
            ObservedIntent unsupported = new ObservedIntent(new Intent(action), unsupportedHost);
            unsupported.failExtras = true;
            check(AutoRecordReceiver.receive(unsupported, unsupportedHost) == ReceiveResult.UNSUPPORTED_ACTION,
                    "unsupported or legacy action has a distinct result");
            check(unsupported.extrasReads == 0, "unsupported action never reads extras");
        }
        check(unsupportedHost.duplicateCalls == 0 && unsupportedHost.callbackCalls == 0,
                "unsupported actions have no host bill effects");

        RecordingHost malformedHost = new RecordingHost();
        check(AutoRecordReceiver.receive(null, malformedHost) == ReceiveResult.INVALID_PAYLOAD,
                "trusted null intent is invalid payload");
        ObservedIntent badParcel = new ObservedIntent(encoded, malformedHost);
        badParcel.failExtras = true;
        check(AutoRecordReceiver.receive(badParcel, malformedHost) == ReceiveResult.INVALID_PAYLOAD
                && badParcel.extrasReads == 1, "parcel exception becomes fixed payload failure");
        for (Intent malformed : new Intent[]{
                new Intent(encoded).putExtra("amount", "1tail"),
                new Intent(encoded).putExtra("timestampMillis", 1),
                new Intent(encoded).putExtra("version", 999),
                new Intent(encoded).putExtra("nodeTexts", new String[]{"synthetic"})}) {
            check(AutoRecordReceiver.receive(parcelRoundTrip(malformed), malformedHost)
                    == ReceiveResult.INVALID_PAYLOAD, "malformed primitive payload is rejected");
        }
        check(malformedHost.duplicateCalls == 0 && malformedHost.callbackCalls == 0,
                "malformed payload never reaches bill hooks");

        RecordingHost accepted = new RecordingHost();
        ObservedIntent observed = new ObservedIntent(parcelRoundTrip(encoded), accepted);
        check(AutoRecordReceiver.receive(observed, accepted) == ReceiveResult.ACCEPTED,
                "bill-only v1 is accepted by the host receive contract");
        check(accepted.trustCalls == 1 && observed.extrasReads == 1
                && accepted.duplicateCalls == 1 && accepted.callbackCalls == 1,
                "trusted receive decodes once and delivers once");
        check(bill.equals(accepted.delivered) && accepted.callbackThread == Thread.currentThread(),
                "callback receives only the candidate on the caller thread");
        RecordingHost envelopeHost = new RecordingHost();
        Intent envelope = AutoRecordIntents.createRequestIntent("com.qianji.sdk.smoke",
                new AutoRecordRequest("synthetic-receive-1", bill));
        check(AutoRecordReceiver.receive(parcelRoundTrip(envelope), envelopeHost) == ReceiveResult.ACCEPTED
                && bill.equals(envelopeHost.delivered), "request envelope remains bill-decoder compatible");

        RecordingHost duplicate = new RecordingHost();
        duplicate.duplicate = true;
        check(AutoRecordReceiver.receive(encoded, duplicate) == ReceiveResult.DUPLICATE
                && duplicate.duplicateCalls == 1 && duplicate.callbackCalls == 0,
                "host duplicate policy suppresses callback");
        RecordingHost duplicateFailure = new RecordingHost();
        duplicateFailure.failDuplicate = true;
        check(AutoRecordReceiver.receive(encoded, duplicateFailure) == ReceiveResult.HOST_CHECK_FAILED
                && duplicateFailure.callbackCalls == 0, "duplicate check exception suppresses callback");

        RecordingHost callbackFailure = new RecordingHost();
        callbackFailure.failCallback = true;
        ReceiveResult failed = AutoRecordReceiver.receive(encoded, callbackFailure);
        check(failed == ReceiveResult.CALLBACK_FAILED && "CALLBACK_FAILED".equals(failed.toString()),
                "callback error diagnostics contain no private exception text");
        check(callbackFailure.callbackCalls == 1 && bill.equals(callbackFailure.delivered),
                "callback failure may follow a host effect");
        callbackFailure.failCallback = false;
        check(AutoRecordReceiver.receive(encoded, callbackFailure) == ReceiveResult.ACCEPTED
                && callbackFailure.callbackCalls == 2, "adapter creates no implicit duplicate cache");
        rejects(() -> AutoRecordReceiver.receive(encoded, null), "null host is a programming error");
    }

    private static void broadcastChecks(Context context) throws InterruptedException {
        Context app = context.getApplicationContext();
        AutoRecordBill bill = AutoRecordBill.builder().amount(new BigDecimal("6.78"))
                .type(0).timestampMillis(2000).sourceApp("synthetic-broadcast").build();
        Intent intent = AutoRecordIntents.createIntent(app.getPackageName(), bill);
        RecordingHost host = new RecordingHost();
        CountDownLatch delivered = new CountDownLatch(1);
        AtomicReference<ReceiveResult> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context receivedContext, Intent receivedIntent) {
                try {
                    // Trust comes from this in-app receiver's non-exported registration,
                    // not from an action, target package, source label or Binder caller UID.
                    result.set(AutoRecordReceiver.receive(receivedIntent, host));
                } catch (RuntimeException | AssertionError unexpected) {
                    failure.set(unexpected);
                } finally {
                    delivered.countDown();
                }
            }
        };
        IntentFilter filter = new IntentFilter(intent.getAction());
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            // Before API 33, require this UID's permission, granted only to shell/system.
            // The test sends from its own UID; third-party app UIDs cannot send to it.
            app.registerReceiver(receiver, filter, "android.permission.DUMP", null);
        }
        try {
            app.sendBroadcast(intent);
            check(delivered.await(5, TimeUnit.SECONDS), "package-directed broadcast reaches onReceive");
            if (failure.get() != null) { throw new AssertionError("onReceive contract failed", failure.get()); }
            check(result.get() == ReceiveResult.ACCEPTED && host.callbackCalls == 1,
                    "real broadcast invokes host callback exactly once");
            check(bill.equals(host.delivered), "real broadcast preserves candidate fields");
            check(host.callbackThread == Looper.getMainLooper().getThread(),
                    "receiver callback runs on the registered main looper");
        } finally {
            app.unregisterReceiver(receiver);
        }
    }

    private static class RecordingHost implements AutoRecordReceiver.Host {
        private boolean trusted = true;
        private boolean duplicate;
        private boolean failTrust;
        private boolean failDuplicate;
        private boolean failCallback;
        private int trustCalls;
        private int duplicateCalls;
        private int callbackCalls;
        private AutoRecordBill delivered;
        private Thread callbackThread;

        @Override
        public boolean isTrusted() {
            trustCalls++;
            if (failTrust) { throw new IllegalStateException("synthetic private trust text"); }
            return trusted;
        }

        @Override
        public boolean isDuplicate(AutoRecordBill bill) {
            duplicateCalls++;
            if (trustCalls == 0) { throw new AssertionError("duplicate check preceded trust"); }
            if (failDuplicate) { throw new IllegalStateException("synthetic private duplicate text"); }
            return duplicate;
        }

        @Override
        public void onBill(AutoRecordBill bill) {
            callbackCalls++;
            delivered = bill;
            callbackThread = Thread.currentThread();
            if (duplicateCalls == 0) { throw new AssertionError("callback preceded duplicate check"); }
            if (failCallback) { throw new IllegalStateException("synthetic private callback text"); }
        }
    }

    private static final class ObservedIntent extends Intent {
        private final RecordingHost host;
        private int actionReads;
        private int extrasReads;
        private boolean failExtras;

        private ObservedIntent(Intent original, RecordingHost host) {
            super(original);
            this.host = host;
        }

        @Override
        public String getAction() {
            actionReads++;
            if (host.trustCalls == 0) { throw new AssertionError("action read preceded trust"); }
            return super.getAction();
        }

        @Override
        public Bundle getExtras() {
            extrasReads++;
            if (host.trustCalls == 0) { throw new AssertionError("extras read preceded trust"); }
            if (failExtras) { throw new BadParcelableException("synthetic private parcel text"); }
            return super.getExtras();
        }
    }

    private static void parserChecks() {
        AutoRecordParseResult parsed = AutoRecordParser.parse("synthetic", "支付成功 金额：￥12.34", 1000);
        check(parsed.isSuccess() && parsed.getBill().getTimestampMillis() == 1000, "Android parser preserves host event time");
        check(new BigDecimal("12.34").compareTo(parsed.getBill().getAmount()) == 0, "Android parser amount");
        check(!AutoRecordParser.parse("synthetic", "支付失败 ￥12.34", 1000).isSuccess(), "failed payment rejected");
        check(!AutoRecordParser.parse("synthetic", "支付成功 ￥12.34 ￥1.00", 1000).isSuccess(), "ambiguous message rejected");
        check(!AutoRecordParser.parse("synthetic", "支付成功 ￥12.345", 1000).isSuccess(), "parser never truncates precision");
        check(!AutoRecordParser.parse("synthetic", "支付成功 ￥12.34", -1).isSuccess(), "no current-time fallback");

        List<String> lines = Arrays.asList("支付成功", "-￥12.34", "商品说明：synthetic item",
                "商户名称：synthetic merchant", "支付方式：synthetic wallet",
                "支付时间：2026-11-29 12:34:56", "订单号：synthetic-order-1");
        AutoRecordParseResult detail = AutoRecordParser.parseLines("synthetic", lines, 2000);
        check(detail.isSuccess(), "detail lines parse on Android");
        check("synthetic-order-1".equals(detail.getOrderId()), "detail parser exposes labeled order ID");
        check(detail.getBill().getTimestampMillis() == 2000
                && detail.getBill().getType() == AutoRecordBill.TYPE_EXPENSE
                && new BigDecimal("12.34").compareTo(detail.getBill().getAmount()) == 0,
                "detail parser preserves host time, direction and major units");
        check("synthetic merchant".equals(detail.getBill().getMerchantName())
                && "synthetic wallet".equals(detail.getBill().getOutAsset())
                && "2026-11-29 12:34:56".equals(detail.getBill().getTimeText())
                && detail.getBill().getDescription().contains("synthetic item"),
                "detail fields enrich the candidate");
        check(detail.getBill().equals(AutoRecordIntents.decode(parcelRoundTrip(
                AutoRecordIntents.createIntent("com.qianji.sdk.smoke", detail.getBill())))),
                "detail candidate survives Android primitive Intent transport");
        check(!AutoRecordParser.parseLines("synthetic",
                Arrays.asList("-￥12.34", "-￥1.00", "订单号：synthetic-order-1"), 2000).isSuccess(),
                "detail parser rejects multiple amounts");
        check(!AutoRecordParser.parseLines("synthetic",
                Arrays.asList("-￥12.34", "订单号：synthetic-order-1", "订单号：synthetic-order-2"), 2000).isSuccess(),
                "detail parser rejects multiple orders");
        check(!AutoRecordParser.parseLines("synthetic", Arrays.asList("-￥12.34"), 2000).isSuccess(),
                "detail parser requires evidence beyond amount");
        check(!AutoRecordParser.parseLines("synthetic", lines, -1).isSuccess(),
                "detail parser rejects invalid host timestamp");

        long[] clock = {0};
        AutoRecordDeduplicator deduplicator = new AutoRecordDeduplicator(4, 100, () -> clock[0]);
        check(!deduplicator.isDuplicateAndRemember(detail), "first observed order is new");
        AutoRecordParseResult repeated = AutoRecordParser.parseLines("synthetic", lines, 3000);
        check(repeated.isSuccess() && deduplicator.isDuplicateAndRemember(repeated),
                "same source and order suppress another capture timestamp");
        AutoRecordParseResult otherSource = AutoRecordParser.parseLines("synthetic.other", lines, 3000);
        check(otherSource.isSuccess() && !deduplicator.isDuplicateAndRemember(otherSource),
                "order observations are scoped to source");
        check(deduplicator.size() == 2, "duplicate observations do not grow the cache");
        clock[0] = 99;
        check(deduplicator.isDuplicateAndRemember(detail), "order remains suppressed before retention boundary");
        clock[0] = 100;
        check(!deduplicator.isDuplicateAndRemember(detail), "duplicate hit does not refresh fixed retention");
        deduplicator.clear();
        check(deduplicator.size() == 0, "host can clear process-local observations");
        check(!deduplicator.isDuplicateAndRemember(parsed)
                && deduplicator.isDuplicateAndRemember(parsed), "no-order candidates use stable-field fallback");
        rejects(() -> deduplicator.isDuplicateAndRemember(
                AutoRecordParser.parse("synthetic", "支付失败 ￥12.34", 1000)),
                "failed parses are not remembered");
        check(deduplicator.size() == 1, "failed parse leaves observation cache unchanged");
    }

    private static Intent parcelRoundTrip(Intent original) {
        Parcel parcel = Parcel.obtain();
        try {
            original.writeToParcel(parcel, 0);
            parcel.setDataPosition(0);
            return Intent.CREATOR.createFromParcel(parcel);
        } finally {
            parcel.recycle();
        }
    }

    private static void databaseChecks(Context context) throws Exception {
        File fixture = File.createTempFile("qianji-sdk-fixture-", ".db", context.getCacheDir());
        try {
            createFixture(fixture);
            byte[] before = sha256(fixture);
            Scope local = Scope.of("", -1);
            try (QianjiDatabaseReader reader = QianjiDatabaseReader.openReadOnly(fixture)) {
                check(reader.getSourceSchemaVersion() == 128, "source version");
                check(reader.readBooks(local, 100).size() == 1, "book owner filter");
                check(reader.readBooks(Scope.of("member", 42), 100).size() == 1, "shared book lookup");
                check(reader.readBooks(Scope.of("stranger", 42), 100).size() == 1, "shared scope filters by book; it does not authorize callers");
                check(reader.readBooks(Scope.of("other", -1), 100).size() == 1, "default book exact user filter");
                List<Bill> localBills = reader.readBills(local, 100, 200, 100);
                check(localBills.size() == 1, "default-user and half-open time filter; deleted bills excluded");
                check(localBills.get(0).getBillId() == 1, "expected local bill");
                check(new BigDecimal("12.34").compareTo(localBills.get(0).getMoney()) == 0, "SQLite REAL remains major units");
                check(reader.readBills(Scope.of("owner", 42), 100, 200, 100).size() == 2, "shared book includes all authors");
                check(reader.readBills(local, 0, 300, 1).size() == 1, "query row limit");
                check(reader.readCategories(local, 100).size() == 1, "default category exact user");
                check(reader.readCategories(Scope.of("u10001", -1), 100).size() == 1, "explicit legacy sentinel");
                check(reader.readCategories(Scope.of("owner", 42), 100).size() == 1, "shared category ignores author");
                List<Budget> budgets = reader.readBudgets(local, 100);
                check(budgets.size() == 1 && budgets.get(0).getMoney().compareTo(new BigDecimal("100")) == 0, "budget mapping");
                check(reader.readBudgets(Scope.of("owner", 42), 100).size() == 1, "shared budget filter");
                rejects(() -> reader.readBills(local, 0, 1, 0), "zero limit rejected");
                rejects(() -> reader.readBills(local, 0, 1, 1001), "large limit rejected");
                rejects(() -> reader.readBills(local, 200, 100, 10), "inverted range rejected");
                check(reader.readCategories(Scope.of("' OR 1=1 --", -1), 100).isEmpty(), "bound query parameters");
            }
            check(Arrays.equals(before, sha256(fixture)), "database file unchanged after reads and close");
            QianjiDatabaseReader closed = QianjiDatabaseReader.openReadOnly(fixture);
            closed.close();
            closed.close();
            rejects(() -> closed.readBooks(local, 1), "closed reader rejects query");
        } finally {
            deleteFixture(fixture);
        }
        File invalid = File.createTempFile("qianji-sdk-wrong-schema-", ".db", context.getCacheDir());
        try {
            try (SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(invalid, null)) {
                db.execSQL("CREATE TABLE unrelated (id INTEGER)");
            }
            byte[] before = sha256(invalid);
            rejects(() -> closeIfOpened(invalid), "unsupported schema rejected");
            check(Arrays.equals(before, sha256(invalid)), "unsupported database unchanged");
        } finally {
            deleteFixture(invalid);
        }
        File corrupt = File.createTempFile("qianji-sdk-corrupt-", ".db", context.getCacheDir());
        try {
            try (FileOutputStream output = new FileOutputStream(corrupt)) {
                output.write(new byte[]{1, 2, 3, 4, 5});
            }
            byte[] before = sha256(corrupt);
            rejects(() -> closeIfOpened(corrupt), "corrupt database rejected");
            check(corrupt.isFile() && Arrays.equals(before, sha256(corrupt)), "corruption handler preserves supplied file");
        } finally {
            deleteFixture(corrupt);
        }
    }

    private static void closeIfOpened(File file) {
        try (QianjiDatabaseReader ignored = QianjiDatabaseReader.openReadOnly(file)) {
            // An incompatible schema must fail before returning a reader.
        }
    }

    private static void createFixture(File fixture) {
        try (SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(fixture, null)) {
            db.disableWriteAheadLogging();
            db.setVersion(128);
            db.execSQL("CREATE TABLE user_book (_id INTEGER PRIMARY KEY, BOOK_ID INTEGER, USERID TEXT, NAME TEXT, COVER TEXT, createtime INTEGER, updatetime INTEGER, TYPE INTEGER, VISIBLE INTEGER, SORT INTEGER, MEMBER_COUNT INTEGER, MEMBER_ID TEXT, TYPENAME TEXT, EXPIRED INTEGER, CONFIG TEXT)");
            db.execSQL("CREATE TABLE category (_id INTEGER PRIMARY KEY, NAME TEXT, TYPE INTEGER, SORT INTEGER, ICON TEXT, EDITABLE INTEGER, bookid INTEGER, USER_ID TEXT, PARENT_ID INTEGER, LEVEL INTEGER)");
            db.execSQL("CREATE TABLE user_bill (_id INTEGER PRIMARY KEY, billid INTEGER, USERID TEXT, TIME INTEGER, TYPE INTEGER, REMARK TEXT, MONEY REAL, STATUS INTEGER, CATEGORY_ID INTEGER, IMAGES TEXT, PAYTYPE INTEGER, updatetime INTEGER, createtime INTEGER, PLATFORM INTEGER, ASSETID INTEGER, FROMID INTEGER, TARGETID INTEGER, EXTRA TEXT, DESCINFO TEXT, bookid INTEGER, USERNAME TEXT, FROMACT TEXT, TARGETACT TEXT, IMPORT_PACK_ID INTEGER, BOOK_NAME TEXT)");
            db.execSQL("CREATE TABLE user_budget (_ID INTEGER PRIMARY KEY, BOOK_ID INTEGER, USERID TEXT, TYPE INTEGER, TYPE_INFO TEXT, FLAG INTEGER, CATEGORY_ID INTEGER, CREATETIME INTEGER, MONEY REAL)");
            db.execSQL("INSERT INTO user_book (_id,BOOK_ID,USERID,NAME,VISIBLE,MEMBER_ID) VALUES (1,-1,'','fixture local',0,NULL),(2,42,'owner','fixture shared',1,'member'),(3,-1,'other','other local',1,NULL)");
            db.execSQL("INSERT INTO category (_id,NAME,bookid,USER_ID) VALUES (1,'local',-1,''),(2,'sentinel',-1,'u10001'),(3,'shared',42,'other')");
            db.execSQL("INSERT INTO user_budget (_ID,BOOK_ID,USERID,MONEY) VALUES (1,-1,'',100),(2,-1,'other',200),(3,42,'other',300)");
            insertBill(db, 1, "", -1, 100, 1);
            insertBill(db, 2, "", -1, 150, 0);
            insertBill(db, 3, "other", -1, 120, 1);
            insertBill(db, 4, "", -1, 200, 1);
            insertBill(db, 5, "owner", 42, 100, 1);
            insertBill(db, 6, "other", 42, 110, 2);
            insertBill(db, 7, "", -1, 99, 1);
        }
    }

    private static void insertBill(SQLiteDatabase db, long id, String user, long bookId, long seconds, int status) {
        ContentValues row = new ContentValues();
        row.put("_id", id); row.put("billid", id); row.put("USERID", user); row.put("bookid", bookId);
        row.put("TIME", seconds); row.put("TYPE", 0); row.put("MONEY", 12.34); row.put("STATUS", status);
        row.put("REMARK", "synthetic");
        db.insertOrThrow("user_bill", null, row);
    }

    private static byte[] sha256(File file) throws Exception {
        MessageDigest hash = MessageDigest.getInstance("SHA-256");
        try (FileInputStream stream = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) { hash.update(buffer, 0, count); }
        }
        return hash.digest();
    }

    private static void deleteFixture(File file) {
        // All files were generated by this check in the consumer's private cache.
        SQLiteDatabase.deleteDatabase(file);
    }

    private static void check(boolean condition, String label) {
        if (!condition) { throw new AssertionError(label); }
        checks++;
    }
    private static void rejects(Runnable action, String label) {
        try { action.run(); } catch (RuntimeException expected) { checks++; return; }
        throw new AssertionError(label + ": expected rejection");
    }
}
