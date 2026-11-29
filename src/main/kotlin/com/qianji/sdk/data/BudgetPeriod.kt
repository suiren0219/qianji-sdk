package com.qianji.sdk.data

import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Objects
import java.util.Optional
import java.util.TimeZone

/**
 * Confirmed month/year budget TYPE_INFO encoding, independent of DateFilter.
 *
 * Source: original Budget.parseTypeInfo (`Budget.java:229-237`) and
 * DateFilter.getValue (`DateFilter.java:367-377`): month is year,month with a
 * 1-based month; year is year. Type 3 exists but its encoding is not assumed.
 *
 * The SDK uses strict Gregorian years 1..9999. Custom monthly start days are
 * limited to 1..28 so every month is well-defined; larger legacy rollover days
 * are ambiguous. The caller supplies the time zone.
 */
class BudgetPeriod private constructor(
    private val type: Int,
    private val year: Int,
    private val month: Int
) {
    init {
        if (year < 1 || year > 9999) {
            throw IllegalArgumentException("year must be in 1..9999")
        }
        if (type == Budget.TYPE_MONTH && (month < 1 || month > 12)) {
            throw IllegalArgumentException("month must be in 1..12")
        }
    }

    fun getType(): Int = type
    fun getYear(): Int = year
    /** Returns 1..12 for a month period, or 0 for a year period. */
    fun getMonth(): Int = month
    fun toTypeInfo(): String = if (type == Budget.TYPE_MONTH) "$year,$month" else year.toString()

    /**
     * Converts to an inclusive second range using local calendar boundaries.
     * Month uses the supplied start day in this and the next month. Year starts
     * January 1; monthStartDay is validated but otherwise ignored for a year.
     * DST changes elapsed duration; strict Calendar rejects nonexistent midnight.
     */
    fun toTimeRange(zone: TimeZone?, monthStartDay: Int): TimeRange {
        Objects.requireNonNull(zone, "zone must be explicit")
        if (monthStartDay < 1 || monthStartDay > 28) {
            throw IllegalArgumentException("monthStartDay must be in 1..28")
        }
        val calendar = GregorianCalendar(zone!!.clone() as TimeZone)
        calendar.setGregorianChange(Date(Long.MIN_VALUE))
        calendar.isLenient = false
        calendar.clear()
        calendar.set(
            year,
            if (type == Budget.TYPE_MONTH) month - 1 else Calendar.JANUARY,
            if (type == Budget.TYPE_MONTH) monthStartDay else 1,
            0,
            0,
            0
        )
        val start = EpochTime.secondsFromMillis(calendar.timeInMillis)
        calendar.add(if (type == Budget.TYPE_MONTH) Calendar.MONTH else Calendar.YEAR, 1)
        val nextStart = EpochTime.secondsFromMillis(calendar.timeInMillis)
        return TimeRange.ofSeconds(start, Math.subtractExact(nextStart, 1L))
    }

    companion object {
        @JvmStatic
        fun month(year: Int, month1Based: Int): BudgetPeriod =
            BudgetPeriod(Budget.TYPE_MONTH, year, month1Based)

        @JvmStatic
        fun year(year: Int): BudgetPeriod = BudgetPeriod(Budget.TYPE_YEAR, year, 0)

        @JvmStatic
        fun fromLegacy(type: Int, typeInfo: String?): Optional<BudgetPeriod> {
            if (typeInfo == null) return Optional.empty()
            try {
                if (type == Budget.TYPE_MONTH) {
                    val fields = typeInfo.split(",", ignoreCase = false, limit = 0)
                    if (fields.size != 2) return Optional.empty()
                    return Optional.of(month(fields[0].toInt(), fields[1].toInt()))
                }
                if (type == Budget.TYPE_YEAR) return Optional.of(year(typeInfo.toInt()))
            } catch (_: IllegalArgumentException) {
                return Optional.empty()
            }
            return Optional.empty()
        }
    }
}
