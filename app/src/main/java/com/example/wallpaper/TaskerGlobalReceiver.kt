package com.example.wallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.TaskerVariableBridge

/** Receives explicitly addressed Tasker broadcasts protected by a user-managed shared token. */
class TaskerGlobalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_UPDATE_GLOBAL) return
        val prefs = context.getSharedPreferences(AkkiWallpaperService.PREFS, Context.MODE_PRIVATE)
        val expectedToken = prefs.getString(KEY_TASKER_TOKEN, null) ?: return
        val suppliedToken = intent.getStringExtra(EXTRA_TOKEN)
        if (!TaskerVariableBridge.isAuthorized(suppliedToken, expectedToken)) return

        val name = intent.getStringExtra(EXTRA_NAME) ?: return
        val value = intent.getStringExtra(EXTRA_VALUE) ?: return
        val current = prefs.getString(AkkiWallpaperService.KEY_GLOBALS, "[]") ?: "[]"
        val updated = TaskerVariableBridge.apply(current, name, value) ?: return
        prefs.edit().putString(AkkiWallpaperService.KEY_GLOBALS, updated).apply()
    }

    companion object {
        const val ACTION_UPDATE_GLOBAL = "com.example.akki.action.UPDATE_GLOBAL"
        const val EXTRA_TOKEN = "bridge_token"
        const val EXTRA_NAME = "global_name"
        const val EXTRA_VALUE = "global_value"
        const val KEY_TASKER_TOKEN = "tasker_bridge_token"
    }
}
