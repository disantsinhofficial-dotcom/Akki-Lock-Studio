package com.example

import com.example.data.AnimationKeyframe
import com.example.data.LayerModel
import com.example.data.LayerType
import com.example.data.ProjectRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProjectRuntimeTest {
    @Test
    fun evaluatesArithmeticAndNamedGlobals() {
        assertEquals(25.0, ProjectRuntime.evaluateFormula("(battery + 10) / 2", mapOf("battery" to 40.0))!!, 0.0001)
    }

    @Test
    fun resolvesFormulaBackedGlobalsAndRejectsCycles() {
        val resolved = ProjectRuntime.resolveGlobals(mapOf(
            "base" to ("10" to ""),
            "double" to ("0" to "base * 2"),
            "final" to ("0" to "double + 5"),
            "cycleA" to ("0" to "cycleB + 1"),
            "cycleB" to ("0" to "cycleA + 1")
        ))
        assertEquals(10.0, resolved["base"]!!, 0.0001)
        assertEquals(20.0, resolved["double"]!!, 0.0001)
        assertEquals(25.0, resolved["final"]!!, 0.0001)
        assertEquals(false, resolved.containsKey("cycleA"))
    }

    @Test
    fun resolvesForwardReferencesIndependentlyAndRecomputesChangedInputs() {
        val definitions = linkedMapOf(
            "total" to ("0" to "subtotal + tax"),
            "subtotal" to ("0" to "price * quantity"),
            "tax" to ("5" to ""),
            "quantity" to ("2" to ""),
            "price" to ("10" to ""),
            "cycleA" to ("0" to "cycleB + 1"),
            "cycleB" to ("0" to "cycleA + 1"),
            "blocked" to ("0" to "cycleA + 10"),
            "unrelated" to ("7" to "")
        )

        val first = ProjectRuntime.resolveGlobals(definitions)
        assertEquals(25.0, first["total"]!!, 0.0001)
        assertEquals(7.0, first["unrelated"]!!, 0.0001)
        assertNull(first["cycleA"])
        assertNull(first["cycleB"])
        assertNull(first["blocked"])

        val updated = ProjectRuntime.resolveGlobals(definitions + ("price" to ("20" to "")))
        assertEquals(45.0, updated["total"]!!, 0.0001)
    }

    @Test
    fun supportsMathFunctionsConstantsAndPowerPrecedence() {
        assertEquals(8.0, ProjectRuntime.evaluateFormula("2^3", emptyMap())!!, 0.0001)
        assertEquals(512.0, ProjectRuntime.evaluateFormula("2^3^2", emptyMap())!!, 0.0001)
        assertEquals(-4.0, ProjectRuntime.evaluateFormula("-2^2", emptyMap())!!, 0.0001)
        assertEquals(4.0, ProjectRuntime.evaluateFormula("(-2)^2", emptyMap())!!, 0.0001)
        assertEquals(0.25, ProjectRuntime.evaluateFormula("2^-2", emptyMap())!!, 0.0001)
        assertEquals(7.0, ProjectRuntime.evaluateFormula("1 + max(2, 3) * 2", emptyMap())!!, 0.0001)
        assertEquals(3.0, ProjectRuntime.evaluateFormula("sqrt(9) + abs(-0)", emptyMap())!!, 0.0001)
        assertEquals(75.0, ProjectRuntime.evaluateFormula("clamp(battery * 1.5, 0, 100)", mapOf("battery" to 50.0))!!, 0.0001)
        assertEquals(Math.PI, ProjectRuntime.evaluateFormula("pi", emptyMap())!!, 0.0001)
    }

    @Test
    fun rejectsMalformedFunctionsAndNonFiniteResults() {
        assertNull(ProjectRuntime.evaluateFormula("sqrt(-1)", emptyMap()))
        assertNull(ProjectRuntime.evaluateFormula("unknown(2)", emptyMap()))
        assertNull(ProjectRuntime.evaluateFormula("1e999", emptyMap()))
        assertNull(ProjectRuntime.evaluateFormula("clamp(1, 3, 2)", emptyMap()))
    }

    @Test
    fun rejectsUnknownNamesAndDivisionByZero() {
        assertNull(ProjectRuntime.evaluateFormula("missing + 1", emptyMap()))
        assertNull(ProjectRuntime.evaluateFormula("10 / 0", emptyMap()))
    }

    @Test
    fun repeatCountAllowsAdditionalCyclesAndZeroLoopsForever() {
        assertEquals(false, ProjectRuntime.shouldStopAnimation(true, 1, 1))
        assertEquals(true, ProjectRuntime.shouldStopAnimation(true, 1, 2))
        assertEquals(false, ProjectRuntime.shouldStopAnimation(true, 0, 100))
        assertEquals(true, ProjectRuntime.shouldStopAnimation(false, 0, 0))
    }

    @Test
    fun recognizesOnlyUsableKeyframeTracksForWallpaperRefresh() {
        assertEquals(true, ProjectRuntime.hasKeyframeTracks(listOf(AnimationKeyframe(0L, "x", 10f))))
        assertEquals(false, ProjectRuntime.hasKeyframeTracks(listOf(
            AnimationKeyframe(-1L, "x", 10f),
            AnimationKeyframe(10L, "", 20f),
            AnimationKeyframe(20L, "y", Float.NaN)
        )))
    }

    @Test
    fun interpolatesKeyframesWithEasing() {
        val frames = listOf(
            AnimationKeyframe(0L, "alpha", 0f, "LINEAR"),
            AnimationKeyframe(1000L, "alpha", 1f, "EASE_IN")
        )
        assertEquals(0.25f, ProjectRuntime.keyframeValue(frames, "alpha", 500L)!!, 0.0001f)
    }

    @Test
    fun ignoresInvalidAndDuplicateKeyframeTimesSafely() {
        val frames = listOf(
            AnimationKeyframe(0L, "x", 10f),
            AnimationKeyframe(100L, "x", 20f),
            AnimationKeyframe(100L, "x", 30f),
            AnimationKeyframe(-1L, "x", 999f)
        )
        assertEquals(20f, ProjectRuntime.keyframeValue(frames, "x", 100L)!!, 0.0001f)
        assertNull(ProjectRuntime.keyframeValue(emptyList(), "x", 10L))
    }

    @Test
    fun evaluatesComparisonsAndBooleanOperatorsWithPrecedence() {
        val values = mapOf("battery" to 75.0, "charging" to 1.0, "temperature" to 24.0)
        assertEquals(true, ProjectRuntime.evaluateCondition("battery >= 70", values))
        assertEquals(false, ProjectRuntime.evaluateCondition("battery < 20", values))
        assertEquals(true, ProjectRuntime.evaluateCondition("battery > 70 AND charging == 1", values))
        assertEquals(true, ProjectRuntime.evaluateCondition("battery < 20 OR temperature == 24", values))
        assertEquals(false, ProjectRuntime.evaluateCondition("NOT (battery >= 70)", values))
        assertEquals(true, ProjectRuntime.evaluateCondition("(battery > 80 OR charging == 1) AND temperature < 30", values))
    }

    @Test
    fun evaluatesConditionalFormulaOnlyForSelectedBranch() {
        val values = mapOf("battery" to 82.0)
        assertEquals(100.0, ProjectRuntime.evaluateConditional("battery >= 80", "100", "battery", values)!!, 0.0001)
        assertEquals(35.0, ProjectRuntime.evaluateConditional("battery < 80", "100", "battery - 47", values)!!, 0.0001)
        assertNull(ProjectRuntime.evaluateConditional("battery >", "100", "0", values))
        assertNull(ProjectRuntime.evaluateConditional("battery >= 80", "1 / 0", "0", values))
    }

    @Test
    fun visibilityFormulaSupportsDynamicConditionsAndDefaultsVisible() {
        val globals = mapOf("battery" to 65.0, "charging" to 1.0)
        assertEquals(true, ProjectRuntime.isVisible("", globals))
        assertEquals(true, ProjectRuntime.isVisible("battery > 20 AND charging == 1", globals))
        assertEquals(false, ProjectRuntime.isVisible("battery < 20", globals))
    }

    @Test
    fun invalidVisibilityFormulaFailsOpenInsteadOfHidingContent() {
        val globals = mapOf("battery" to 65.0)
        assertEquals(true, ProjectRuntime.isVisible("battery >", globals))
        assertEquals(true, ProjectRuntime.isVisible("missingValue == 1", globals))
    }

    @Test
    fun resolvesFormulaTextAndTemplateTokens() {
        val globals = mapOf("battery" to 65.0, "hour" to 9.0)
        assertEquals("75", ProjectRuntime.resolveDynamicText("Battery", "battery + 10", globals))
        assertEquals("Battery 65% at 9", ProjectRuntime.resolveDynamicText("Battery \${battery}% at \${hour}", "", globals))
        assertEquals("Next: 70", ProjectRuntime.resolveDynamicText("Next: {{battery + 5}}", "", globals))
        assertEquals("Battery {{missing}}", ProjectRuntime.resolveDynamicText("Battery {{missing}}", "", globals))
    }

    @Test
    fun evaluatesOrderedColorRulesAndDefaultFallback() {
        val globals = mapOf("battery" to 15.0, "charging" to 1.0)
        assertEquals("#FFFF0000", ProjectRuntime.evaluateColorRules("battery < 20 => #FFFF0000; default => #FF00FF00", globals))
        assertEquals("#FF00FF00", ProjectRuntime.evaluateColorRules("battery < 10 => #FFFF0000; default => #FF00FF00", globals))
        assertEquals(null, ProjectRuntime.evaluateColorRules("battery < 10 => red", globals))
        assertEquals(null, ProjectRuntime.evaluateColorRules("", globals))
    }

    @Test
    fun resolvesFormulaDrivenGlobalValuesForPreview() {
        val globals = mapOf("battery" to ("65" to ""), "remaining" to ("0" to "100 - battery"))
        val resolved = ProjectRuntime.resolveGlobals(globals)
        assertEquals(65.0, resolved["battery"]!!, 0.0001)
        assertEquals(35.0, resolved["remaining"]!!, 0.0001)
    }
    @Test
    fun gifPlaybackSpeedIsPersistedInLayerModel() {
        val layer = LayerModel(id = "gif-speed", name = "GIF", type = LayerType.GIF, gifPlaybackSpeed = 2.25f)
        assertEquals(2.25f, layer.gifPlaybackSpeed)
    }

    @Test
    fun gifPlaybackTimingHonorsSpeedAndBounds() {
        assertEquals(2000L, ProjectRuntime.gifFrameTimeMs(1000L, 2f))
        assertEquals(500L, ProjectRuntime.gifFrameTimeMs(1000L, 0.5f))
        assertEquals(250L, ProjectRuntime.gifFrameTimeMs(1000L, 0.1f))
        assertEquals(3000L, ProjectRuntime.gifFrameTimeMs(1000L, 5f))
        assertEquals(0L, ProjectRuntime.gifFrameTimeMs(-100L, 1f))
    }

    @Test
    fun rejectsMalformedBooleanExpressions() {
        val values = mapOf("battery" to 50.0)
        assertNull(ProjectRuntime.evaluateCondition("battery > ", values))
        assertNull(ProjectRuntime.evaluateCondition("battery > 10 AND", values))
        assertNull(ProjectRuntime.evaluateCondition("unknown == 1", values))
        assertNull(ProjectRuntime.evaluateCondition("(battery > 10", values))
    }
}
