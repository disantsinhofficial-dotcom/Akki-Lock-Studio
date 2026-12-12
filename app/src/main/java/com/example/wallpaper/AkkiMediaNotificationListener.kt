package com.example.wallpaper

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Reads active media-session metadata only after the user explicitly enables
 * Akki Lock Studio in Android's Notification access settings.
 */
class AkkiMediaNotificationListener : NotificationListenerService() {
    private var sessionManager: MediaSessionManager? = null
    private val callbacks = mutableMapOf<MediaController, MediaController.Callback>()

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        updateSessions(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        sessionManager = getSystemService(MEDIA_SESSION_SERVICE) as? MediaSessionManager
        runCatching {
            sessionManager?.addOnActiveSessionsChangedListener(
                sessionsChanged,
                ComponentName(this, AkkiMediaNotificationListener::class.java)
            )
            updateSessions(sessionManager?.getActiveSessions(
                ComponentName(this, AkkiMediaNotificationListener::class.java)
            ).orEmpty())
        }.onFailure { Log.w(TAG, "Unable to read active media sessions", it) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshSessions()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshSessions()
    }

    override fun onListenerDisconnected() {
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsChanged) }
        callbacks.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
        callbacks.clear()
        clearMetadata()
        sessionManager = null
        super.onListenerDisconnected()
    }

    private fun refreshSessions() {
        runCatching {
            updateSessions(sessionManager?.getActiveSessions(
                ComponentName(this, AkkiMediaNotificationListener::class.java)
            ).orEmpty())
        }.onFailure { Log.w(TAG, "Unable to refresh media sessions", it) }
    }

    private fun updateSessions(controllers: List<MediaController>) {
        val active = controllers.toSet()
        callbacks.keys.filter { it !in active }.forEach { controller ->
            callbacks.remove(controller)?.let { callback ->
                runCatching { controller.unregisterCallback(callback) }
            }
        }
        controllers.forEach { controller ->
            if (!callbacks.containsKey(controller)) {
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: android.media.MediaMetadata?) {
                        refreshSessions()
                    }
                    override fun onPlaybackStateChanged(state: android.media.session.PlaybackState?) {
                        refreshSessions()
                    }
                }
                callbacks[controller] = callback
                runCatching { controller.registerCallback(callback) }
            }
        }

        val selected = controllers.firstOrNull {
            it.playbackState?.state == android.media.session.PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull()
        val metadata = selected?.metadata
        val state = selected?.playbackState?.state
        val prefs = getSharedPreferences(AkkiWallpaperService.PREFS, MODE_PRIVATE)
        prefs.edit()
            .putString(AkkiWallpaperService.KEY_MUSIC_TITLE, metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE).orEmpty())
            .putString(AkkiWallpaperService.KEY_MUSIC_ARTIST, metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST).orEmpty())
            .putString(AkkiWallpaperService.KEY_MUSIC_ALBUM, metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ALBUM).orEmpty())
            .putBoolean(AkkiWallpaperService.KEY_MUSIC_PLAYING, state == android.media.session.PlaybackState.STATE_PLAYING)
            .putBoolean(AkkiWallpaperService.KEY_MUSIC_AVAILABLE, selected != null)
            .apply()
    }

    private fun clearMetadata() {
        getSharedPreferences(AkkiWallpaperService.PREFS, MODE_PRIVATE).edit()
            .remove(AkkiWallpaperService.KEY_MUSIC_TITLE)
            .remove(AkkiWallpaperService.KEY_MUSIC_ARTIST)
            .remove(AkkiWallpaperService.KEY_MUSIC_ALBUM)
            .putBoolean(AkkiWallpaperService.KEY_MUSIC_PLAYING, false)
            .putBoolean(AkkiWallpaperService.KEY_MUSIC_AVAILABLE, false)
            .apply()
    }

    companion object {
        private const val TAG = "AkkiMediaListener"
    }
}
