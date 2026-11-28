package com.screentime.app

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Grava a ultima excecao nao tratada em um arquivo interno do app.
 * Na proxima abertura o MainActivity mostra esse texto na tela, para que
 * o usuario possa copiar e enviar (funciona mesmo sem adb/USB).
 */
object CrashLogger {

    private const val FILE_NAME = "last_crash.txt"
    private const val TAG = "TelaLeve/Crash"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val stack = StringWriter()
                error.printStackTrace(PrintWriter(stack))
                val header = buildString {
                    append("Data: ")
                    append(
                        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                            .format(Date())
                    )
                    append("\nThread: ")
                    append(thread.name)
                    append("\n\n")
                }
                file(appContext).writeText(header + stack.toString())
                Log.e(TAG, "Crash salvo em arquivo", error)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun readLast(context: Context): String? {
        val f = file(context)
        return if (f.exists() && f.length() > 0) {
            runCatching { f.readText() }.getOrNull()
        } else null
    }

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)
}
