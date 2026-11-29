package com.qianji.sdk;

import com.qianji.sdk.autorecord.AutoRecordBill;
import com.qianji.sdk.autorecord.AutoRecordDeduplicator;
import com.qianji.sdk.autorecord.AutoRecordNode;
import com.qianji.sdk.autorecord.AutoRecordParseResult;
import com.qianji.sdk.autorecord.AutoRecordParser;
import com.qianji.sdk.autorecord.AutoRecordProtocol;
import com.qianji.sdk.data.Bill;
import com.qianji.sdk.data.BillAmounts;
import com.qianji.sdk.data.BillTypes;
import com.qianji.sdk.data.Book;
import com.qianji.sdk.data.Budget;
import com.qianji.sdk.data.BudgetPeriod;
import com.qianji.sdk.data.CurrencyValues;
import com.qianji.sdk.data.EpochTime;
import com.qianji.sdk.data.Money;
import com.qianji.sdk.data.Scope;
import com.qianji.sdk.data.TimeRange;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Dependency-free executable regression checks; all records are synthetic. */
public final class SdkSelfTest {
    private static int checks;

    public static void main(String[] args) {
        dataSemantics();
        periodBoundaries();
        protocolRoundTrip();
        protocolRejectsMalformedInput();
        detailParserCases();
        detailParserBoundaries();
        enrichmentCases();
        deduplicatorCases();
        int autoRecordChecks = AutoRecordSelfTest.run();
        System.out.println("PASS: " + checks + " core checks, " + autoRecordChecks + " auto-record checks");
    }

    private static void dataSemantics() {
        Scope offline = Scope.of("", -1);
        check(offline.matchesRecord(-1, ""), "offline default book");
        check(!offline.matchesRecord(-1, "u10001"), "sentinel is not implicit");
        check(!offline.matchesRecord(-1, null), "SQL null remains distinct");
        check(!offline.matchesRecord(42, ""), "book isolation");
        check(Scope.of("owner", 42).matchesRecord(42, "other-author"), "shared-book authors");
        rejects(() -> Scope.of(null, -1), "user must be explicit");
        Book book = Book.builder().bookId(null).userId("owner").memberId("member").visible(0).build();
        check(book.getBookId() == null, "nullable book ID");
        check(book.isAccessibleTo("owner") && book.isAccessibleTo("member"), "book owner/member");
        check(!book.isAccessibleTo("mem") && !book.isAccessibleTo(null), "exact member match");
        Bill bill = Bill.builder().money(12.34).type(BillTypes.SPEND).timeInSec(1000).build();
        decimal("12.34", bill.getMoney(), "major-unit double adaptation");
        decimal("0.3", Money.add(Money.fromDouble(0.1), Money.fromDouble(0.2)), "decimal sum");
        rejects(() -> Money.fromDouble(Double.NaN), "NaN rejected");
        rejects(() -> Money.fromDouble(Double.POSITIVE_INFINITY), "infinity rejected");
        check(EpochTime.secondsFromMillis(-1) == -1, "negative epoch floor division");
        check(EpochTime.millisFromSeconds(1000) == 1000000, "seconds to milliseconds");
        rejects(() -> EpochTime.millisFromSeconds(Long.MAX_VALUE), "epoch overflow");
        check(BillTypes.REIMBURSABLE == 5 && BillTypes.REFUND == 20, "reimbursement is not refund");
        check(BillTypes.isAllSpend(BillTypes.SPEND), "spend classification");
        check(BillTypes.isAllIncome(BillTypes.INCOME), "income classification");
        check(BillTypes.isAllTransfer(BillTypes.TRANSFER), "transfer classification");
        check(!BillTypes.isKnown(999), "unknown type is not inferred");
        CurrencyValues values = new CurrencyValues("USD", bd("12.34"), "EUR", bd("11.20"), "CNY", bd("88.00"));
        decimal("11.34", BillAmounts.moneyForStat(bill, values, bd("-1"), "USD"), "source fee absolute value");
        decimal("11.20", BillAmounts.moneyForStat(bill, values, bd("1"), "EUR"), "target currency value");
        decimal("88.00", BillAmounts.moneyForStat(bill, values, bd("1"), "CNY"), "base currency value");
        decimal("12.34", BillAmounts.moneyForStat(bill, values, bd("1"), "JPY"), "unmatched currency preserves original");
        decimal("-2", BillAmounts.realMoney(bd("10"), bd("8"), bd("4")), "refund remainder is not clamped");
        Budget budget = Budget.builder().money(bd("100")).used(bd("120")).build();
        decimal("-20", budget.getLeft(), "over-budget remainder");
    }

