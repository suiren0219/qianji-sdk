package com.qianji.sdk;

import com.qianji.sdk.autorecord.AutoRecordBill;
import com.qianji.sdk.autorecord.AutoRecordDispatcher;
import com.qianji.sdk.autorecord.AutoRecordNode;
import com.qianji.sdk.autorecord.AutoRecordParseResult;
import com.qianji.sdk.autorecord.AutoRecordParser;
import com.qianji.sdk.autorecord.AutoRecordProtocol;
import com.qianji.sdk.autorecord.AutoRecordRequest;
import com.qianji.sdk.autorecord.AutoRecordResult;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Dependency-free JVM regression checks for automatic recording. */
public final class AutoRecordSelfTest {
    private static int checks;

    private AutoRecordSelfTest() {
    }

    /** Runs all automatic-recording checks and returns the number of checks run. */
    public static int run() {
        int before = checks;
        parserCases();
        dispatcherCases();
        requestProtocolCases();
        return checks - before;
    }

    public static void main(String[] args) {
        System.out.println("PASS: " + run() + " auto-record checks");
    }

    private static void parserCases() {
        long eventTime = 1700000000123L;
        AutoRecordParseResult chineseExpense = AutoRecordParser.parse(
                "com.example.pay", "支付成功：￥12.34，感谢使用", eventTime);
        check(chineseExpense.isSuccess(), "Chinese expense parses");
        decimal("12.34", chineseExpense.getBill().getAmount(), "Chinese amount");
        check(chineseExpense.getBill().getType() == AutoRecordBill.TYPE_EXPENSE,
                "Chinese expense type");
        check(chineseExpense.getBill().getTimestampMillis() == eventTime,
                "event timestamp is preserved");
        check("com.example.pay".equals(chineseExpense.getBill().getSourceApp()),
                "source app is preserved");

        AutoRecordParseResult chineseIncome = AutoRecordParser.parse(
                "com.example.bank", "收款到账，金额：88.00 元", 1700000000999L);
        check(chineseIncome.isSuccess(), "Chinese income parses");
        decimal("88.00", chineseIncome.getBill().getAmount(), "Chinese income amount");
        check(chineseIncome.getBill().getType() == AutoRecordBill.TYPE_INCOME,
                "Chinese income type");

        AutoRecordParseResult englishExpense = AutoRecordParser.parse(
                "com.example.shop", "Payment successful; amount: 23.45 CNY", eventTime);
        check(englishExpense.isSuccess(), "English expense parses");
        decimal("23.45", englishExpense.getBill().getAmount(), "English amount");
        check(englishExpense.getBill().getType() == AutoRecordBill.TYPE_EXPENSE,
                "English expense type");

        AutoRecordParseResult englishIncome = AutoRecordParser.parse(
                "com.example.bank", "Income received, amount 7.50 CNY", eventTime);
        check(englishIncome.isSuccess(), "English income parses");
        check(englishIncome.getBill().getType() == AutoRecordBill.TYPE_INCOME,
                "English income type");
        decimal("7.50", englishIncome.getBill().getAmount(), "English income amount");
        check(englishIncome.getCode() == AutoRecordParseResult.Code.NONE,
                "successful parse has no error code");

        expectParserCode("支付失败 ￥9.99", AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION,
                "failed transaction rejected");
        expectParserCode("支付成功 ￥9.99，但最终失败", AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION,
                "failure overrides a success label");
        expectParserCode("Payment pending; amount: 9.99", AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION,
                "pending transaction rejected");
        expectParserCode("支付成功，状态未到账 ￥9.99", AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION,
                "unfinished transaction overrides a success label");
        expectParserCode("Payment canceled; paid amount: 9.99", AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION,
                "canceled transaction rejected");
        for (String negated : new String[]{"未收款成功", "未收款到账", "未收入到账", "未支出成功", "支付不成功"}) {
            expectParserCode(negated + " 金额12.00", AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION,
                    "negated success label rejected");
        }
        expectParserCode("支付成功 ￥12.34，金额 1.00", AutoRecordParseResult.Code.AMBIGUOUS_AMOUNT,
                "multiple amounts rejected");
        for (String malformed : new String[]{"1.2.3", "1e2", "1,234.00", "1.001", "-1.00",
                "+1.00", "01.00", "0.00", "10000000000", "1.00tail", "12万", "12亿",
                "1，234.56", "12.3４", "12\uD835\uDFD2", "12．34", "12٫34", "12元万", "12元４"}) {
            expectParserCode("支付成功 ￥" + malformed, AutoRecordParseResult.Code.INVALID_AMOUNT,
                    "malformed amount rejected");
        }
        check(AutoRecordParser.parse("fixture", "支付成功 ￥12.00元，感谢使用", eventTime).isSuccess(),
                "yuan suffix and sentence punctuation accepted");
        check(AutoRecordParser.parse("fixture", "支付成功 ￥12.00，感谢使用", eventTime).isSuccess(),
                "Chinese punctuation does not continue an amount");
        expectParserCode("支付成功，订单号 123456", AutoRecordParseResult.Code.AMOUNT_NOT_FOUND,
                "bare order number is not an amount");
        expectParserCode("金额 1.00", AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED,
                "success type must be explicit");
        expectParserCode("支付成功并收款到账 ￥1.00", AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED,
                "ambiguous income and expense rejected");
        expectParserCode("退款成功，支付成功 ￥1.00", AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION,
                "unsupported refund rejected");
        expectParserCode("Payment successful, amount: 1.00 USD", AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION,
                "unsupported currency rejected");
        expectParserCode(null, AutoRecordParseResult.Code.EMPTY_TEXT, "null text rejected");
        expectParserCode(" \n\t", AutoRecordParseResult.Code.EMPTY_TEXT, "blank text rejected");
        expectParserCode("支付成功 ￥1.00" + (char) 1, AutoRecordParseResult.Code.INVALID_TEXT,
                "control character rejected");
        expectParserCode("支付成功 ￥1.00", AutoRecordParseResult.Code.INVALID_TIMESTAMP,
                "negative timestamp has no current-time fallback", -1L);
        expectParserCode("支付成功 ￥1.00", AutoRecordParseResult.Code.INVALID_TIMESTAMP,
                "out-of-range timestamp has no current-time fallback", 253402300800000L);
        expectParserCode(repeat('x', 4097), AutoRecordParseResult.Code.INVALID_TEXT,
                "overlong input rejected", eventTime);
        expectParserCode("支付成功 ￥1.00", AutoRecordParseResult.Code.INVALID_SOURCE,
                "overlong source rejected", repeat('s', 129), eventTime);
        expectParserCode("支付成功 ￥1.00", AutoRecordParseResult.Code.INVALID_SOURCE,
                "null source rejected", null, eventTime);
        expectParserCode("支付成功 ￥1.00", AutoRecordParseResult.Code.INVALID_SOURCE,
                "blank source rejected", " ", eventTime);
        String prefix = "支付成功 ￥1.00 ";
        AutoRecordParseResult atLengthLimit = AutoRecordParser.parse(repeat('s', 128),
                prefix + repeat('x', 4096 - prefix.length()), eventTime);
        check(atLengthLimit.isSuccess(), "exact source and text length limits accepted");

        AutoRecordParseResult zeroTime = AutoRecordParser.parse(
                "fixture", "支付成功 ￥1.00", 0L);
        check(zeroTime.isSuccess(), "explicit zero timestamp accepted");
        check(zeroTime.getBill().getTimestampMillis() == 0L,
                "parser does not replace timestamp with current time");

        String privateText = "支付成功 ￥123.45 private-payment-detail";
        AutoRecordParseResult privateResult = AutoRecordParser.parse("private-source", privateText, eventTime);
        check(privateResult.isSuccess(), "private parser fixture succeeds");
        check(!privateResult.toString().contains(privateText), "parser result does not echo private input");
        check(!privateResult.toString().contains("123.45"), "parser result omits amount");
        check(!privateResult.toString().contains("private-source"), "parser result omits source");
        check(!privateResult.getBill().toString().contains("123.45"), "parsed bill omits amount");
        AutoRecordParseResult privateFailure = AutoRecordParser.parse(
                "private-source", "支付失败 ￥123.45 private-payment-detail", eventTime);
        check(!privateFailure.toString().contains("private-payment-detail")
                && !privateFailure.toString().contains("123.45"), "parse failure does not echo input");
    }

