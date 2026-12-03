package com.example.service

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object CrashLogger {
    private const val TAG = "DhamuCrashLogger"
    private const val LOG_DIR = "crash_logs"
    private const val LOG_FILE = "crash_history.log"
    private const val MAX_BYTES = 64 * 1024L

    @Volatile
    private var installed = false
    private val writeLock = Any()

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appCtx = context.applicationContext
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    writeEntry(
                        context = appCtx,
                        level = "FATAL",
                        tag = "UncaughtException[${thread.name}]",
                        message = throwable.message ?: throwable.javaClass.simpleName,
                        throwable = throwable
                    )
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    fun recordError(context: Context?, tag: String, message: String, throwable: Throwable? = null) {
        if (throwable != null) {
            Log.e(tag, message, throwable)
        } else {
            Log.e(tag, message)
        }
        if (context != null) {
            runCatching {
                writeEntry(
                    context = context.applicationContext,
                    level = "ERROR",
                    tag = tag,
                    message = message,
                    throwable = throwable
                )
            }
        }
    }

    fun readLogs(context: Context): String {
        return synchronized(writeLock) {
            val file = logFile(context.applicationContext)
            if (file.exists()) {
                runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
            } else ""
        }
    }

    fun clearLogs(context: Context) {
        synchronized(writeLock) {
            val file = logFile(context.applicationContext)
            if (file.exists()) {
                runCatching { file.delete() }
            }
        }
    }

    private fun writeEntry(
        context: Context,
        level: String,
        tag: String,
        message: String,
        throwable: Throwable?
    ) {
        synchronized(writeLock) {
            val dir = File(context.filesDir, LOG_DIR).apply { mkdirs() }
            val file = File(dir, LOG_FILE)
            if (file.exists() && file.length() > MAX_BYTES) {
                val tail = runCatching {
                    file.readText(Charsets.UTF_8).takeLast((MAX_BYTES / 2).toInt())
                }.getOrDefault("")
                file.writeText(tail, Charsets.UTF_8)
            }

            val timestamp = runCatching {
                LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            }.getOrDefault("unknown-time")

            val trace = if (throwable != null) {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                sw.toString()
            } else ""

            val entry = buildString {
                appendLine("=== [$level] $timestamp | API ${Build.VERSION.SDK_INT} (${Build.MODEL}) | v${BuildConfig.VERSION_NAME} ===")
                appendLine("Tag: $tag | Message: $message")
                if (trace.isNotBlank()) {
                    appendLine(trace.trimEnd())
                }
                appendLine()
            }
            Log.e(TAG, entry)
            file.appendText(entry, Charsets.UTF_8)
        }
    }

    private fun logFile(context: Context): File =
        File(File(context.filesDir, LOG_DIR), LOG_FILE)
}
