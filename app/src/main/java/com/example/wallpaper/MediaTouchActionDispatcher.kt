package com.example.wallpaper

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent
import java.util.Locale

/**
 * Sends standard Android media-button events to the currently active media session.
 * This works with the foreground music player without requiring notification-listener access.
 */
internal object MediaTouchActionDispatcher {
    fun keyCodeFor(action: String): Int? = when (action.uppercase(Locale.ROOT)) {
        "PLAY_PAUSE" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        "NEXT_TRACK", "NEXT_PROJECT" -> KeyEvent.KEYCODE_MEDIA_NEXT
        "PREVIOUS_TRACK" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        else -> null
    }

    fun dispatch(context: Context, action: String): Boolean {
        val keyCode = keyCodeFor(action) ?: return false
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        val downTime = SystemClock.uptimeMillis()
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode)
        )
        audioManager.dispatchMediaKeyEvent(
            KeyEvent(downTime, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, keyCode)
        )
        return true
    }
}