    private static void dispatcherCases() {
        retainedOutcome(AutoRecordResult.Status.SAVED);
        retainedOutcome(AutoRecordResult.Status.CANCELED);
        retainedOutcome(AutoRecordResult.Status.UNKNOWN_OUTCOME);

        retryableOutcome(AutoRecordResult.Status.BUSY);
        retryableOutcome(AutoRecordResult.Status.VALIDATION_ERROR);
        retryableOutcome(AutoRecordResult.Status.INFRASTRUCTURE_ERROR);

        AtomicInteger conflictCalls = new AtomicInteger();
        AutoRecordDispatcher conflictDispatcher = new AutoRecordDispatcher(request -> {
            conflictCalls.incrementAndGet();
            return AutoRecordResult.of(AutoRecordResult.Status.SAVED);
        }, 4, 1000L, () -> 100L);
        AutoRecordRequest original = request("conflict-id", "1.00");
        AutoRecordRequest changed = request("conflict-id", "2.00");
        check(status(conflictDispatcher.dispatch(original)) == AutoRecordResult.Status.SAVED,
                "first ID dispatch saves");
        check(status(conflictDispatcher.dispatch(changed)) == AutoRecordResult.Status.ID_CONFLICT,
                "same ID with different content conflicts");
        check(conflictCalls.get() == 1, "ID conflict does not invoke host");

        long[] clock = {100L};
        AtomicInteger expiryCalls = new AtomicInteger();
        AutoRecordDispatcher expiryDispatcher = new AutoRecordDispatcher(request -> {
            expiryCalls.incrementAndGet();
            return AutoRecordResult.of(AutoRecordResult.Status.SAVED);
        }, 4, 10L, () -> clock[0]);
        AutoRecordRequest expiring = request("expiry-id", "3.00");
        check(status(expiryDispatcher.dispatch(expiring)) == AutoRecordResult.Status.SAVED,
                "expiry first dispatch saves");
        clock[0] = 109L;
        check(status(expiryDispatcher.dispatch(expiring)) == AutoRecordResult.Status.DUPLICATE,
                "retry before expiry is duplicate");
        clock[0] = 110L;
        check(status(expiryDispatcher.dispatch(expiring)) == AutoRecordResult.Status.SAVED,
                "entry expires at retention boundary");
        check(expiryCalls.get() == 2, "duplicate retry does not slide expiry");

        AtomicInteger capacityCalls = new AtomicInteger();
        AutoRecordDispatcher capacityDispatcher = new AutoRecordDispatcher(request -> {
            capacityCalls.incrementAndGet();
            return AutoRecordResult.of(AutoRecordResult.Status.SAVED);
        }, 1, 1000L, () -> 100L);
        check(status(capacityDispatcher.dispatch(request("full-a", "4.00"))) == AutoRecordResult.Status.SAVED,
                "capacity first dispatch saves");
        check(status(capacityDispatcher.dispatch(request("full-b", "5.00"))) == AutoRecordResult.Status.BUSY,
                "full cache returns busy");
        check(capacityCalls.get() == 1, "full cache does not invoke host");

        simultaneousInFlightDoesNotInterlock();
        callbackExceptionIsUnknownAndRetained();
        callbackErrorDoesNotLeakCapacity();
        check(!request("private-id", "6.00").toString().contains("private-id"),
                "request toString does not echo ID");
        check(!bill("private-source", "secret-description", "6.00").toString().contains("secret-description"),
                "bill toString does not echo private text");
    }

