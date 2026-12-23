package com.example.savepass.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Copies sensitive values and auto-clears the clipboard after a timeout
 * (default 60 s per spec). Android 13+ already redacts the clipboard after a
 * while; we still wipe it explicitly for older devices.
 *
 * Callers keep the returned [Job] and cancel it to restart the countdown or
 * to wipe immediately on lock.
 */
object ClipboardHelper {

    fun copySensitive(
        context: Context,
        label: String,
        text: String,
        timeoutSeconds: Int,
        scope: CoroutineScope,
        onCopied: () -> Unit = {},
        onCleared: () -> Unit = {},
    ): Job = scope.launch {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            onCopied()
            return@launch
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        onCopied()
        delay(timeoutSeconds.coerceAtLeast(1) * 1000L)
        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
        onCleared()
    }
}
