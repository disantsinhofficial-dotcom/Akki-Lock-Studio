package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressLayerStyleTest {
    @Test fun fractionClampsBelowAndAboveRange() {
        assertEquals(0f, ProgressLayerStyle.fraction(-5f, 100f), 0f)
        assertEquals(1f, ProgressLayerStyle.fraction(120f, 100f), 0f)
    }

    @Test fun fractionSupportsArbitraryMaximum() {
        assertEquals(0.25f, ProgressLayerStyle.fraction(25f, 100f), 0.0001f)
        assertEquals(0.75f, ProgressLayerStyle.fraction(15f, 20f), 0.0001f)
    }

    @Test fun invalidMaximumAndNonFiniteValuesAreSafe() {
        assertEquals(0f, ProgressLayerStyle.fraction(10f, 0f), 0f)
        assertEquals(0f, ProgressLayerStyle.fraction(Float.NaN, 100f), 0f)
        assertEquals(0f, ProgressLayerStyle.fraction(10f, Float.NaN), 0f)
    }

    @Test fun liveBatterySourceUsesCurrentPercentageAndFallsBackSafely() {
        assertEquals(73f, ProgressLayerStyle.resolveValue("BATTERY", 20f, 73, 100f), 0f)
        assertEquals(20f, ProgressLayerStyle.resolveValue("BATTERY", 20f, null, 100f), 0f)
        assertEquals(20f, ProgressLayerStyle.resolveValue("MANUAL", 20f, 99, 100f), 0f)
        assertEquals(1f, ProgressLayerStyle.resolveValue("BATTERY", 20f, 73, 1f), 0f)
    }

    @Test fun liveStorageAndMemorySourcesResolveAndFallbackSafely() {
        assertEquals(64f, ProgressLayerStyle.resolveValue("STORAGE", 10f, null, 100f, 64, null), 0f)
        assertEquals(82f, ProgressLayerStyle.resolveValue("MEMORY", 10f, null, 100f, null, 82), 0f)
        assertEquals(10f, ProgressLayerStyle.resolveValue("STORAGE", 10f, null, 100f, null, null), 0f)
        assertEquals(10f, ProgressLayerStyle.resolveValue("MEMORY", 10f, null, 100f, null, null), 0f)
    }

    @Test fun displayLabelSupportsPercentAndValueModes() {
        assertEquals("50%", ProgressLayerStyle.displayLabel(25f, 50f))
        assertEquals("25", ProgressLayerStyle.displayLabel(25f, 50f, mode = "VALUE"))
    }

    @Test fun displayLabelAppliesPrefixSuffixAndPrecision() {
        assertEquals("Used: 12.35 GB", ProgressLayerStyle.displayLabel(
            12.345f, 100f, mode = "VALUE", prefix = "Used: ", suffix = " GB", precision = 2
        ))
        assertEquals("Battery 73%", ProgressLayerStyle.displayLabel(
            73f, 100f, prefix = "Battery ", suffix = "%"
        ))
    }

    @Test fun displayLabelClampsPrecisionAndUnsafeValues() {
        assertEquals("0.000", ProgressLayerStyle.displayLabel(
            Float.NaN, 100f, mode = "VALUE", precision = 9
        ))
        assertEquals("100.0", ProgressLayerStyle.displayLabel(
            150f, 100f, mode = "VALUE", precision = 1
        ))
        assertEquals("0%", ProgressLayerStyle.displayLabel(50f, 0f))
    }

    @Test fun labelAndBoundedValueUseSameClampedFraction() {
        assertEquals("50%", ProgressLayerStyle.percentageLabel(5f, 10f))
        assertEquals(10f, ProgressLayerStyle.boundedValue(50f, 10f), 0f)
    }
}