    private static void retainedOutcome(AutoRecordResult.Status expected) {
        AtomicInteger calls = new AtomicInteger();
        AutoRecordDispatcher dispatcher = new AutoRecordDispatcher(request -> {
            calls.incrementAndGet();
            return AutoRecordResult.of(expected);
        }, 4, 1000L, () -> 100L);
        AutoRecordRequest request = request("retained-" + expected.name(), "7.00");
        AutoRecordResult first = dispatcher.dispatch(request);
        AutoRecordResult second = dispatcher.dispatch(request);
        check(status(first) == expected, expected + " is returned from host");
        check(status(second) == AutoRecordResult.Status.DUPLICATE,
                expected + " is retained as duplicate");
        check(second.getOriginalStatus() == expected,
                expected + " duplicate preserves original status");
        check(calls.get() == 1, expected + " callback runs once");
    }

    private static void retryableOutcome(AutoRecordResult.Status expected) {
        AtomicInteger calls = new AtomicInteger();
        AutoRecordDispatcher dispatcher = new AutoRecordDispatcher(request -> {
            calls.incrementAndGet();
            return AutoRecordResult.of(expected);
        }, 4, 1000L, () -> 100L);
        AutoRecordRequest request = request("retry-" + expected.name(), "8.00");
        check(status(dispatcher.dispatch(request)) == expected,
                expected + " is returned from host");
        check(status(dispatcher.dispatch(request)) == expected,
                expected + " releases ID for retry");
        check(calls.get() == 2, expected + " callback is retried");
    }

