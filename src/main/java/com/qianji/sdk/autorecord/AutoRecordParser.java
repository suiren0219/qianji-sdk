package com.qianji.sdk.autorecord;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure, conservative parser for caller-supplied CNY payment messages. */
public final class AutoRecordParser {
    private static final Pattern AMOUNT = Pattern.compile(
            "(?i)(?:[¥￥]\\s*|(?:金额|\\bamount\\b)\\s*[:：]?\\s*[¥￥]?\\s*)([+-]?[0-9][0-9.,eE+-]*)");
    private static final Pattern DECIMAL = Pattern.compile("(?:0|[1-9][0-9]{0,9})(?:\\.[0-9]{1,2})?");
    private static final Pattern EXPENSE = Pattern.compile(
            "支付成功|付款成功|支出成功|(?i:\\b(?:paid|payment successful|purchase successful)\\b)");
    private static final Pattern INCOME = Pattern.compile(
            "收款成功|收款到账|收入到账|(?i:\\b(?:received|income received)\\b)");
    private static final Pattern INCOMPLETE = Pattern.compile(
            "失败|取消|关闭|待支付|未支付|未付款|未收款|未收入|未支出|未到账|未成功|不成功|处理中|支付中|等待|(?i:\\b(?:failed|failure|cancelled|canceled|pending|unpaid|not|unsuccessful)\\b)");

    private static final Pattern DETAIL_FIELD = Pattern.compile(
            "^(订单号|订单编号|交易单号|商户单号|商品说明|商品名称|商品信息|商品|交易说明|说明|备注|商户名称|商户|商家|收款方|付款方|支付时间|付款时间|收款时间|交易时间|创建时间|时间|支付方式|付款方式|收款方式|交易状态|订单状态|状态|(?i:order id|order no\\.?|transaction id|product|description|merchant|payee|payment time|transaction time|time|payment method|status))(?:\\s*[:：]\\s*|\\s+|$)(.*)$");
    private static final Pattern DETAIL_AMOUNT = Pattern.compile(
            "(?i)^(?:(?:实付金额|支付金额|付款金额|收款金额|交易金额|金额|amount)\\s*[:：]?\\s*)?(?:([+-])\\s*)?(?:[¥￥]\\s*|(?:CNY|RMB)\\s+)?([+-]?[0-9][0-9.,eE+-]*)(?:\\s*(?:元|CNY|RMB))?$");
    private static final Pattern DATE_TIME = Pattern.compile(
            "(?<![0-9])([0-9]{4})[-/年]([0-9]{1,2})[-/月]([0-9]{1,2})日?[ T]+([0-9]{1,2}):([0-9]{2})(?::([0-9]{2}))?(?![0-9:.])");
    private static final Pattern DETAIL_INCOME = Pattern.compile(
            "收款成功|收款到账|收入到账|收款金额|收入金额|已收款|款项到账|(?i:\\b(?:received|income received|receipt successful)\\b)");
    private static final Pattern DETAIL_UNSUPPORTED = Pattern.compile(
            "退款|转账|还款|报销|[$€£₩₹₽₺฿]|美元|美金|欧元|日元|日圆|英镑|港币|港元|澳元|加元|新币|新元|韩元|台币|泰铢|(?i:\\b(?:refund|transfer|repayment|reimburse\\w*|usd|eur|jpy|gbp|hkd|aud|cad|sgd|krw|twd|thb|chf|inr|rub|btc|eth)\\b)");
    private static final Pattern LIST_PAGE = Pattern.compile(
            "账单列表|交易列表|交易记录|收支明细|全部订单|订单列表|(?i:\\b(?:transaction history|transaction list|all orders|order list)\\b)");
    private static final Pattern ORDER_ID = Pattern.compile("[A-Za-z0-9._:-]{1,128}");

    private AutoRecordParser() {}

