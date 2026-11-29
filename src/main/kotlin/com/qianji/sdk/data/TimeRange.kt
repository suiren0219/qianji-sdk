package com.qianji.sdk.data

/**
 * Inclusive epoch-second interval. Both boundary seconds are included, matching
 * the observed legacy month range (next start minus one second) in
 * `data/db/dbhelper/n.java:1797-1817`.
 */
class TimeRange private constructor(private val startInSec: Long, private val endInSec: Long) {
    init {
        if (endInSec < startInSec) {
            throw IllegalArgumentException("endInSec precedes startInSec")
        }
    }

    fun getStartInSec(): Long = startInSec
    fun getEndInSec(): Long = endInSec
    fun contains(epochSeconds: Long): Boolean = epochSeconds >= startInSec && epochSeconds <= endInSec

    companion object {
        @JvmStatic
        fun ofSeconds(startInclusive: Long, endInclusive: Long): TimeRange =
            TimeRange(startInclusive, endInclusive)
    }
}
