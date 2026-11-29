package com.qianji.sdk.data;

import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Objects;
import java.util.Optional;
import java.util.TimeZone;

/**
 * Confirmed month/year budget TYPE_INFO encoding, independent of DateFilter.
 *
 * <p>Source: original Budget.parseTypeInfo, {@code Budget.java:229-237}, and
 * DateFilter.getValue, {@code DateFilter.java:367-377}: month is
 * {@code year,month} with a 1-based month; year is {@code year}. Type 3 exists
 * but Budget.parseTypeInfo returns null for it. Its encoding is not assumed here.</p>
 *
 * <p>The SDK uses strict Gregorian years 1..9999. Custom monthly start days are
 * limited to 1..28 so every month is well-defined; original BookConfig accepts
 * larger days using lenient Calendar rollover, whose edge behavior is ambiguous.
 * This restriction is deliberate and is not a claim of exact legacy behavior for
 * start days 29..31. The caller supplies the time zone.</p>
 */
public final class BudgetPeriod {
    private final int type,year,month;
    private BudgetPeriod(int type,int year,int month){
        if(year<1||year>9999){throw new IllegalArgumentException("year must be in 1..9999");}
        if(type==Budget.TYPE_MONTH&&(month<1||month>12)){
            throw new IllegalArgumentException("month must be in 1..12");
        }
        this.type=type;
        this.year=year;
        this.month=month;
    }
    public static BudgetPeriod month(int year,int month1Based){
        return new BudgetPeriod(Budget.TYPE_MONTH,year,month1Based);
    }
    public static BudgetPeriod year(int year){return new BudgetPeriod(Budget.TYPE_YEAR,year,0);}
    public int getType(){return type;}
    public int getYear(){return year;}
    /** Returns 1..12 for a month period, or 0 for a year period. */
    public int getMonth(){return month;}
    public String toTypeInfo(){return type==Budget.TYPE_MONTH?year+","+month:Integer.toString(year);}

    /** Returns empty for null, malformed, unsupported, or out-of-range source values. */
    public static Optional<BudgetPeriod> fromLegacy(int type,String typeInfo){
        if(typeInfo==null){return Optional.empty();}
        try{
            if(type==Budget.TYPE_MONTH){
                String[] fields=typeInfo.split(",",-1);
                if(fields.length!=2){return Optional.empty();}
                return Optional.of(month(Integer.parseInt(fields[0]),Integer.parseInt(fields[1])));
            }
            if(type==Budget.TYPE_YEAR){return Optional.of(year(Integer.parseInt(typeInfo)));}
        }catch(IllegalArgumentException invalid){
            return Optional.empty();
        }
        return Optional.empty();
    }

    /**
     * Converts to an inclusive second range, calculated by local calendar boundaries.
     * Month uses the supplied start day in this and the next month. Year always
     * starts January 1; monthStartDay is validated but otherwise ignored for a year.
     * DST therefore changes elapsed duration instead of forcing fixed 24-hour days.
     * Nonexistent local midnight is rejected by strict Calendar rather than guessed.
     */
    public TimeRange toTimeRange(TimeZone zone,int monthStartDay){
        Objects.requireNonNull(zone,"zone must be explicit");
        if(monthStartDay<1||monthStartDay>28){
            throw new IllegalArgumentException("monthStartDay must be in 1..28");
        }
        GregorianCalendar calendar=new GregorianCalendar((TimeZone)zone.clone());
        calendar.setGregorianChange(new Date(Long.MIN_VALUE));
        calendar.setLenient(false);
        calendar.clear();
        calendar.set(year,type==Budget.TYPE_MONTH?month-1:Calendar.JANUARY,
                type==Budget.TYPE_MONTH?monthStartDay:1,0,0,0);
        long start=EpochTime.secondsFromMillis(calendar.getTimeInMillis());
        calendar.add(type==Budget.TYPE_MONTH?Calendar.MONTH:Calendar.YEAR,1);
        long nextStart=EpochTime.secondsFromMillis(calendar.getTimeInMillis());
        return TimeRange.ofSeconds(start,Math.subtractExact(nextStart,1L));
    }
}