    /**
     * Parses one CNY message, limited to explicit successful expense/income labels.
     * Exactly one currency-prefixed or amount-labeled decimal is required. Bare
     * numbers, order IDs and dates are never treated as amounts. Refunds, transfers,
     * repayments, reimbursement and other explicit currencies require a host parser.
     * The event timestamp is supplied by the host and never replaced with now.
     * No input is retained, logged, persisted, or transmitted.
     */
    public static AutoRecordParseResult parse(String sourceApp, String text, long timestampMillis) {
        try {
            AutoRecordChecks.text("sourceApp", sourceApp, 128, true);
        } catch (IllegalArgumentException invalid) {
            return failure(AutoRecordParseResult.Code.INVALID_SOURCE);
        }
        if (text == null || text.trim().isEmpty()) {
            return failure(AutoRecordParseResult.Code.EMPTY_TEXT);
        }
        try {
            AutoRecordChecks.text("text", text, 4096, true);
        } catch (IllegalArgumentException invalid) {
            return failure(AutoRecordParseResult.Code.INVALID_TEXT);
        }
        try {
            AutoRecordChecks.timestamp(timestampMillis);
        } catch (IllegalArgumentException invalid) {
            return failure(AutoRecordParseResult.Code.INVALID_TIMESTAMP);
        }
        String normalized = text.toLowerCase(Locale.ROOT);
        if (INCOMPLETE.matcher(normalized).find()) {
            return failure(AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION);
        }
        if (Pattern.compile("退款|转账|还款|报销|[$€£]|(?i:\\b(?:refund|transfer|repayment|reimburse\\w*|usd|eur|jpy|gbp)\\b)")
                .matcher(normalized).find()) {
            return failure(AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION);
        }
        boolean income = INCOME.matcher(normalized).find();
        boolean expense = EXPENSE.matcher(normalized).find();
        if (income == expense) {
            return failure(AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED);
        }
        Matcher matcher = AMOUNT.matcher(text);
        if (!matcher.find()) {
            return failure(AutoRecordParseResult.Code.AMOUNT_NOT_FOUND);
        }
        String token = matcher.group(1);
        int end = matcher.end();
        if (matcher.find()) {
            return failure(AutoRecordParseResult.Code.AMBIGUOUS_AMOUNT);
        }
        if (!DECIMAL.matcher(token).matches() || !hasAmountBoundary(text, end)) {
            return failure(AutoRecordParseResult.Code.INVALID_AMOUNT);
        }
        try {
            return AutoRecordParseResult.success(AutoRecordBill.builder()
                    .amount(new BigDecimal(token))
                    .type(income ? AutoRecordBill.TYPE_INCOME : AutoRecordBill.TYPE_EXPENSE)
                    .timestampMillis(timestampMillis).sourceApp(sourceApp).build());
        } catch (IllegalArgumentException invalid) {
            return failure(AutoRecordParseResult.Code.INVALID_AMOUNT);
        }
    }

    /**
     * Parses detail lines using an explicit order ID, or a successful status and a
     * complete valid local date/time, as evidence. Amounts require exactly two
     * fractional digits. A negative sign means expense, a positive sign means
     * income; an unsigned amount needs clear receipt semantics. CNY/RMB/yuan are
     * supported. Multiple orders, amounts or conflicting details are rejected.
     * At most 256 input lines, 4096 UTF-16 units per line and 32768 combined units
     * (including source) are accepted. Embedded line breaks are split, with at most
     * 512 nonblank fragments. The host timestamp remains authoritative.
     */
    public static AutoRecordParseResult parseLines(String sourceApp, List<String> lines,
            long timestampMillis) {
        AutoRecordParseResult invalid = validateContext(sourceApp, timestampMillis);
        if (invalid != null) { return invalid; }
        Details details = readLines(sourceApp, lines);
        return detailResult(sourceApp, timestampMillis, details, null);
    }

    /**
     * Parses up to 256 caller-owned node snapshots, preserving their order/indices.
     * Text and a distinct content description are both inspected. All node metadata
     * participates in the 32768-unit input limit; no Android API is accessed.
     */
    public static AutoRecordParseResult parseNodes(String sourceApp, List<AutoRecordNode> nodes,
            long timestampMillis) {
        AutoRecordParseResult invalid = validateContext(sourceApp, timestampMillis);
        if (invalid != null) { return invalid; }
        Details details = readNodes(sourceApp, nodes);
        return detailResult(sourceApp, timestampMillis, details, null);
    }

    /**
     * Enriches a validated candidate from its nodes after the same detail-evidence
     * gates. Only blank description, merchant, time text and the asset matching its
     * direction are filled. Amount, type, timestamp, fee, source, matchers and nodes
     * are preserved. Node amounts are not required, but conflicting values fail.
     */
    public static AutoRecordParseResult enrich(AutoRecordBill bill) {
        if (bill == null) { return failure(AutoRecordParseResult.Code.INVALID_BILL); }
        Details details = readNodes(bill.getSourceApp(), bill.getNodes());
        return detailResult(bill.getSourceApp(), bill.getTimestampMillis(), details, bill);
    }