    private static void periodBoundaries() {
        TimeRange leap = BudgetPeriod.month(2024, 2).toTimeRange(TimeZone.getTimeZone("UTC"), 1);
        check(leap.getStartInSec() == epoch("2024-02-01T00:00:00Z"), "leap month start");
        check(leap.getEndInSec() == epoch("2024-03-01T00:00:00Z") - 1, "leap month inclusive end");
        check(leap.contains(epoch("2024-02-29T23:59:59Z")), "leap day included");
        check(!leap.contains(epoch("2024-03-01T00:00:00Z")), "next month excluded");
        TimeRange dst = BudgetPeriod.month(2024, 3).toTimeRange(TimeZone.getTimeZone("America/New_York"), 1);
        check(dst.getStartInSec() == epoch("2024-03-01T05:00:00Z"), "explicit zone start");
        check(dst.getEndInSec() == epoch("2024-04-01T04:00:00Z") - 1, "DST calendar boundary");
        rejects(() -> BudgetPeriod.month(2024, 13), "invalid month");
        rejects(() -> BudgetPeriod.month(2024, 1).toTimeRange(TimeZone.getTimeZone("UTC"), 29), "ambiguous start day rejected");
        check(!BudgetPeriod.fromLegacy(3, "unknown-range").isPresent(), "unknown legacy period remains unknown");
        rejects(() -> TimeRange.ofSeconds(2, 1), "inverted range");
    }

    private static void protocolRoundTrip() {
        List<AutoRecordNode> nodes = new ArrayList<>();
        nodes.add(new AutoRecordNode("TextView", "price", "12.34", null, 2, 0, "example.source"));
        AutoRecordBill bill = AutoRecordBill.builder().amount(bd("12.34")).type(0).timestampMillis(0)
                .sourceApp("fixture").description("测试商品").merchantName("测试商户")
                .fee(bd("0.34")).nodes(nodes).build();
        nodes.clear();
        check(bill.getNodes().size() == 1, "defensive node list copy");
        rejects(() -> bill.getNodes().clear(), "immutable node list");
        Map<String, Object> extras = AutoRecordProtocol.encode(bill);
        AutoRecordBill decoded = AutoRecordProtocol.decode(AutoRecordProtocol.ACTION_RECORD, extras);
        decimal("12.34", decoded.getAmount(), "protocol amount");
        decimal("0.34", decoded.getFee(), "protocol fee");
        check(decoded.getTimestampMillis() == 0, "explicit zero epoch accepted");
        check(decoded.getType() == 0, "explicit zero type accepted");
        check("测试商品".equals(decoded.getDescription()), "unicode text round trip");
        check(decoded.getNodes().size() == 1 && "price".equals(decoded.getNodes().get(0).getViewId()), "parallel node arrays");
        ((String[]) extras.get("nodeTexts"))[0] = "changed";
        check("12.34".equals(bill.getNodes().get(0).getText()), "encode arrays do not mutate DTO");
    }

