package com.taka.auravinyl.platform

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Synchronous local QA bridge callable via:
 *   adb shell content call --uri content://com.taka.auravinyl.debug --method <cmd> [--arg <val>]
 * Bypasses Android 16 background BroadcastQueue deferral during automated headset verification.
 */
class DebugCommandProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context?.applicationContext ?: return Bundle().apply { putString("status", "no_context") }
        val intent = Intent(DebugBridge.ACTION).apply {
            putExtra("cmd", method)
            if (!arg.isNullOrBlank()) {
                when (method) {
                    "capture", "capture_lyrics" -> putExtra("name", arg)
                    "tab", "subpanel", "skip_queue", "open_playlist", "open_curated" -> putExtra("idx", arg.toIntOrNull() ?: 0)
                    "search" -> putExtra("q", arg)
                    else -> putExtra("arg", arg)
                }
            }
            extras?.let { putExtras(it) }
        }
        DebugBridge.handleIntent(ctx, intent)
        return Bundle().apply { putString("status", "ok:$method") }
    }

    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
