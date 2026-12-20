package com.shibma.launcher.feature.home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

data class WatchNextEntry(
    val title: String,
    val description: String,
    val packageName: String,
    val intentUri: String
)

/**
 * Queries Android TV Watch Next / Continue Watching programs on API 26+ (Google TV, Shield, Sony, TCL).
 * Gracefully returns empty on API 24–25 boxes or when permission is unavailable.
 */
object WatchNextRepository {

    private val WATCH_NEXT_URI: Uri = Uri.parse("content://android.media.tv/watch_next_program")

    fun loadWatchNext(context: Context, maxItems: Int = 8): List<WatchNextEntry> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return emptyList()
        return runCatching {
            val projection = arrayOf(
                "title",
                "short_description",
                "package_name",
                "intent_uri"
            )
            val out = ArrayList<WatchNextEntry>()
            context.contentResolver.query(WATCH_NEXT_URI, projection, null, null, null)?.use { cursor ->
                val tIdx = cursor.getColumnIndex("title")
                val dIdx = cursor.getColumnIndex("short_description")
                val pIdx = cursor.getColumnIndex("package_name")
                val iIdx = cursor.getColumnIndex("intent_uri")
                while (cursor.moveToNext() && out.size < maxItems) {
                    val title = if (tIdx >= 0) cursor.getString(tIdx).orEmpty() else ""
                    val desc = if (dIdx >= 0) cursor.getString(dIdx).orEmpty() else ""
                    val pkg = if (pIdx >= 0) cursor.getString(pIdx).orEmpty() else ""
                    val uri = if (iIdx >= 0) cursor.getString(iIdx).orEmpty() else ""
                    if (title.isNotBlank() && uri.isNotBlank()) {
                        out.add(WatchNextEntry(title, desc, pkg, uri))
                    }
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun launchEntry(context: Context, entry: WatchNextEntry): Boolean {
        return runCatching {
            val intent = Intent.parseUri(entry.intentUri, Intent.URI_INTENT_SCHEME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