    private static void protocolRejectsMalformedInput() {
        rejects(() -> AutoRecordBill.builder().amount(bd("1")).timestampMillis(0).sourceApp("fixture").build(), "type required explicitly");
        rejects(() -> AutoRecordBill.builder().amount(bd("1")).type(0).sourceApp("fixture").build(), "timestamp required explicitly");
        rejects(() -> base().amount(bd("0")).build(), "positive amount");
        rejects(() -> base().amount(bd("1.001")).build(), "fraction precision");
        rejects(() -> base().amount(bd("10000000000")).build(), "amount bound");
        rejects(() -> base().fee(bd("-1")).build(), "negative fee");
        rejects(() -> base().fee(bd("2")).build(), "fee exceeds amount");
        rejects(() -> base().type(20).build(), "unsupported bridge bill type");
        rejects(() -> base().timestampMillis(-1).build(), "timestamp bound");
        rejects(() -> base().sourceApp(" ").build(), "source required");
        rejects(() -> new AutoRecordNode("", "", " ", null, 0, 0, null), "node content required");
        rejects(() -> new AutoRecordNode("", "", "text", null, 65, 0, null), "node depth bound");
        for (String malformed : new String[]{"NaN", "Infinity", "1tail", "1,23", "1e2", " 1"}) {
            Map<String, Object> extras = validExtras();
            extras.put("amount", malformed);
            rejects(() -> AutoRecordProtocol.decode(AutoRecordProtocol.ACTION_RECORD, extras), "strict decimal");
        }
        Map<String, Object> missing = validExtras();
        missing.remove("timestampMillis");
        rejects(() -> AutoRecordProtocol.decode(AutoRecordProtocol.ACTION_RECORD, missing), "no current-time fallback");
        Map<String, Object> wrongType = validExtras();
        wrongType.put("timestampMillis", Integer.valueOf(1));
        rejects(() -> AutoRecordProtocol.decode(AutoRecordProtocol.ACTION_RECORD, wrongType), "exact primitive types");
        Map<String, Object> future = validExtras();
        future.put("version", Integer.valueOf(2));
        rejects(() -> AutoRecordProtocol.decode(AutoRecordProtocol.ACTION_RECORD, future), "unknown protocol version");
        Map<String, Object> partial = validExtras();
        partial.put("nodeTexts", new String[]{"x"});
        rejects(() -> AutoRecordProtocol.decode(AutoRecordProtocol.ACTION_RECORD, partial), "partial node arrays");
        rejects(() -> AutoRecordProtocol.decode("com.mutangtech.qianji.auto.GET_BILL_INFO", validExtras()), "legacy protocol rejected");
        Map<String, Object> secret = validExtras();
        secret.put("amount", "private-fixture-value");
        try {
            AutoRecordProtocol.decode(AutoRecordProtocol.ACTION_RECORD, secret);
            throw new AssertionError("malformed input accepted");
        } catch (IllegalArgumentException failure) {
            check(!failure.getMessage().contains("private-fixture-value"), "error does not echo input");
        }
    }

