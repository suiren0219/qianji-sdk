package com.qianji.sdk.autorecord

import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDateTime
import java.util.ArrayList
import java.util.Locale
import java.util.regex.Pattern

/** Pure, conservative parser for caller-supplied CNY payment messages. */
class AutoRecordParser private constructor() {
    companion object {
        private val AMOUNT = Pattern.compile(
            "(?i)(?:[¥￥]\\s*|(?:金额|\\bamount\\b)\\s*[:：]?\\s*[¥￥]?\\s*)([+-]?[0-9][0-9.,eE+-]*)"
        )
        private val DECIMAL = Pattern.compile("(?:0|[1-9][0-9]{0,9})(?:\\.[0-9]{1,2})?")
        private val EXPENSE = Pattern.compile(
            "支付成功|付款成功|支出成功|(?i:\\b(?:paid|payment successful|purchase successful)\\b)"
        )
        private val INCOME = Pattern.compile(
            "收款成功|收款到账|收入到账|(?i:\\b(?:received|income received)\\b)"
        )
        private val INCOMPLETE = Pattern.compile(
            "失败|取消|关闭|待支付|未支付|未付款|未收款|未收入|未支出|未到账|未成功|不成功|处理中|支付中|等待|(?i:\\b(?:failed|failure|cancelled|canceled|pending|unpaid|not|unsuccessful)\\b)"
        )

        private val DETAIL_FIELD = Pattern.compile(
            "^(订单号|订单编号|交易单号|商户单号|商品说明|商品名称|商品信息|商品|交易说明|说明|备注|商户名称|商户|商家|收款方|付款方|支付时间|付款时间|收款时间|交易时间|创建时间|时间|支付方式|付款方式|收款方式|交易状态|订单状态|状态|(?i:order id|order no\\.?|transaction id|product|description|merchant|payee|payment time|transaction time|time|payment method|status))(?:\\s*[:：]\\s*|\\s+|$)(.*)$"
        )
        private val DETAIL_AMOUNT = Pattern.compile(
            "(?i)^(?:(?:实付金额|支付金额|付款金额|收款金额|交易金额|金额|amount)\\s*[:：]?\\s*)?(?:([+-])\\s*)?(?:[¥￥]\\s*|(?:CNY|RMB)\\s+)?([+-]?[0-9][0-9.,eE+-]*)(?:\\s*(?:元|CNY|RMB))?$"
        )
        private val DATE_TIME = Pattern.compile(
            "(?<![0-9])([0-9]{4})[-/年]([0-9]{1,2})[-/月]([0-9]{1,2})日?[ T]+([0-9]{1,2}):([0-9]{2})(?::([0-9]{2}))?(?![0-9:.])"
        )
        private val DETAIL_INCOME = Pattern.compile(
            "收款成功|收款到账|收入到账|收款金额|收入金额|已收款|款项到账|(?i:\\b(?:received|income received|receipt successful)\\b)"
        )
        private val DETAIL_UNSUPPORTED = Pattern.compile(
            "退款|转账|还款|报销|[\$€£₩₹₽₺฿]|美元|美金|欧元|日元|日圆|英镑|港币|港元|澳元|加元|新币|新元|韩元|台币|泰铢|(?i:\\b(?:refund|transfer|repayment|reimburse\\w*|usd|eur|jpy|gbp|hkd|aud|cad|sgd|krw|twd|thb|chf|inr|rub|btc|eth)\\b)"
        )
        private val LIST_PAGE = Pattern.compile(
            "账单列表|交易列表|交易记录|收支明细|全部订单|订单列表|(?i:\\b(?:transaction history|transaction list|all orders|order list)\\b)"
        )
        private val ORDER_ID = Pattern.compile("[A-Za-z0-9._:-]{1,128}")

        /**
         * Parses one CNY message, limited to explicit successful expense/income labels.
         * Exactly one currency-prefixed or amount-labeled decimal is required. Bare
         * numbers, order IDs and dates are never treated as amounts. Refunds, transfers,
         * repayments, reimbursement and other explicit currencies require a host parser.
         * The event timestamp is supplied by the host and never replaced with now.
         * No input is retained, logged, persisted, or transmitted.
         */
        @JvmStatic
        fun parse(sourceApp: String?, text: String?, timestampMillis: Long): AutoRecordParseResult {
            try {
                AutoRecordChecks.text("sourceApp", sourceApp, 128, true)
            } catch (invalid: IllegalArgumentException) {
                return failure(AutoRecordParseResult.Code.INVALID_SOURCE)
            }
            if (text == null || text.trim { it <= ' ' }.isEmpty()) {
                return failure(AutoRecordParseResult.Code.EMPTY_TEXT)
            }
            try {
                AutoRecordChecks.text("text", text, 4096, true)
            } catch (invalid: IllegalArgumentException) {
                return failure(AutoRecordParseResult.Code.INVALID_TEXT)
            }
            try {
                AutoRecordChecks.timestamp(timestampMillis)
            } catch (invalid: IllegalArgumentException) {
                return failure(AutoRecordParseResult.Code.INVALID_TIMESTAMP)
            }
            val normalized = text.lowercase(Locale.ROOT)
            if (INCOMPLETE.matcher(normalized).find()) {
                return failure(AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION)
            }
            if (Pattern.compile("退款|转账|还款|报销|[\$€£]|(?i:\\b(?:refund|transfer|repayment|reimburse\\w*|usd|eur|jpy|gbp)\\b)")
                    .matcher(normalized).find()
            ) {
                return failure(AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION)
            }
            val income = INCOME.matcher(normalized).find()
            val expense = EXPENSE.matcher(normalized).find()
            if (income == expense) {
                return failure(AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED)
            }
            val matcher = AMOUNT.matcher(text)
            if (!matcher.find()) {
                return failure(AutoRecordParseResult.Code.AMOUNT_NOT_FOUND)
            }
            val token = matcher.group(1)
            val end = matcher.end()
            if (matcher.find()) {
                return failure(AutoRecordParseResult.Code.AMBIGUOUS_AMOUNT)
            }
            if (!DECIMAL.matcher(token).matches() || !hasAmountBoundary(text, end)) {
                return failure(AutoRecordParseResult.Code.INVALID_AMOUNT)
            }
            try {
                return AutoRecordParseResult.success(
                    AutoRecordBill.builder()
                        .amount(BigDecimal(token))
                        .type(if (income) AutoRecordBill.TYPE_INCOME else AutoRecordBill.TYPE_EXPENSE)
                        .timestampMillis(timestampMillis).sourceApp(sourceApp).build()
                )
            } catch (invalid: IllegalArgumentException) {
                return failure(AutoRecordParseResult.Code.INVALID_AMOUNT)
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
        @JvmStatic
        @JvmSuppressWildcards
        fun parseLines(
            sourceApp: String?, lines: List<String?>?, timestampMillis: Long
        ): AutoRecordParseResult {
            val invalid = validateContext(sourceApp, timestampMillis)
            if (invalid != null) return invalid
            val details = readLines(sourceApp!!, lines)
            return detailResult(sourceApp, timestampMillis, details, null)
        }

        /**
         * Parses up to 256 caller-owned node snapshots, preserving their order/indices.
         * Text and a distinct content description are both inspected. All node metadata
         * participates in the 32768-unit input limit; no Android API is accessed.
         */
        @JvmStatic
        @JvmSuppressWildcards
        fun parseNodes(
            sourceApp: String?, nodes: List<AutoRecordNode?>?, timestampMillis: Long
        ): AutoRecordParseResult {
            val invalid = validateContext(sourceApp, timestampMillis)
            if (invalid != null) return invalid
            val details = readNodes(sourceApp!!, nodes)
            return detailResult(sourceApp, timestampMillis, details, null)
        }

        /**
         * Enriches a validated candidate from its nodes after the same detail-evidence
         * gates. Only blank description, merchant, time text and the asset matching its
         * direction are filled. Amount, type, timestamp, fee, source, matchers and nodes
         * are preserved. Node amounts are not required, but conflicting values fail.
         */
        @JvmStatic
        fun enrich(bill: AutoRecordBill?): AutoRecordParseResult {
            if (bill == null) return failure(AutoRecordParseResult.Code.INVALID_BILL)
            val details = readNodes(bill.getSourceApp(), bill.getNodes())
            return detailResult(bill.getSourceApp(), bill.getTimestampMillis(), details, bill)
        }

        private fun validateContext(source: String?, timestamp: Long): AutoRecordParseResult? {
            try {
                AutoRecordChecks.text("sourceApp", source, 128, true)
            } catch (invalid: IllegalArgumentException) {
                return failure(AutoRecordParseResult.Code.INVALID_SOURCE)
            }
            try {
                AutoRecordChecks.timestamp(timestamp)
            } catch (invalid: IllegalArgumentException) {
                return failure(AutoRecordParseResult.Code.INVALID_TIMESTAMP)
            }
            return null
        }

        private fun readLines(source: String, input: List<String?>?): Details {
            val details = Details()
            if (input == null || input.isEmpty()) {
                details.code = AutoRecordParseResult.Code.EMPTY_TEXT
                return details
            }
            if (input.size > AutoRecordChecks.MAX_NODES) {
                details.code = AutoRecordParseResult.Code.INVALID_TEXT
                return details
            }
            val fragments = ArrayList<String>()
            try {
                var total = source.length
                for (line in input) {
                    if (line == null) throw AutoRecordChecks.invalid("lines", "null element")
                    AutoRecordChecks.text("lines", line, 4096, false)
                    total = AutoRecordChecks.addText(total, line)
                    addFragments(fragments, line)
                }
            } catch (invalid: IllegalArgumentException) {
                details.code = AutoRecordParseResult.Code.INVALID_TEXT
                return details
            }
            return extract(fragments, details)
        }

        private fun readNodes(source: String, input: List<AutoRecordNode?>?): Details {
            val details = Details()
            if (input == null || input.size > AutoRecordChecks.MAX_NODES) {
                details.code = AutoRecordParseResult.Code.INVALID_NODES
                return details
            }
            val fragments = ArrayList<String>()
            try {
                var total = source.length
                for (node in input) {
                    if (node == null) throw AutoRecordChecks.invalid("nodes", "null element")
                    total = node.addTextLength(total)
                    addFragments(fragments, node.getText())
                    if (node.getContentDescription() != null
                        && node.getContentDescription() != node.getText()
                    ) {
                        addFragments(fragments, node.getContentDescription())
                    }
                    details.nodes.add(node)
                }
            } catch (invalid: IllegalArgumentException) {
                details.code = AutoRecordParseResult.Code.INVALID_NODES
                return details
            }
            return extract(fragments, details)
        }

        private fun addFragments(fragments: MutableList<String>, text: String?) {
            if (text == null) return
            for (line in Pattern.compile("\\r\\n|\\r|\\n").split(text, -1)) {
                val trimmed = line.trim { it <= ' ' }
                if (trimmed.isEmpty()) continue
                if (fragments.size >= 512) {
                    throw AutoRecordChecks.invalid("lines", "too many fragments")
                }
                fragments.add(trimmed)
            }
        }

        private fun extract(lines: List<String>, details: Details): Details {
            if (lines.isEmpty()) {
                details.code = AutoRecordParseResult.Code.EMPTY_TEXT
                return details
            }
            for (line in lines) {
                if (INCOMPLETE.matcher(line).find()
                    || Pattern.matches(".*(?:未完成|待付款|待收款|付款中|收款中|已退).*", line)
                ) {
                    details.code = AutoRecordParseResult.Code.UNSUCCESSFUL_TRANSACTION
                    return details
                }
                if (DETAIL_UNSUPPORTED.matcher(line).find()) {
                    details.code = AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION
                    return details
                }
                if (LIST_PAGE.matcher(line).find()) {
                    details.code = AutoRecordParseResult.Code.SUSPECTED_LIST
                    return details
                }
                if (EXPENSE.matcher(line).find() || INCOME.matcher(line).find()
                    || Pattern.matches(".*(?:交易成功|交易完成|已支付|已付款|已收款).*", line)
                ) {
                    details.success = true
                }
                if (DETAIL_INCOME.matcher(line).find()) details.income = true
            }
            var amountCount = 0
            var i = 0
            while (i < lines.size) {
                var line = lines[i++]
                val field = DETAIL_FIELD.matcher(line)
                if (field.matches()) {
                    val label = field.group(1).lowercase(Locale.ROOT)
                    var value = field.group(2).trim { it <= ' ' }
                    if (value.isEmpty() && i < lines.size
                        && !DETAIL_FIELD.matcher(lines[i]).matches()
                    ) {
                        value = lines[i++]
                    }
                    if (isOrderLabel(label)) {
                        if (details.orderId != null) {
                            details.code = AutoRecordParseResult.Code.SUSPECTED_LIST
                        } else if (!validOrderId(value)) {
                            details.code = AutoRecordParseResult.Code.INVALID_ORDER_ID
                        } else {
                            details.orderId = value
                        }
                    } else if (isTimeLabel(label)) {
                        setTime(details, value)
                    } else if (isMerchantLabel(label)) {
                        if (value.length > 512 || value.isEmpty()
                            || (details.merchant != null && details.merchant != value)
                        ) {
                            details.code = AutoRecordParseResult.Code.INVALID_DETAILS
                        } else {
                            details.merchant = value
                        }
                    } else if (isPaymentLabel(label)) {
                        if (value.length > 256 || value.isEmpty()
                            || (details.payment != null && details.payment != value)
                        ) {
                            details.code = AutoRecordParseResult.Code.INVALID_DETAILS
                        } else {
                            details.payment = value
                        }
                    } else if (!isStatusLabel(label)) {
                        if (value.isEmpty()) {
                            details.code = AutoRecordParseResult.Code.INVALID_DETAILS
                        } else {
                            details.description = if (details.description == null) value
                                else details.description + "\n" + value
                        }
                    }
                    if (details.code != null) return details
                    continue
                }
                if (Pattern.matches("(?i)^(?:币种|货币|currency)\\s*[:：]?\\s*.*$", line)) {
                    val currency = Pattern.compile("(?i)^(?:币种|货币|currency)\\s*[:：]?\\s*")
                        .matcher(line).replaceFirst("")
                    if (!Pattern.matches("(?i)CNY|RMB|人民币|元", currency)) {
                        details.code = AutoRecordParseResult.Code.UNSUPPORTED_TRANSACTION
                        return details
                    }
                    continue
                }
                if (DATE_TIME.matcher(line).matches()) {
                    setTime(details, line)
                    if (details.code != null) return details
                    continue
                }
                if (Pattern.matches("(?i)(?:实付金额|支付金额|付款金额|收款金额|交易金额|金额|amount)[:：]?", line)) {
                    if (i == lines.size) {
                        details.code = AutoRecordParseResult.Code.INVALID_AMOUNT
                        return details
                    }
                    line = lines[i++]
                }
                val amount = DETAIL_AMOUNT.matcher(line)
                if (amount.matches()) {
                    if (++amountCount > 1) {
                        details.code = AutoRecordParseResult.Code.AMBIGUOUS_AMOUNT
                        return details
                    }
                    var sign = amount.group(1)
                    var token = amount.group(2)
                    if (token.startsWith("+") || token.startsWith("-")) {
                        if (sign != null) {
                            details.code = AutoRecordParseResult.Code.INVALID_AMOUNT
                            return details
                        }
                        sign = token.substring(0, 1)
                        token = token.substring(1)
                    }
                    if (!Pattern.matches("(?:0|[1-9][0-9]{0,9})\\.[0-9]{2}", token)) {
                        details.code = AutoRecordParseResult.Code.INVALID_AMOUNT
                        return details
                    }
                    try {
                        details.amount = AutoRecordChecks.money("amount", BigDecimal(token), true)
                        details.type = if ("-" == sign) AutoRecordBill.TYPE_EXPENSE
                            else if ("+" == sign) AutoRecordBill.TYPE_INCOME else -1
                    } catch (invalid: IllegalArgumentException) {
                        details.code = AutoRecordParseResult.Code.INVALID_AMOUNT
                        return details
                    }
                } else if (Pattern.matches("(?i)^(?:[+\\-¥￥]|CNY\\b|RMB\\b|实付金额|支付金额|付款金额|收款金额|交易金额|金额|amount\\b).*$", line)) {
                    details.code = AutoRecordParseResult.Code.INVALID_AMOUNT
                    return details
                }
            }
            if (details.orderId == null && !(details.success && details.time != null)) {
                details.code = AutoRecordParseResult.Code.INSUFFICIENT_EVIDENCE
            }
            return details
        }

        private fun setTime(details: Details, value: String) {
            val date = DATE_TIME.matcher(value)
            if (value.length > 128 || !date.matches()) {
                details.code = AutoRecordParseResult.Code.INVALID_DETAILS
                return
            }
            try {
                val year = Integer.parseInt(date.group(1))
                if (year == 0) throw DateTimeException("invalid year")
                LocalDateTime.of(
                    year, Integer.parseInt(date.group(2)), Integer.parseInt(date.group(3)),
                    Integer.parseInt(date.group(4)), Integer.parseInt(date.group(5)),
                    if (date.group(6) == null) 0 else Integer.parseInt(date.group(6))
                )
                if (details.time != null && details.time != value) {
                    details.code = AutoRecordParseResult.Code.SUSPECTED_LIST
                } else {
                    details.time = value
                }
            } catch (invalid: DateTimeException) {
                details.code = AutoRecordParseResult.Code.INVALID_DETAILS
            }
        }

        @JvmStatic
        @JvmSynthetic
        internal fun validOrderId(value: String?): Boolean =
            value != null && ORDER_ID.matcher(value).matches() && Pattern.matches(".*[0-9].*", value)

        private fun isOrderLabel(label: String): Boolean =
            label == "订单号" || label == "订单编号" || label == "交易单号"
                || label == "商户单号" || label == "order id" || label == "order no"
                || label == "order no." || label == "transaction id"

        private fun isTimeLabel(label: String): Boolean =
            label.endsWith("时间") || label == "time" || label.endsWith(" time")

        private fun isMerchantLabel(label: String): Boolean =
            label.startsWith("商户") || label == "商家" || label == "收款方"
                || label == "付款方" || label == "merchant" || label == "payee"

        private fun isPaymentLabel(label: String): Boolean =
            label.endsWith("方式") || label == "payment method"

        private fun isStatusLabel(label: String): Boolean =
            label.endsWith("状态") || label == "status"

        private fun detailResult(
            source: String, timestamp: Long, details: Details, original: AutoRecordBill?
        ): AutoRecordParseResult {
            val code = details.code
            if (code != null) return failure(code)
            if (original == null && details.amount == null) {
                return failure(AutoRecordParseResult.Code.AMOUNT_NOT_FOUND)
            }
            if (details.income && details.type == AutoRecordBill.TYPE_EXPENSE) {
                return failure(AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED)
            }
            val type = if (details.type == -1 && details.income) AutoRecordBill.TYPE_INCOME else details.type
            if (original == null && type == -1) {
                return failure(AutoRecordParseResult.Code.TYPE_NOT_RECOGNIZED)
            }
            val amount = details.amount
            if (original != null && ((amount != null && amount.compareTo(original.getAmount()) != 0)
                    || (type != -1 && type != original.getType()))
            ) {
                return failure(AutoRecordParseResult.Code.INVALID_DETAILS)
            }
            var description = details.description
            if (details.orderId != null) {
                description = (if (description == null) "" else description + "\n") + "订单号：" + details.orderId
            }
            try {
                val builder = AutoRecordBill.builder().sourceApp(source)
                    .timestampMillis(timestamp).amount(if (original == null) details.amount else original.getAmount())
                    .type(if (original == null) type else original.getType()).nodes(details.nodes)
                if (original == null) {
                    builder.description(description).merchantName(details.merchant).timeText(details.time)
                    if (type == AutoRecordBill.TYPE_EXPENSE) builder.outAsset(details.payment)
                    else builder.inAsset(details.payment)
                } else {
                    builder.fee(original.getFee()).from(original.getFrom())
                        .description(fillBlank(original.getDescription(), description))
                        .merchantName(fillBlank(original.getMerchantName(), details.merchant))
                        .timeText(fillBlank(original.getTimeText(), details.time))
                        .outAsset(
                            if (original.getType() == AutoRecordBill.TYPE_EXPENSE)
                                fillBlank(original.getOutAsset(), details.payment) else original.getOutAsset()
                        )
                        .inAsset(
                            if (original.getType() == AutoRecordBill.TYPE_INCOME)
                                fillBlank(original.getInAsset(), details.payment) else original.getInAsset()
                        )
                        .outAssetMatcher(original.getOutAssetMatcher()).inAssetMatcher(original.getInAssetMatcher())
                }
                return AutoRecordParseResult.success(builder.build(), details.orderId)
            } catch (invalid: IllegalArgumentException) {
                return failure(AutoRecordParseResult.Code.INVALID_DETAILS)
            }
        }

        private fun fillBlank(original: String?, hint: String?): String? =
            if (original == null || original.trim { it <= ' ' }.isEmpty()) hint else original

        private fun hasAmountBoundary(text: String, end: Int): Boolean {
            var boundary = end
            if (boundary < text.length && text[boundary] == '元') boundary++
            if (boundary == text.length) return true
            val next = text.codePointAt(boundary)
            if (Character.isWhitespace(next) || Character.isSpaceChar(next)) return true
            if ("，。；：！？、;:!?)]}）】\"'”’".none { it.code == next }) return false
            // A punctuation mark followed by a digit may continue a malformed decimal/group.
            val after = boundary + Character.charCount(next)
            return after == text.length || !Character.isDigit(text.codePointAt(after))
        }

        private fun failure(code: AutoRecordParseResult.Code): AutoRecordParseResult =
            AutoRecordParseResult.failure(code)
    }

    private class Details {
        var code: AutoRecordParseResult.Code? = null
        val nodes: MutableList<AutoRecordNode> = ArrayList()
        var orderId: String? = null
        var description: String? = null
        var merchant: String? = null
        var payment: String? = null
        var time: String? = null
        var amount: BigDecimal? = null
        var type: Int = -1
        var success: Boolean = false
        var income: Boolean = false
    }
}
