package com.qianji.sdk.data;

/** Explicit epoch-time conversions. No device clock or default time zone is read. */
public final class EpochTime {
    private EpochTime(){}

    /** Uses floor division so -1 millisecond belongs to epoch second -1. */
    public static long secondsFromMillis(long epochMillis){
        return Math.floorDiv(epochMillis,1000L);
    }

    /** Throws ArithmeticException if multiplication would overflow. */
    public static long millisFromSeconds(long epochSeconds){
        return Math.multiplyExact(epochSeconds,1000L);
    }
}