    private static void detailParserCases() {
        AutoRecordParseResult expense = detail("订单号：ORDER-20261129", "-￥12.34", "商品：合成商品",
                "商户名称", "测试商店", "支付方式：银行卡", "支付时间：2026-11-29 14:20:30");
        check(expense.isSuccess(), "order detail parses");
        AutoRecordBill bill = expense.getBill();
        decimal("12.34", bill.getAmount(), "signed detail magnitude");
        check(bill.getType() == AutoRecordBill.TYPE_EXPENSE, "negative detail expense");
        check(bill.getTimestampMillis() == 1000L, "display date never replaces explicit timestamp");
        check("ORDER-20261129".equals(expense.getOrderId()), "explicit order extracted");
        check(bill.getDescription().contains("合成商品") && bill.getDescription().contains("ORDER-20261129"),
                "product and order retained in description");
        check("测试商店".equals(bill.getMerchantName()) && "银行卡".equals(bill.getOutAsset()),
                "merchant and payment hints extracted");
        check("2026-11-29 14:20:30".equals(bill.getTimeText()), "time text retained");
        check(!expense.toString().contains("ORDER-20261129") && !bill.toString().contains("12.34"),
                "detail diagnostics omit financial text");
        check(detail("交易成功", "2024年2月29日 01:02", "+1.00").isSuccess(),
                "successful status and valid leap date establish evidence");
        AutoRecordParseResult orderStatus = detail("订单状态：交易成功", "-￥12.34",
                "支付时间：2026-11-29 12:30:00");
        check(orderStatus.isSuccess() && orderStatus.getOrderId() == null
                && orderStatus.getBill().getDescription() == null,
                "order status is not mistaken for an order ID");
        check("2026-11-29 12:30:00".equals(orderStatus.getBill().getTimeText()),
                "order status detail retains payment time");
        check(detail("订单号", "9", "￥+1.00").getBill().getType() == AutoRecordBill.TYPE_INCOME,
                "one-digit labeled order and inner positive sign accepted");
        AutoRecordParseResult receipt = detail("Order ID: EN-99", "Status: Income received",
                "amount: 9.10 CNY", "Merchant: Test shop", "Payment method: Balance");
        check(receipt.isSuccess() && receipt.getBill().getType() == AutoRecordBill.TYPE_INCOME,
                "unsigned clear receipt parses");
        check("Balance".equals(receipt.getBill().getInAsset()), "income uses incoming asset hint");
        check(detail("订单号：N-1", "-1.00", "\n\t").isSuccess(), "blank lines ignored");
        check(detail("订单号：N-1\n-1.00\r\n商品：合成商品").isSuccess(), "embedded line breaks split");
        expectDetailCode(AutoRecordParseResult.Code.INSUFFICIENT_EVIDENCE, "-1.00", "支付成功");
        expectDetailCode(AutoRecordParseResult.Code.INSUFFICIENT_EVIDENCE, "-1.00", "2026-11-29 10:00");
        expectDetailCode(AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED, "订单号：N-1", "支付成功", "￥1.00");
        expectDetailCode(AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED, "订单号：N-1", "收款成功", "-1.00");
        expectDetailCode(AutoRecordParseResult.Code.SUSPECTED_LIST, "交易列表", "订单号：N-1", "-1.00");
        expectDetailCode(AutoRecordParseResult.Code.SUSPECTED_LIST, "订单号：N-1", "订单号：N-1", "-1.00");
        expectDetailCode(AutoRecordParseResult.Code.SUSPECTED_LIST, "订单号：N-1", "-1.00",
                "时间：2026-11-29 10:00", "时间：2026-11-28 10:00");
        expectDetailCode(AutoRecordParseResult.Code.AMBIGUOUS_AMOUNT, "订单号：N-1", "-1.00", "-1.00");
        expectDetailCode(AutoRecordParseResult.Code.INVALID_ORDER_ID, "订单号：only-letters", "-1.00");
        expectDetailCode(AutoRecordParseResult.Code.INVALID_ORDER_ID, "订单号：", "商品：合成商品", "-1.00");
        expectDetailCode(AutoRecordParseResult.Code.AMOUNT_NOT_FOUND, "订单号：N-1", "商品：合成商品");
        expectDetailCode(AutoRecordParseResult.Code.INVALID_DETAILS, "订单号：N-1", "-1.00",
                "时间：2025-02-29 00:00");
        expectDetailCode(AutoRecordParseResult.Code.INVALID_DETAILS, "订单号：N-1", "-1.00",
                "时间：2026-11-29 24:00");
        expectDetailCode(AutoRecordParseResult.Code.INVALID_DETAILS, "订单号：N-1", "-1.00",
                "商户：甲", "商户：乙");
        for (String amount : new String[]{"-1", "-1.0", "-1.001", "-01.00", "-0.00", "-1e2",
                "-1,000.00", "--1.00", "-+1.00", "-10000000000.00", "-1.00tail"}) {
            expectDetailCode(AutoRecordParseResult.Code.INVALID_AMOUNT, "订单号：N-1", amount);
        }
        for (String status : new String[]{"支付失败", "已取消", "待付款", "未收款成功", "Pending", "not paid"}) {
            expectDetailCode(AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION, "订单号：N-1", "-1.00", status);
        }
        for (String unsupported : new String[]{"USD", "JPY", "美元", "€", "退款成功", "转账成功", "币种：XYZ"}) {
            expectDetailCode(AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION, "订单号：N-1", "-1.00", unsupported);
        }
        check(detail("订单号：N-1", "-9999999999.99", "币种：人民币").isSuccess(), "maximum CNY amount accepted");
    }

