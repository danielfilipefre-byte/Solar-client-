package com.solarclient.launcher.core.profile

import com.solarclient.launcher.core.account.OfflineModePolicy
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import com.solarclient.launcher.core.version.RecommendedMobileRenderer
import com.solarclient.launcher.core.version.RequiredJavaRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeMemoryAndCatalogTest {

    @Test
    fun `Redmi Note 14 4G 8GB RAM keeps safe Java heap below LMK danger zone across all profiles`() {
        // Em aparelhos de 8 GB LPDDR4X, o kernel Android costuma reportar ~7500 a 7850 MB totais
        val redmi8GbTotalMb = 7680
        val availableMb = 4200

        val maxPerf = SafeMemoryCalculator.calculate(
            totalRamMb = redmi8GbTotalMb,
            availableRamMb = availableMb,
            profile = SolarPerformanceProfile.MAX_PERFORMANCE
        )
        val balanced = SafeMemoryCalculator.calculate(
            totalRamMb = redmi8GbTotalMb,
            availableRamMb = availableMb,
            profile = SolarPerformanceProfile.BALANCED
        )
        val quality = SafeMemoryCalculator.calculate(
            totalRamMb = redmi8GbTotalMb,
            availableRamMb = availableMb,
            profile = SolarPerformanceProfile.QUALITY
        )

        assertTrue(maxPerf.recommendedHeapMb in 2200..2600)
        assertTrue(balanced.recommendedHeapMb in 2600..3000)
        assertTrue(quality.recommendedHeapMb in 3000..3600)
        assertTrue(quality.recommendedHeapMb <= quality.maxSafeHeapMb)
        assertTrue(balanced.jvmFlagsPreview.any { it == "-XX:+UseG1GC" })
    }

    @Test
    fun `6GB RAM variant never exceeds safe ceiling`() {
        val redmi6GbTotalMb = 5750
        val availableMb = 2800

        val balanced = SafeMemoryCalculator.calculate(
            totalRamMb = redmi6GbTotalMb,
            availableRamMb = availableMb,
            profile = SolarPerformanceProfile.BALANCED
        )

        assertTrue(balanced.recommendedHeapMb in 1792..2240)
        assertTrue(balanced.recommendedHeapMb <= balanced.maxSafeHeapMb)
    }

    @Test
    fun `Minecraft 1_21_11 is primary priority and universal resolver maps 8, 17, 21 and 25`() {
        assertEquals("1.21.11", MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION)
        val firstFeatured = MinecraftCompatibilityCatalog.featuredVersions.first()
        assertEquals("1.21.11", firstFeatured.versionId)
        assertTrue(firstFeatured.isPrimaryTarget)
        assertEquals(RequiredJavaRuntime.JRE_21, firstFeatured.requiredJava)

        assertEquals(
            RequiredJavaRuntime.JRE_21 to RecommendedMobileRenderer.MOBILE_GLUES,
            MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion("1.21.11")
        )
        assertEquals(
            RequiredJavaRuntime.JRE_25 to RecommendedMobileRenderer.MOBILE_GLUES,
            MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion("26.3")
        )
        assertEquals(
            RequiredJavaRuntime.JRE_17 to RecommendedMobileRenderer.MOBILE_GLUES,
            MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion("1.20.1")
        )
        assertEquals(
            RequiredJavaRuntime.JRE_8 to RecommendedMobileRenderer.HOLY_GL4ES_OR_KRYPTON,
            MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion("1.8.9")
        )
    }

    @Test
    fun `Offline mode policy clearly states online-mode and skin limitations`() {
        val combinedLimitations = OfflineModePolicy.clearLimitationsPt.joinToString(" ")
        assertTrue(combinedLimitations.contains("online-mode"))
        assertTrue(combinedLimitations.contains("skin"))
        assertFalse(OfflineModePolicy.OFFLINE_UNLOCK_REQUIREMENT.isBlank())
    }
}
