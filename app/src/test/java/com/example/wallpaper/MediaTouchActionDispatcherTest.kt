package com.example.wallpaper

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaTouchActionDispatcherTest {
    @Test
    fun playPauseMapsToStandardMediaButton() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, MediaTouchActionDispatcher.keyCodeFor("PLAY_PAUSE"))
    }

    @Test
    fun nextAndPreviousMapToTrackControls() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, MediaTouchActionDispatcher.keyCodeFor("NEXT_TRACK"))
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, MediaTouchActionDispatcher.keyCodeFor("PREVIOUS_TRACK"))
    }

    @Test
    fun legacyNextProjectValueRemainsCompatibleAsNextTrack() {
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, MediaTouchActionDispatcher.keyCodeFor("NEXT_PROJECT"))
    }

    @Test
    fun unknownAndNonMediaActionsAreIgnored() {
        assertNull(MediaTouchActionDispatcher.keyCodeFor("OPEN_APP"))
        assertNull(MediaTouchActionDispatcher.keyCodeFor("UNKNOWN"))
    }
}