    private static void detailParserBoundaries() {
        check(AutoRecordParser.parseLines("fixture", null, 0).getCode() == AutoRecordParseResult.Code.EMPTY_TEXT,
                "null detail lines return empty text");
        check(detail(" \n\t").getCode() == AutoRecordParseResult.Code.EMPTY_TEXT, "only blank fragments rejected");
        expectDetailCode(AutoRecordParseResult.Code.INVALID_TEXT, "订单号：N-1", null);
        expectDetailCode(AutoRecordParseResult.Code.INVALID_TEXT, "订单号：N-1", "-1.00" + (char) 1);
        expectDetailCode(AutoRecordParseResult.Code.INVALID_TEXT, repeat('x', 4097));
        expectDetailCode(AutoRecordParseResult.Code.INVALID_ORDER_ID, "订单号：" + repeat('1', 129), "-1.00");
        check(detail("订单号：" + repeat('1', 128), "-1.00").isSuccess(), "order length boundary accepted");
        check(AutoRecordParser.parseLines("", Arrays.asList("订单号：N-1", "-1.00"), 0).getCode()
                == AutoRecordParseResult.Code.INVALID_SOURCE, "detail source validated");
        check(AutoRecordParser.parseLines("fixture", Arrays.asList("订单号：N-1", "-1.00"), -1).getCode()
                == AutoRecordParseResult.Code.INVALID_TIMESTAMP, "detail timestamp validated");
        check(AutoRecordParser.parseLines("fixture", Arrays.asList("订单号：N-1", "-1.00"), 0)
                .getBill().getTimestampMillis() == 0, "explicit epoch zero remains valid");
        List<String> many = new ArrayList<>(Collections.nCopies(256, "ignored"));
        many.set(0, "订单号：N-1");
        many.set(1, "-1.00");
        check(AutoRecordParser.parseLines("fixture", many, 0).isSuccess(), "256 lines accepted");
        many.add("ignored");
        check(AutoRecordParser.parseLines("fixture", many, 0).getCode() == AutoRecordParseResult.Code.INVALID_TEXT,
                "257 lines rejected");
        StringBuilder fragmented = new StringBuilder("订单号：N-1\n-1.00");
        for (int i = 0; i < 511; i++) { fragmented.append("\nx"); }
        expectDetailCode(AutoRecordParseResult.Code.INVALID_TEXT, fragmented.toString());
        List<String> totalLimit = new ArrayList<>();
        totalLimit.add("订单号：N-1");
        totalLimit.add("-1.00");
        int used = "fixture".length() + totalLimit.get(0).length() + totalLimit.get(1).length();
        while (used < 32768) {
            int count = Math.min(4096, 32768 - used);
            totalLimit.add(repeat('x', count));
            used += count;
        }
        check(AutoRecordParser.parseLines("fixture", totalLimit, 0).isSuccess(), "combined input limit accepted");
        totalLimit.add("x");
        check(AutoRecordParser.parseLines("fixture", totalLimit, 0).getCode() == AutoRecordParseResult.Code.INVALID_TEXT,
                "combined input overflow rejected");
        expectDetailCode(AutoRecordParseResult.Code.INVALID_DETAILS, "订单号：N-1", "-1.00", "商户：" + repeat('x', 513));
        expectDetailCode(AutoRecordParseResult.Code.INVALID_DETAILS, "订单号：N-1", "-1.00", "支付方式：" + repeat('x', 257));
    }