    private static AutoRecordParseResult validateContext(String source, long timestamp) {
        try {
            AutoRecordChecks.text("sourceApp", source, 128, true);
        } catch (IllegalArgumentException invalid) {
            return failure(AutoRecordParseResult.Code.INVALID_SOURCE);
        }
        try {
            AutoRecordChecks.timestamp(timestamp);
        } catch (IllegalArgumentException invalid) {
            return failure(AutoRecordParseResult.Code.INVALID_TIMESTAMP);
        }
        return null;
    }

    private static Details readLines(String source, List<String> input) {
        Details details = new Details();
        if (input == null || input.isEmpty()) {
            details.code = AutoRecordParseResult.Code.EMPTY_TEXT;
            return details;
        }
        if (input.size() > AutoRecordChecks.MAX_NODES) {
            details.code = AutoRecordParseResult.Code.INVALID_TEXT;
            return details;
        }
        List<String> fragments = new ArrayList<>();
        try {
            int total = source.length();
            for (String line : input) {
                if (line == null) { throw AutoRecordChecks.invalid("lines", "null element"); }
                AutoRecordChecks.text("lines", line, 4096, false);
                total = AutoRecordChecks.addText(total, line);
                addFragments(fragments, line);
            }
        } catch (IllegalArgumentException invalid) {
            details.code = AutoRecordParseResult.Code.INVALID_TEXT;
            return details;
        }
        return extract(fragments, details);
    }

    private static Details readNodes(String source, List<AutoRecordNode> input) {
        Details details = new Details();
        if (input == null || input.size() > AutoRecordChecks.MAX_NODES) {
            details.code = AutoRecordParseResult.Code.INVALID_NODES;
            return details;
        }
        List<String> fragments = new ArrayList<>();
        try {
            int total = source.length();
            for (AutoRecordNode node : input) {
                if (node == null) { throw AutoRecordChecks.invalid("nodes", "null element"); }
                total = node.addTextLength(total);
                addFragments(fragments, node.getText());
                if (node.getContentDescription() != null
                        && !node.getContentDescription().equals(node.getText())) {
                    addFragments(fragments, node.getContentDescription());
                }
                details.nodes.add(node);
            }
        } catch (IllegalArgumentException invalid) {
            details.code = AutoRecordParseResult.Code.INVALID_NODES;
            return details;
        }
        return extract(fragments, details);
    }

