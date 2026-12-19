package com.example.data

import org.json.JSONArray
import java.security.MessageDigest

/**
 * Validates and applies a Tasker-originated value to an existing, non-formula project global.
 * The caller must verify the shared token before invoking apply().
 */
object TaskerVariableBridge {
    fun isAuthorized(suppliedToken: String?, expectedToken: String?): Boolean {
        if (suppliedToken.isNullOrBlank() || expectedToken.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            suppliedToken.toByteArray(Charsets.UTF_8),
            expectedToken.toByteArray(Charsets.UTF_8)
        )
    }

    fun apply(json: String, name: String, value: String): String? {
        if (!name.matches(Regex("[A-Za-z_][A-Za-z0-9_]{0,63}"))) return null
        if (value.length > MAX_VALUE_LENGTH) return null
        return runCatching {
            val globals = JSONArray(json)
            var updated = false
            for (index in 0 until globals.length()) {
                val item = globals.optJSONObject(index) ?: continue
                if (item.optString("name") != name) continue
                if (item.optString("formula").isNotBlank()) return null
                item.put("value", value)
                updated = true
                break
            }
            if (updated) globals.toString() else null
        }.getOrNull()
    }

    const val MAX_VALUE_LENGTH = 4096
}