    private static void enrichmentCases() {
        List<AutoRecordNode> nodes = Arrays.asList(
                new AutoRecordNode("TextView", "id", "订单号：N-1", "订单号：N-1", 1, 9, "fixture"),
                new AutoRecordNode("TextView", "merchant", null, "商户：节点商户", 1, 10, "fixture"),
                new AutoRecordNode("TextView", "description", "商品：节点商品", null, 2, 13, "fixture"),
                new AutoRecordNode("TextView", "method", "支付方式：节点账户", null, 2, 17, "fixture"),
                new AutoRecordNode("TextView", "time", "时间：2026-11-29 10:00", null, 2, 19, "fixture"));
        AutoRecordBill original = base().merchantName("宿主商户").timeText("宿主时间")
                .from("宿主来源").outAssetMatcher("宿主规则").fee(bd("0.20")).nodes(nodes).build();
        AutoRecordParseResult enriched = AutoRecordParser.enrich(original);
        check(enriched.isSuccess(), "enrich does not require a node amount");
        AutoRecordBill bill = enriched.getBill();
        check("N-1".equals(enriched.getOrderId()) && bill.getDescription().contains("节点商品"), "enrich extracts node details");
        check("宿主商户".equals(bill.getMerchantName()) && "宿主时间".equals(bill.getTimeText()), "nonblank host hints preserved");
        check("节点账户".equals(bill.getOutAsset()) && "宿主规则".equals(bill.getOutAssetMatcher()), "empty asset filled and matcher preserved");
        check("宿主来源".equals(bill.getFrom()) && bill.getTimestampMillis() == original.getTimestampMillis()
                && bill.getType() == original.getType(), "authoritative host fields preserved");
        decimal("0.20", bill.getFee(), "enrich fee preserved");
        check(bill.getNodes().equals(nodes) && bill.getNodes().get(0).getIndex() == 9, "node snapshots preserve indices");
        check(AutoRecordParser.enrich(base().description("宿主说明").outAsset("宿主账户").nodes(nodes).build())
                .getBill().getDescription().equals("宿主说明"), "nonblank host description preserved");
        List<AutoRecordNode> withAmount = new ArrayList<>(nodes);
        withAmount.add(new AutoRecordNode("", "", "-1.00", null, 0, 20, null));
        AutoRecordParseResult parsed = AutoRecordParser.parseNodes("fixture", withAmount, 0);
        check(parsed.isSuccess() && parsed.getBill().getNodes().equals(withAmount), "node detail parser shares extraction");
        check("节点商户".equals(parsed.getBill().getMerchantName()), "content description used");
        withAmount.set(withAmount.size() - 1, new AutoRecordNode("", "", "-2.00", null, 0, 20, null));
        check(AutoRecordParser.enrich(base().nodes(withAmount).build()).getCode() == AutoRecordParseResult.Code.INVALID_DETAILS,
                "enrich rejects conflicting node amount");
        check(AutoRecordParser.enrich(null).getCode() == AutoRecordParseResult.Code.INVALID_BILL, "null enrichment candidate rejected");
        check(AutoRecordParser.enrich(base().build()).getCode() == AutoRecordParseResult.Code.EMPTY_TEXT, "empty enrichment has explicit failure");
        check(AutoRecordParser.parseNodes("fixture", null, 0).getCode() == AutoRecordParseResult.Code.INVALID_NODES,
                "null node list rejected");
        check(AutoRecordParser.parseNodes("fixture", Arrays.asList((AutoRecordNode) null), 0).getCode()
                == AutoRecordParseResult.Code.INVALID_NODES, "null node element rejected");
        List<AutoRecordNode> tooMany = Collections.nCopies(257, nodes.get(0));
        check(AutoRecordParser.parseNodes("fixture", tooMany, 0).getCode() == AutoRecordParseResult.Code.INVALID_NODES,
                "node count bound enforced");
        List<AutoRecordNode> tooLong = Collections.nCopies(9,
                new AutoRecordNode("", "", repeat('x', 4096), null, 0, 0, null));
        check(AutoRecordParser.parseNodes("fixture", tooLong, 0).getCode() == AutoRecordParseResult.Code.INVALID_NODES,
                "node metadata combined bound enforced");
    }