    private static void addFragments(List<String> fragments, String text) {
        if (text == null) { return; }
        for (String line : text.split("\\r\\n|\\r|\\n", -1)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) { continue; }
            if (fragments.size() >= 512) {
                throw AutoRecordChecks.invalid("lines", "too many fragments");
            }
            fragments.add(trimmed);
        }
    }

    private static Details extract(List<String> lines, Details details) {
        if (lines.isEmpty()) {
            details.code = AutoRecordParseResult.Code.EMPTY_TEXT;
            return details;
        }
        for (String line : lines) {
            if (INCOMPLETE.matcher(line).find()
                    || line.matches(".*(?:未完成|待付款|待收款|付款中|收款中|已退).*")) {
                details.code = AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION;
                return details;
            }
            if (DETAIL_UNSUPPORTED.matcher(line).find()) {
                details.code = AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION;
                return details;
            }
            if (LIST_PAGE.matcher(line).find()) {
                details.code = AutoRecordParseResult.Code.SUSPECTED_LIST;
                return details;
            }
            if (EXPENSE.matcher(line).find() || INCOME.matcher(line).find()
                    || line.matches(".*(?:交易成功|交易完成|已支付|已付款|已收款).*")) {
                details.success = true;
            }
            if (DETAIL_INCOME.matcher(line).find()) { details.income = true; }
        }
        int amountCount = 0;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            Matcher field = DETAIL_FIELD.matcher(line);
            if (field.matches()) {
                String label = field.group(1).toLowerCase(Locale.ROOT);
                String value = field.group(2).trim();
                if (value.isEmpty() && i + 1 < lines.size()
                        && !DETAIL_FIELD.matcher(lines.get(i + 1)).matches()) {
                    value = lines.get(++i);
                }
                if (isOrderLabel(label)) {
                    if (details.orderId != null) {
                        details.code = AutoRecordParseResult.Code.SUSPECTED_LIST;
                    } else if (!validOrderId(value)) {
                        details.code = AutoRecordParseResult.Code.INVALID_ORDER_ID;
                    } else { details.orderId = value; }
                } else if (isTimeLabel(label)) {
                    setTime(details, value);
                } else if (isMerchantLabel(label)) {
                    if (value.length() > 512 || value.isEmpty()
                            || (details.merchant != null && !details.merchant.equals(value))) {
                        details.code = AutoRecordParseResult.Code.INVALID_DETAILS;
                    } else { details.merchant = value; }
                } else if (isPaymentLabel(label)) {
                    if (value.length() > 256 || value.isEmpty()
                            || (details.payment != null && !details.payment.equals(value))) {
                        details.code = AutoRecordParseResult.Code.INVALID_DETAILS;
                    } else { details.payment = value; }
                } else if (!isStatusLabel(label)) {
                    if (value.isEmpty()) { details.code = AutoRecordParseResult.Code.INVALID_DETAILS; }
                    else {
                        details.description = details.description == null ? value
                                : details.description + "\n" + value;
                    }
                }
                if (details.code != null) { return details; }
                continue;
            }
            if (line.matches("(?i)^(?:币种|货币|currency)\\s*[:：]?\\s*.*$")) {
                String currency = line.replaceFirst("(?i)^(?:币种|货币|currency)\\s*[:：]?\\s*", "");
                if (!currency.matches("(?i)CNY|RMB|人民币|元")) {
                    details.code = AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION;
                    return details;
                }
                continue;
            }
            if (DATE_TIME.matcher(line).matches()) {
                setTime(details, line);
                if (details.code != null) { return details; }
                continue;
            }
            if (line.matches("(?i)(?:实付金额|支付金额|付款金额|收款金额|交易金额|金额|amount)[:：]?")) {
                if (i + 1 == lines.size()) {
                    details.code = AutoRecordParseResult.Code.INVALID_AMOUNT;
                    return details;
                }
                line = lines.get(++i);
            }
            Matcher amount = DETAIL_AMOUNT.matcher(line);
            if (amount.matches()) {
                if (++amountCount > 1) {
                    details.code = AutoRecordParseResult.Code.AMBIGUOUS_AMOUNT;
                    return details;
                }
                String sign = amount.group(1);
                String token = amount.group(2);
                if (token.startsWith("+") || token.startsWith("-")) {
                    if (sign != null) {
                        details.code = AutoRecordParseResult.Code.INVALID_AMOUNT;
                        return details;
                    }
                    sign = token.substring(0, 1);
                    token = token.substring(1);
                }
                if (!token.matches("(?:0|[1-9][0-9]{0,9})\\.[0-9]{2}")) {
                    details.code = AutoRecordParseResult.Code.INVALID_AMOUNT;
                    return details;
                }
                try {
                    details.amount = AutoRecordChecks.money("amount", new BigDecimal(token), true);
                    details.type = "-".equals(sign) ? AutoRecordBill.TYPE_EXPENSE
                            : "+".equals(sign) ? AutoRecordBill.TYPE_INCOME : -1;
                } catch (IllegalArgumentException invalid) {
                    details.code = AutoRecordParseResult.Code.INVALID_AMOUNT;
                    return details;
                }
            } else if (line.matches("(?i)^(?:[+\\-¥￥]|CNY\\b|RMB\\b|实付金额|支付金额|付款金额|收款金额|交易金额|金额|amount\\b).*$")) {
                details.code = AutoRecordParseResult.Code.INVALID_AMOUNT;
                return details;
            }
        }
        if (details.orderId == null && !(details.success && details.time != null)) {
            details.code = AutoRecordParseResult.Code.INSUFFICIENT_EVIDENCE;
        }
        return details;
    }

    private static void setTime(Details details, String value) {
        Matcher date = DATE_TIME.matcher(value);
        if (value.length() > 128 || !date.matches()) {
            details.code = AutoRecordParseResult.Code.INVALID_DETAILS;
            return;
        }
        try {
            int year = Integer.parseInt(date.group(1));
            if (year == 0) { throw new DateTimeException("invalid year"); }
            LocalDateTime.of(year, Integer.parseInt(date.group(2)), Integer.parseInt(date.group(3)),
                    Integer.parseInt(date.group(4)), Integer.parseInt(date.group(5)),
                    date.group(6) == null ? 0 : Integer.parseInt(date.group(6)));
            if (details.time != null && !details.time.equals(value)) {
                details.code = AutoRecordParseResult.Code.SUSPECTED_LIST;
            } else { details.time = value; }
        } catch (DateTimeException invalid) {
            details.code = AutoRecordParseResult.Code.INVALID_DETAILS;
        }
    }

    static boolean validOrderId(String value) {
        return value != null && ORDER_ID.matcher(value).matches() && value.matches(".*[0-9].*");
    }

    private static boolean isOrderLabel(String label) {
        return label.equals("订单号") || label.equals("订单编号") || label.equals("交易单号")
                || label.equals("商户单号") || label.equals("order id") || label.equals("order no")
                || label.equals("order no.") || label.equals("transaction id");
    }

    private static boolean isTimeLabel(String label) {
        return label.endsWith("时间") || label.equals("time") || label.endsWith(" time");
    }

    private static boolean isMerchantLabel(String label) {
        return label.startsWith("商户") || label.equals("商家") || label.equals("收款方")
                || label.equals("付款方") || label.equals("merchant") || label.equals("payee");
    }

    private static boolean isPaymentLabel(String label) {
        return label.endsWith("方式") || label.equals("payment method");
    }

    private static boolean isStatusLabel(String label) {
        return label.endsWith("状态") || label.equals("status");
    }

    private static AutoRecordParseResult detailResult(String source, long timestamp, Details details,
            AutoRecordBill original) {
        if (details.code != null) { return failure(details.code); }
        if (original == null && details.amount == null) {
            return failure(AutoRecordParseResult.Code.AMOUNT_NOT_FOUND);
        }
        if (details.income && details.type == AutoRecordBill.TYPE_EXPENSE) {
            return failure(AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED);
        }
        int type = details.type == -1 && details.income ? AutoRecordBill.TYPE_INCOME : details.type;
        if (original == null && type == -1) {
            return failure(AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED);
        }
        if (original != null && ((details.amount != null
                && details.amount.compareTo(original.getAmount()) != 0)
                || (type != -1 && type != original.getType()))) {
            return failure(AutoRecordParseResult.Code.INVALID_DETAILS);
        }
        String description = details.description;
        if (details.orderId != null) {
            description = (description == null ? "" : description + "\n") + "订单号：" + details.orderId;
        }
        try {
            AutoRecordBill.Builder builder = AutoRecordBill.builder().sourceApp(source)
                    .timestampMillis(timestamp).amount(original == null ? details.amount : original.getAmount())
                    .type(original == null ? type : original.getType()).nodes(details.nodes);
            if (original == null) {
                builder.description(description).merchantName(details.merchant).timeText(details.time);
                if (type == AutoRecordBill.TYPE_EXPENSE) { builder.outAsset(details.payment); }
                else { builder.inAsset(details.payment); }
            } else {
                builder.fee(original.getFee()).from(original.getFrom())
                        .description(fillBlank(original.getDescription(), description))
                        .merchantName(fillBlank(original.getMerchantName(), details.merchant))
                        .timeText(fillBlank(original.getTimeText(), details.time))
                        .outAsset(original.getType() == AutoRecordBill.TYPE_EXPENSE
                                ? fillBlank(original.getOutAsset(), details.payment) : original.getOutAsset())
                        .inAsset(original.getType() == AutoRecordBill.TYPE_INCOME
                                ? fillBlank(original.getInAsset(), details.payment) : original.getInAsset())
                        .outAssetMatcher(original.getOutAssetMatcher()).inAssetMatcher(original.getInAssetMatcher());
            }
            return AutoRecordParseResult.success(builder.build(), details.orderId);
        } catch (IllegalArgumentException invalid) {
            return failure(AutoRecordParseResult.Code.INVALID_DETAILS);
        }
    }

    private static String fillBlank(String original, String hint) {
        return original == null || original.trim().isEmpty() ? hint : original;
    }

    private static final class Details {
        private AutoRecordParseResult.Code code;
        private final List<AutoRecordNode> nodes = new ArrayList<>();
        private String orderId;
        private String description;
        private String merchant;
        private String payment;
        private String time;
        private BigDecimal amount;
        private int type = -1;
        private boolean success;
        private boolean income;
    }

    private static boolean hasAmountBoundary(String text, int end) {
        if (end < text.length() && text.charAt(end) == '元') { end++; }
        if (end == text.length()) { return true; }
        int next = text.codePointAt(end);
        if (Character.isWhitespace(next) || Character.isSpaceChar(next)) { return true; }
        if ("，。；：！？、;:!?)]}）】\"'”’".indexOf(next) < 0) { return false; }
        // A punctuation mark followed by a digit may continue a malformed decimal/group.
        int after = end + Character.charCount(next);
        return after == text.length() || !Character.isDigit(text.codePointAt(after));
    }

    private static AutoRecordParseResult failure(AutoRecordParseResult.Code code) {
        return AutoRecordParseResult.failure(code);
    }
}
