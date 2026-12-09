package com.provincy.grocery.core.logging

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small file logger for troubleshooting. Normal messages are written only while Developer mode is on.
 * An uncaught crash is always saved, so the cause is still there after the app closes.
 * The log lives in private storage and is exported by the user through the system file picker.
 */
object DevLog {
    @Volatile var enabled: Boolean = false
    private var file: File? = null
    private const val MAX_BYTES = 512 * 1024
    private val stamp get() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

    fun init(context: Context) {
        val dir = File(context.filesDir, "logs").apply { mkdirs() }
        file = File(dir, "kitchenmate-log.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            writeLine("CRASH", "Uncaught exception on thread ${thread.name}\n" + stackTrace(error))
            previous?.uncaughtException(thread, error)
        }
    }

    fun file(): File? = file?.takeIf { it.exists() && it.length() > 0 }

    fun clear() { file?.delete() }

    fun d(tag: String, message: String) {
        Log.d(tag, message)
        if (enabled) writeLine(tag, message)
    }

    fun e(tag: String, message: String, error: Throwable? = null) {
        Log.e(tag, message, error)
        if (enabled) writeLine(tag, message + (error?.let { "\n" + stackTrace(it) } ?: ""))
    }

    private fun stackTrace(t: Throwable): String = StringWriter().also { t.printStackTrace(PrintWriter(it)) }.toString()

    @Synchronized
    private fun writeLine(tag: String, message: String) {
        val f = file ?: return
        try {
            if (f.length() > MAX_BYTES) f.writeText(f.readText().takeLast(MAX_BYTES / 2))
            f.appendText("$stamp [$tag] $message\n")
        } catch (_: Exception) {
            // Logging must never crash the app.
        }
    }
}
