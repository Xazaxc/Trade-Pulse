package com.example

import com.example.data.AiModelSlot
import com.example.data.DualModelQuotaRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DualModelQuotaRouterTest {

    @Test
    fun active2026ModelIdsExcludeDeprecatedGemini2Models() {
        assertEquals("gemini-4-hydrogen", AiModelSlot.PRIMARY.modelId)
        assertEquals("gemini-3.8-flash", AiModelSlot.FALLBACK.modelId)
        assertEquals("gemini-3.5-flash-lite", AiModelSlot.LITE.modelId)
        AiModelSlot.entries.forEach { slot ->
            assertFalse(slot.modelId.contains("gemini-2.0"))
            assertFalse(slot.modelId.contains("gemini-2.5"))
        }
    }

    @Test
    fun primaryPreferredFirstAndFailsOverToFallbackThenLiteOnRpmLimit() {
        var nowMs = 1_000_000L
        val router = DualModelQuotaRouter(
            clock = { nowMs },
            rpmCooldownMs = 60_000L,
            liteMinSpacingMs = 15_000L,
            liteMaxRequestsPerMinute = 3
        )

        // Initially Primary -> Fallback -> Lite so Flash-Lite consumes 0 RPM
        val initialPlan = router.planCandidates()
        assertEquals(
            listOf(AiModelSlot.PRIMARY, AiModelSlot.FALLBACK, AiModelSlot.LITE),
            initialPlan.candidates
        )
        assertTrue(router.tryAcquireSlot(AiModelSlot.PRIMARY))

        // Simulate Primary hitting 429/RPM limit -> fails over to Fallback (Gemini 3.8 Flash) then Lite
        router.markRateLimited(AiModelSlot.PRIMARY)
        val fallbackPlan = router.planCandidates()
        assertEquals(listOf(AiModelSlot.FALLBACK, AiModelSlot.LITE), fallbackPlan.candidates)
        assertTrue(router.tryAcquireSlot(AiModelSlot.FALLBACK))

        // Simulate Fallback also hitting 429/RPM limit -> fails over to Lite (Gemini 3.5 Flash-Lite)
        router.markRateLimited(AiModelSlot.FALLBACK)
        val failoverPlan = router.planCandidates()
        assertEquals(listOf(AiModelSlot.LITE), failoverPlan.candidates)
        assertTrue(router.tryAcquireSlot(AiModelSlot.LITE))

        // Minimal-RPM pacing protects Flash-Lite from rapid burst (< 15s spacing)
        nowMs += 3_000L
        val pacedPlan = router.planCandidates()
        assertTrue(pacedPlan.candidates.isEmpty())
        assertEquals(12, pacedPlan.retryAfterSeconds)
        assertFalse(router.tryAcquireSlot(AiModelSlot.LITE))

        // After 15s spacing passes, Flash-Lite allows next single call while Primary/Fallback cool down
        nowMs += 13_000L
        val nextLitePlan = router.planCandidates()
        assertEquals(listOf(AiModelSlot.LITE), nextLitePlan.candidates)
        assertTrue(router.tryAcquireSlot(AiModelSlot.LITE))

        // Once 60s cooldown finishes, Primary immediately regains priority (0 RPM on Flash-Lite)
        nowMs += 45_000L
        val recoveredPlan = router.planCandidates()
        assertEquals(AiModelSlot.PRIMARY, recoveredPlan.candidates.first())
    }

    @Test
    fun liteMinimalRpmSlidingCapBlocksExcessiveCallsInOneMinute() {
        var nowMs = 2_000_000L
        val router = DualModelQuotaRouter(
            clock = { nowMs },
            rpmCooldownMs = 60_000L,
            liteMinSpacingMs = 15_000L,
            liteMaxRequestsPerMinute = 3
        )

        router.markRateLimited(AiModelSlot.PRIMARY)
        router.markRateLimited(AiModelSlot.FALLBACK)

        // 3 calls spaced 16s apart succeed
        assertTrue(router.tryAcquireSlot(AiModelSlot.LITE))
        nowMs += 16_000L
        assertTrue(router.tryAcquireSlot(AiModelSlot.LITE))
        nowMs += 16_000L
        assertTrue(router.tryAcquireSlot(AiModelSlot.LITE))

        // 4th call within 60s window is blocked by minimal-RPM cap
        nowMs += 16_000L
        assertFalse(router.tryAcquireSlot(AiModelSlot.LITE))
        val blockedPlan = router.planCandidates()
        assertTrue(blockedPlan.candidates.isEmpty())
        assertTrue(blockedPlan.retryAfterSeconds in 1..15)
    }

    @Test
    fun allThreeModelsRateLimitedReturnsPositiveWaitWithoutWastedCall() {
        val nowMs = 3_000_000L
        val router = DualModelQuotaRouter(clock = { nowMs }, rpmCooldownMs = 60_000L)

        router.markRateLimited(AiModelSlot.PRIMARY)
        router.markRateLimited(AiModelSlot.FALLBACK)
        router.markRateLimited(AiModelSlot.LITE)

        val plan = router.planCandidates()
        assertTrue(plan.candidates.isEmpty())
        assertEquals(60, plan.retryAfterSeconds)
    }

    @Test
    fun transientFailureAutoSwitchesToHealthySiblingAndRecoversOnSuccess() {
        var nowMs = 4_000_000L
        val router = DualModelQuotaRouter(
            clock = { nowMs },
            transientCooldownMs = 45_000L,
            liteMinSpacingMs = 15_000L
        )

        assertEquals(
            listOf(AiModelSlot.PRIMARY, AiModelSlot.FALLBACK, AiModelSlot.LITE),
            router.planCandidates().candidates
        )
        assertTrue(router.tryAcquireSlot(AiModelSlot.PRIMARY))

        // Transient error on Primary puts it on 45s cooldown -> switches to Fallback then Lite
        router.markTransientFailure(AiModelSlot.PRIMARY)
        val switchedPlan = router.planCandidates()
        assertEquals(listOf(AiModelSlot.FALLBACK, AiModelSlot.LITE), switchedPlan.candidates)

        // Fallback succeeds -> stays healthy
        assertTrue(router.tryAcquireSlot(AiModelSlot.FALLBACK))
        router.markSuccess(AiModelSlot.FALLBACK)

        // Repeated transient failures double the cooldown window (45s * 2 = 90s)
        nowMs += 46_000L
        assertEquals(AiModelSlot.PRIMARY, router.planCandidates().candidates.first())
        router.markTransientFailure(AiModelSlot.PRIMARY)
        nowMs += 50_000L
        // Still cooling down at +50s because second consecutive failure triggered 90s backoff
        assertEquals(listOf(AiModelSlot.FALLBACK, AiModelSlot.LITE), router.planCandidates().candidates)

        // After full 90s passes, Primary succeeds and clears failure escalation back to 0
        nowMs += 41_000L
        assertTrue(router.tryAcquireSlot(AiModelSlot.PRIMARY))
        router.markSuccess(AiModelSlot.PRIMARY)
        assertEquals(
            listOf(AiModelSlot.PRIMARY, AiModelSlot.FALLBACK, AiModelSlot.LITE),
            router.planCandidates().candidates
        )
    }

    @Test
    fun algorithmicComplexityCanPreferLiteFirstWhileKeepingFallbackAndPrimaryBackup() {
        val nowMs = 5_000_000L
        val router = DualModelQuotaRouter(clock = { nowMs })

        val liteFirstPlan = router.planCandidates(preferLiteFirst = true)
        assertEquals(
            listOf(AiModelSlot.LITE, AiModelSlot.FALLBACK, AiModelSlot.PRIMARY),
            liteFirstPlan.candidates
        )

        // If Lite hits rate limit, immediately fails back over to Fallback then Primary
        router.markRateLimited(AiModelSlot.LITE)
        val backupPlan = router.planCandidates(preferLiteFirst = true)
        assertEquals(listOf(AiModelSlot.FALLBACK, AiModelSlot.PRIMARY), backupPlan.candidates)
    }
}