    private static void simultaneousInFlightDoesNotInterlock() {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicLong clock = new AtomicLong(100L);
        AtomicInteger calls = new AtomicInteger();
        AutoRecordDispatcher dispatcher = new AutoRecordDispatcher(request -> {
            calls.incrementAndGet();
            if ("flight-a".equals(request.getRequestId())) {
                entered.countDown();
                try {
                    if (!release.await(30, TimeUnit.SECONDS)) {
                        throw new AssertionError("first callback was not released");
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("first callback interrupted", interrupted);
                }
            }
            return AutoRecordResult.of(AutoRecordResult.Status.SAVED);
        }, 2, 10L, clock::get);
        AutoRecordRequest first = request("flight-a", "9.00");
        ExecutorService executor = Executors.newFixedThreadPool(2, task -> {
            Thread thread = new Thread(task, "auto-record-self-test");
            thread.setDaemon(true);
            return thread;
        });
        Future<AutoRecordResult> firstResult = executor.submit(() -> dispatcher.dispatch(first));
        try {
            await(entered, "first callback entered");
            clock.set(1000L);
            check(status(completed(executor.submit(() -> dispatcher.dispatch(first)),
                    "same in-flight dispatch completes")) == AutoRecordResult.Status.BUSY,
                    "same in-flight ID stays busy after retention duration");
            check(status(completed(executor.submit(() -> dispatcher.dispatch(request("flight-a", "9.01"))),
                    "in-flight conflict completes")) == AutoRecordResult.Status.ID_CONFLICT,
                    "different content conflicts while ID is in flight");
            check(status(completed(executor.submit(() -> dispatcher.dispatch(request("flight-b", "10.00"))),
                    "different ID completes before first is released")) == AutoRecordResult.Status.SAVED,
                    "different in-flight ID is not globally blocked");
            check(status(completed(executor.submit(() -> dispatcher.dispatch(request("flight-c", "11.00"))),
                    "full in-flight cache responds")) == AutoRecordResult.Status.BUSY,
                    "in-flight entry consumes capacity");
            release.countDown();
            check(status(completed(firstResult, "first dispatch completed")) == AutoRecordResult.Status.SAVED,
                    "first in-flight dispatch completes");
            check(calls.get() == 2, "only two distinct accepted requests invoke host");
            clock.set(1009L);
            AutoRecordResult duplicate = dispatcher.dispatch(first);
            check(status(duplicate) == AutoRecordResult.Status.DUPLICATE
                    && duplicate.getOriginalStatus() == AutoRecordResult.Status.SAVED,
                    "retention starts at callback completion");
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    private static void callbackExceptionIsUnknownAndRetained() {
        AtomicInteger calls = new AtomicInteger();
        AutoRecordDispatcher dispatcher = new AutoRecordDispatcher(request -> {
            calls.incrementAndGet();
            throw new IllegalStateException("private callback detail");
        }, 4, 1000L, () -> 100L);
        AutoRecordRequest request = request("exception-id", "11.00");
        AutoRecordResult first = dispatcher.dispatch(request);
        AutoRecordResult second = dispatcher.dispatch(request);
        check(status(first) == AutoRecordResult.Status.UNKNOWN_OUTCOME,
                "callback exception becomes unknown");
        check(status(second) == AutoRecordResult.Status.DUPLICATE,
                "unknown callback outcome is retained");
        check(second.getOriginalStatus() == AutoRecordResult.Status.UNKNOWN_OUTCOME,
                "duplicate preserves unknown outcome");
        check(calls.get() == 1, "exception callback is not retried automatically");
        check(!first.toString().contains("private callback detail"),
                "callback failure detail is not echoed");
    }

    private static void callbackErrorDoesNotLeakCapacity() {
        AtomicInteger calls = new AtomicInteger();
        long[] clock = {100L};
        AssertionError hostError = new AssertionError("synthetic host failure");
        AutoRecordDispatcher dispatcher = new AutoRecordDispatcher(incoming -> {
            if (calls.incrementAndGet() == 1) { throw hostError; }
            return AutoRecordResult.of(AutoRecordResult.Status.SAVED);
        }, 1, 10L, () -> clock[0]);
        AutoRecordRequest request = request("error-id", "12.00");
        try {
            dispatcher.dispatch(request);
            throw new AssertionError("host Error must propagate");
        } catch (AssertionError failure) {
            check(failure == hostError, "original host Error propagates");
        }
        AutoRecordResult retry = dispatcher.dispatch(request);
        check(retry.getStatus() == AutoRecordResult.Status.DUPLICATE
                && retry.getOriginalStatus() == AutoRecordResult.Status.UNKNOWN_OUTCOME,
                "Error leaves retained unknown outcome instead of in-flight BUSY");
        check(calls.get() == 1, "Error retry does not invoke host");
        clock[0] = 110L;
        check(dispatcher.dispatch(request("after-error", "13.00")).getStatus() == AutoRecordResult.Status.SAVED,
                "Error entry expires and releases capacity");
        check(calls.get() == 2, "host resumes after Error entry expiry");
    }

    private static void requestProtocolCases() {
        AutoRecordBill bill = bill("fixture", "12.34");
        AutoRecordRequest request = new AutoRecordRequest("request-roundtrip-1", bill);
        Map<String, Object> billExtras = AutoRecordProtocol.encode(bill);
        check(!billExtras.containsKey(AutoRecordProtocol.EXTRA_REQUEST_ID),
                "legacy bill encoding remains request-free");

        Map<String, Object> requestExtras = AutoRecordProtocol.encodeRequest(request);
        check("request-roundtrip-1".equals(requestExtras.get(AutoRecordProtocol.EXTRA_REQUEST_ID)),
                "request encoding includes request ID");
        AutoRecordRequest decoded = AutoRecordProtocol.decodeRequest(
                AutoRecordProtocol.ACTION_RECORD, requestExtras);
        check(request.getRequestId().equals(decoded.getRequestId()), "request ID round trip");
        check(request.getBill().equals(decoded.getBill()), "request bill round trip");

        Map<String, Object> missingId = new HashMap<>(requestExtras);
        missingId.remove(AutoRecordProtocol.EXTRA_REQUEST_ID);
        rejects(() -> AutoRecordProtocol.decodeRequest(
                AutoRecordProtocol.ACTION_RECORD, missingId), "missing request ID rejected");
        Map<String, Object> wrongIdType = new HashMap<>(requestExtras);
        wrongIdType.put(AutoRecordProtocol.EXTRA_REQUEST_ID, Integer.valueOf(1));
        rejects(() -> AutoRecordProtocol.decodeRequest(
                AutoRecordProtocol.ACTION_RECORD, wrongIdType), "wrong request ID type rejected");
        rejects(() -> AutoRecordProtocol.decodeRequest("unsupported.action", requestExtras),
                "request action rejected");
    }

    private static AutoRecordResult.Status status(AutoRecordResult result) {
        check(result != null, "dispatcher returns a result");
        return result.getStatus();
    }

    private static AutoRecordRequest request(String requestId, String amount) {
        return new AutoRecordRequest(requestId, bill("fixture", amount));
    }

    private static AutoRecordBill bill(String source, String amount) {
        return bill(source, null, amount);
    }

    private static AutoRecordBill bill(String source, String description, String amount) {
        return AutoRecordBill.builder().amount(new BigDecimal(amount))
                .type(AutoRecordBill.TYPE_EXPENSE).timestampMillis(1000L)
                .sourceApp(source).description(description).build();
    }

    private static void expectParserCode(String text, AutoRecordParseResult.Code expected, String label) {
        expectParserCode(text, expected, label, "fixture", 1000L);
    }

    private static void expectParserCode(String text, AutoRecordParseResult.Code expected,
            String label, long timestamp) {
        expectParserCode(text, expected, label, "fixture", timestamp);
    }

    private static void expectParserCode(String text, AutoRecordParseResult.Code expected,
            String label, String source, long timestamp) {
        AutoRecordParseResult result = AutoRecordParser.parse(source, text, timestamp);
        check(!result.isSuccess() && result.getCode() == expected, label);
    }

    private static void decimal(String expected, BigDecimal actual, String label) {
        check(new BigDecimal(expected).compareTo(actual) == 0, label);
    }

    private static String repeat(char character, int count) {
        return String.valueOf(character).repeat(count);
    }

    private static void await(CountDownLatch latch, String label) {
        try {
            check(latch.await(2, TimeUnit.SECONDS), label);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(label + ": interrupted");
        }
    }

    private static AutoRecordResult completed(Future<AutoRecordResult> future, String label) {
        try {
            return future.get(3, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(label + ": interrupted", interrupted);
        } catch (ExecutionException | TimeoutException failure) {
            throw new AssertionError(label, failure);
        }
    }

    private static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
        checks++;
    }

    private static void rejects(Runnable action, String label) {
        try {
            action.run();
        } catch (RuntimeException expected) {
            checks++;
            return;
        }
        throw new AssertionError(label + ": expected rejection");
    }
}
