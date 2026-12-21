package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.json.JSONArray
import org.json.JSONObject

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TaskerVariableBridgeTest {
    @Test
    fun acceptsOnlyMatchingNonBlankTokens() {
        assertTrue(TaskerVariableBridge.isAuthorized("secret", "secret"))
        assertFalse(TaskerVariableBridge.isAuthorized("", "secret"))
        assertFalse(TaskerVariableBridge.isAuthorized("secret", ""))
        assertFalse(TaskerVariableBridge.isAuthorized("wrong", "secret"))
        assertFalse(TaskerVariableBridge.isAuthorized(null, "secret"))
    }

    @Test
    fun updatesExistingLiteralGlobalOnly() {
        val source = JSONArray()
            .put(JSONObject().put("name", "score").put("value", "1").put("formula", ""))
            .put(JSONObject().put("name", "derived").put("value", "").put("formula", "score * 2"))
            .toString()

        val updated = TaskerVariableBridge.apply(source, "score", "42")
        assertTrue(updated != null)
        val result = JSONArray(updated!!)
        assertEquals("42", result.getJSONObject(0).getString("value"))
        assertEquals("score * 2", result.getJSONObject(1).getString("formula"))
    }

    @Test
    fun rejectsUnknownNamesFormulaGlobalsAndInvalidNames() {
        val source = JSONArray()
            .put(JSONObject().put("name", "derived").put("value", "").put("formula", "1 + 2"))
            .toString()
        assertNull(TaskerVariableBridge.apply(source, "missing", "4"))
        assertNull(TaskerVariableBridge.apply(source, "derived", "4"))
        assertNull(TaskerVariableBridge.apply(source, "not valid", "4"))
    }

    @Test
    fun rejectsOversizedValuesAndMalformedJson() {
        val source = JSONArray()
            .put(JSONObject().put("name", "note").put("value", "").put("formula", ""))
            .toString()
        assertNull(TaskerVariableBridge.apply(source, "note", "x".repeat(TaskerVariableBridge.MAX_VALUE_LENGTH + 1)))
        assertNull(TaskerVariableBridge.apply("not-json", "note", "ok"))
    }
}
