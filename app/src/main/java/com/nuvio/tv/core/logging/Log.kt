package com.nuvio.tv.core.logging

import android.util.Log as AndroidLog

/**
 * Same calls as android.util.Log, with the private parts of URLs removed first.
 * An AIOStreams URL contains the user's whole configuration, so app code must log through this object.
 */
object Log {
    const val VERBOSE = AndroidLog.VERBOSE
    const val DEBUG = AndroidLog.DEBUG
    const val INFO = AndroidLog.INFO
    const val WARN = AndroidLog.WARN
    const val ERROR = AndroidLog.ERROR

    fun v(tag: String, msg: String, tr: Throwable? = null): Int = AndroidLog.v(tag, format(msg, tr))
    fun d(tag: String, msg: String, tr: Throwable? = null): Int = AndroidLog.d(tag, format(msg, tr))
    fun i(tag: String, msg: String, tr: Throwable? = null): Int = AndroidLog.i(tag, format(msg, tr))
    fun w(tag: String, msg: String, tr: Throwable? = null): Int = AndroidLog.w(tag, format(msg, tr))
    fun e(tag: String, msg: String, tr: Throwable? = null): Int = AndroidLog.e(tag, format(msg, tr))
    fun println(priority: Int, tag: String, msg: String): Int = AndroidLog.println(priority, tag, redactUrls(msg))
    fun isLoggable(tag: String, level: Int): Boolean = AndroidLog.isLoggable(tag, level)

    private fun format(msg: String, tr: Throwable?): String =
        if (tr == null) redactUrls(msg) else redactUrls("$msg\n${tr.stackTraceToString()}")
}
