package com.qianji.sdk.data;

/**
 * Inclusive epoch-second interval. Both boundary seconds are included, matching
 * the observed legacy month range (next start minus one second) in
 * {@code data/db/dbhelper/n.java:1797-1817}.
 */
public final class TimeRange {
    private final long startInSec,endInSec;
    private TimeRange(long startInSec,long endInSec){
        if(endInSec<startInSec){throw new IllegalArgumentException("endInSec precedes startInSec");}
        this.startInSec=startInSec;
        this.endInSec=endInSec;
    }
    public static TimeRange ofSeconds(long startInclusive,long endInclusive){
        return new TimeRange(startInclusive,endInclusive);
    }
    public long getStartInSec(){return startInSec;}
    public long getEndInSec(){return endInSec;}
    public boolean contains(long epochSeconds){return epochSeconds>=startInSec&&epochSeconds<=endInSec;}
}
