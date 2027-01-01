package com.nuvio.tv.core.logging

import androidx.annotation.OptIn
import androidx.media3.common.util.Log as Media3Log
import androidx.media3.common.util.UnstableApi

/** Media3 logs stream URLs in its error messages. */
@OptIn(UnstableApi::class)
object RedactingMedia3Logger : Media3Log.Logger {
    override fun d(tag: String, message: String, throwable: Throwable?) { Log.d(tag, message, throwable) }
    override fun i(tag: String, message: String, throwable: Throwable?) { Log.i(tag, message, throwable) }
    override fun w(tag: String, message: String, throwable: Throwable?) { Log.w(tag, message, throwable) }
    override fun e(tag: String, message: String, throwable: Throwable?) { Log.e(tag, message, throwable) }
}
