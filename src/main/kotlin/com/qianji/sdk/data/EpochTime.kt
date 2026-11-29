package com.qianji.sdk.data

/** Explicit epoch-time conversions. No device clock or default time zone is read. */
class EpochTime private constructor() {
    companion object {
        /** Uses floor division so -1 millisecond belongs to epoch second -1. */
        @JvmStatic
        fun secondsFromMillis(epochMillis: Long): Long = Math.floorDiv(epochMillis, 1000L)

        /** Throws ArithmeticException if multiplication would overflow. */
        @JvmStatic
        fun millisFromSeconds(epochSeconds: Long): Long = Math.multiplyExact(epochSeconds, 1000L)
    }
}