    private static void deduplicatorCases() {
        long[] clock = {100L};
        AutoRecordDeduplicator cache = new AutoRecordDeduplicator(2, 10, () -> clock[0]);
        AutoRecordParseResult first = detail("订单号：N-1", "-1.00");
        AutoRecordParseResult changed = detail("订单号：N-1", "-2.00");
        check(!cache.isDuplicateAndRemember(first), "first order observation accepted");
        check(cache.isDuplicateAndRemember(changed), "explicit order takes priority over changed bill fields");
        clock[0] = 109;
        check(cache.isDuplicateAndRemember(first), "order retained before TTL boundary");
        clock[0] = 110;
        check(!cache.isDuplicateAndRemember(first), "TTL boundary expires without sliding on hit");
        check(cache.size() == 1, "live cache size");
        clock[0] = 105;
        check(cache.isDuplicateAndRemember(first), "clock rollback clamped");
        cache.clear();
        check(cache.size() == 0 && !cache.isDuplicateAndRemember(first), "clear forgets observations");
        check(!cache.isDuplicateAndRemember(detail("订单号：N-2", "-1.00")), "second order accepted");
        check(cache.isDuplicateAndRemember(first), "oldest hit does not alter FIFO");
        check(!cache.isDuplicateAndRemember(detail("订单号：N-3", "-1.00")) && cache.size() == 2, "bounded capacity evicts earliest observation");
        check(!cache.isDuplicateAndRemember(first), "evicted unexpired candidate can recur");
        cache.clear();
        check(!cache.isDuplicateAndRemember(base().build(), "N-1"), "bill API accepts explicit ID");
        check(!cache.isDuplicateAndRemember(base().sourceApp("other").build(), "N-1"), "same order isolated by source");
        cache.clear();
        AutoRecordBill plain = base().description("a|b").build();
        check(!cache.isDuplicateAndRemember(plain, null), "fallback fingerprint first observation");
        check(cache.isDuplicateAndRemember(base().amount(bd("1.0")).description("a|b")
                .outAssetMatcher("ignored").addNode(new AutoRecordNode("", "", "node", null, 0, 0, null)).build(), null),
                "fallback stable across money scale and node/matcher noise");
        check(!cache.isDuplicateAndRemember(base().description("a").from("b").build(), null), "length-delimited fields avoid separator collisions");
        check(!cache.isDuplicateAndRemember(base().description("a|b").timestampMillis(1001).build(), null), "fallback exact timestamp matters");
        rejects(() -> cache.isDuplicateAndRemember((AutoRecordParseResult) null), "null result rejected");
        rejects(() -> cache.isDuplicateAndRemember(detail("-1.00")), "failed parse result rejected");
        rejects(() -> cache.isDuplicateAndRemember(null, "N-1"), "null bill rejected");
        try {
            cache.isDuplicateAndRemember(base().build(), "private-invalid-order");
            throw new AssertionError("invalid order accepted");
        } catch (IllegalArgumentException expected) {
            check(!expected.getMessage().contains("private-invalid-order"), "dedupe validation redacts values");
        }
        rejects(() -> new AutoRecordDeduplicator(0, 1), "zero capacity rejected");
        rejects(() -> new AutoRecordDeduplicator(10001, 1), "capacity upper bound rejected");
        rejects(() -> new AutoRecordDeduplicator(1, 0), "zero retention rejected");
        rejects(() -> new AutoRecordDeduplicator(1, 86400001L), "retention upper bound rejected");
        check(new AutoRecordDeduplicator(10000, 86400000L).size() == 0, "maximum cache limits accepted");
        clock[0] = 200;
        check(cache.size() == 0, "size expires stale observations");
        concurrentDeduplicator();
    }

    private static void concurrentDeduplicator() {
        AutoRecordDeduplicator cache = new AutoRecordDeduplicator(8, 1000, () -> 100L);
        AutoRecordParseResult observation = detail("订单号：N-1", "-1.00");
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        try {
            for (int i = 0; i < 8; i++) {
                results.add(executor.submit(() -> {
                    if (!start.await(2, TimeUnit.SECONDS)) { throw new AssertionError("dedupe start timed out"); }
                    return cache.isDuplicateAndRemember(observation);
                }));
            }
            start.countDown();
            int firstCount = 0;
            for (Future<Boolean> result : results) {
                if (!result.get(3, TimeUnit.SECONDS)) { firstCount++; }
            }
            check(firstCount == 1 && cache.size() == 1, "concurrent observation check/remember is atomic");
        } catch (Exception failure) {
            throw new AssertionError("concurrent dedupe", failure);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private static AutoRecordParseResult detail(String... lines) {
        return AutoRecordParser.parseLines("fixture", Arrays.asList(lines), 1000L);
    }

    private static void expectDetailCode(AutoRecordParseResult.Code expected, String... lines) {
        AutoRecordParseResult result = detail(lines);
        check(!result.isSuccess() && result.getCode() == expected,
                "detail code expected " + expected + " but got " + result.getCode());
        check(result.getBill() == null && result.getOrderId() == null, "failed result carries no candidate data");
    }

    private static String repeat(char character, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, character);
        return new String(chars);
    }

    private static AutoRecordBill.Builder base() {
        return AutoRecordBill.builder().amount(bd("1")).type(0).timestampMillis(1000).sourceApp("fixture");
    }

    private static Map<String, Object> validExtras() {
        return new HashMap<>(AutoRecordProtocol.encode(base().build()));
    }

    private static BigDecimal bd(String value) { return new BigDecimal(value); }
    private static long epoch(String iso) { return Instant.parse(iso).getEpochSecond(); }
    private static void decimal(String expected, BigDecimal actual, String label) {
        check(bd(expected).compareTo(actual) == 0, label);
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
