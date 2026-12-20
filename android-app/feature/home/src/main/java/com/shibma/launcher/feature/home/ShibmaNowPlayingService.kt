package com.shibma.launcher.feature.home

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.service.notification.NotificationListenerService

data class NowPlayingInfo(
    val title: String,
    val artist: String,
    val packageName: String,
    val isPlaying: Boolean
)

/**
 * Optional opt-in NotificationListenerService enabling live Now Playing title & transport controls
 * inside Shibma Control Center and DreamService screensaver. Zero cost unless user grants access.
 */
class ShibmaNowPlayingService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    companion object {
        @Volatile
        private var instance: ShibmaNowPlayingService? = null

        fun isAccessGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            return flat.contains(context.packageName)
        }

        private fun activeController(context: Context): MediaController? {
            if (!isAccessGranted(context)) return null
            return runCatching {
                val mgr = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
                val cn = ComponentName(context, ShibmaNowPlayingService::class.java)
                val list = mgr.getActiveSessions(cn)
                list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
            }.getOrNull()
        }

        fun readCurrentMedia(context: Context): NowPlayingInfo? {
            val c = activeController(context) ?: return null
            val meta = c.metadata ?: return null
            val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: return null
            val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: ""
            val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
            return NowPlayingInfo(title = title, artist = artist, packageName = c.packageName, isPlaying = playing)
        }

        fun togglePlayPause(context: Context): Boolean {
            val c = activeController(context) ?: return false
            val tc = c.transportControls
            if (c.playbackState?.state == PlaybackState.STATE_PLAYING) tc.pause() else tc.play()
            return true
        }

        fun skipNext(context: Context): Boolean {
            val c = activeController(context) ?: return false
            c.transportControls.skipToNext()
            return true
        }

        fun skipPrevious(context: Context): Boolean {
            val c = activeController(context) ?: return false
            c.transportControls.skipToPrevious()
            return true
        }
    }
}
