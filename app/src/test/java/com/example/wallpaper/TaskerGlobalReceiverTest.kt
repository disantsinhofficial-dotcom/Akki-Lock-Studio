package com.example.wallpaper

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskerGlobalReceiverTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val preferences by lazy {
        context.getSharedPreferences(AkkiWallpaperService.PREFS, Context.MODE_PRIVATE)
    }

    @Before
    fun setUp() {
        preferences.edit().clear()
            .putString(TaskerGlobalReceiver.KEY_TASKER_TOKEN, "test-token")
            .putString(
                AkkiWallpaperService.KEY_GLOBALS,
                JSONArray()
                    .put(JSONObject().put("name", "score").put("value", "1").put("formula", ""))
                    .put(JSONObject().put("name", "derived").put("value", "").put("formula", "score * 2"))
                    .toString()
            )
            .commit()
    }

    @Test
    fun authenticatedBroadcastUpdatesExistingLiteralGlobal() {
        val intent = Intent(TaskerGlobalReceiver.ACTION_UPDATE_GLOBAL)
            .putExtra(TaskerGlobalReceiver.EXTRA_TOKEN, "test-token")
            .putExtra(TaskerGlobalReceiver.EXTRA_NAME, "score")
            .putExtra(TaskerGlobalReceiver.EXTRA_VALUE, "42")

        TaskerGlobalReceiver().onReceive(context, intent)

        val globals = JSONArray(preferences.getString(AkkiWallpaperService.KEY_GLOBALS, "[]"))
        assertEquals("42", globals.getJSONObject(0).getString("value"))
        assertEquals("score * 2", globals.getJSONObject(1).getString("formula"))
    }

    @Test
    fun wrongTokenLeavesGlobalsUnchanged() {
        val before = preferences.getString(AkkiWallpaperService.KEY_GLOBALS, "[]")
        val intent = Intent(TaskerGlobalReceiver.ACTION_UPDATE_GLOBAL)
            .putExtra(TaskerGlobalReceiver.EXTRA_TOKEN, "wrong-token")
            .putExtra(TaskerGlobalReceiver.EXTRA_NAME, "score")
            .putExtra(TaskerGlobalReceiver.EXTRA_VALUE, "42")

        TaskerGlobalReceiver().onReceive(context, intent)

        assertEquals(before, preferences.getString(AkkiWallpaperService.KEY_GLOBALS, "[]"))
    }

    @Test
    fun formulaGlobalCannotBeChangedByBroadcast() {
        val intent = Intent(TaskerGlobalReceiver.ACTION_UPDATE_GLOBAL)
            .putExtra(TaskerGlobalReceiver.EXTRA_TOKEN, "test-token")
            .putExtra(TaskerGlobalReceiver.EXTRA_NAME, "derived")
            .putExtra(TaskerGlobalReceiver.EXTRA_VALUE, "999")

        TaskerGlobalReceiver().onReceive(context, intent)

        val globals = JSONArray(preferences.getString(AkkiWallpaperService.KEY_GLOBALS, "[]"))
        assertEquals("1", globals.getJSONObject(0).getString("value"))
        assertEquals("score * 2", globals.getJSONObject(1).getString("formula"))
        assertEquals("", globals.getJSONObject(1).getString("value"))
    }

    @Test
    fun unrelatedActionIsIgnored() {
        val before = preferences.getString(AkkiWallpaperService.KEY_GLOBALS, "[]")
        TaskerGlobalReceiver().onReceive(context, Intent("unrelated.action"))
        assertEquals(before, preferences.getString(AkkiWallpaperService.KEY_GLOBALS, "[]"))
    }
}
