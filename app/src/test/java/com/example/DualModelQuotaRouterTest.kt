package com.example

import com.example.data.AiModelSlot
import com.example.data.DualModelQuotaRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DualModelQuotaRouterTest {

    @Test
    fun active2026ModelIdsUseSupportedFlashModelsOnly() {
        assertEquals(2, AiModelSlot.entries.size)
        assertEquals("gemini-3.8-flash", AiModelSlot.PRIMARY.modelId)
        assertEquals("gemini-3.5-flash-lite", AiModelSlot.LITE.modelId)
        AiModelSlot.entries.forEach { slot ->
            assertFalse(slot.modelId.contains("hydrogen"))
            assertFalse(slot.modelId.contains("gemini-2.0"))
            assertFalse(slot.modelId.contains("gemini-2.5"))
        }
    }

    @Test
    fun primaryPreferredFirstAndFailsOverToLiteOnRpmLimit() {
        var nowMs = 1_000_000L
        val router = DualModelQuotaRouter(
            clock = { nowMs },
            rpmCooldownMs = 60_000L,
            liteMinSpacingMs = 15_000L,
            liteMaxRequestsPerMinute = 3
        )

        // Initially Primary (Gemini 3.8 Flash) -> Lite (Gemini 3.5 Flash-Lite)
        val initialPlan = router.planCandidates()
        assertEquals(
            listOf(AiModelSlot.PRIMARY, AiModelSlot.LITE),
            initialPlan.candidates
        )
        assertTrue(router.tryAcquireSlot(AiModelSlot.PRIMARY))

        // Simulate Primary hitting 429/RPM limit -> fails over to Lite (Gemini 3.5 Flash-Lite)
        router.markRateLimited(AiModelSlot.PRIMARY)
        val failoverPlan = router.planCandidates()
        assertEquals(listOf(AiModelSlot.LITE), failoverPlan.candidates)
        assertTrue(router.tryAcquireSlot(AiModelSlot.LITE))

        // Minimal-RPM pacing protects Flash-Lite from rapid burst (< 15s spacing)
        nowMs += 3_000L
        val pacedPlan = router.planCandidates()
        assertTrue(pacedPlan.candidates.isEmpty())
        assertEquals(12, pacedPlan.retryAfterSeconds)
        assertFalse(router.tryAcquireSlot(AiModelSlot.LITE))

        // After 15s spacing passes, Flash-Lite allows next single call while Primary cools down
        nowMs += 13_000L
        val nextLitePlan = router.planCandidates()
        assertEquals(listOf(AiModelSlot.LITE), nextLitePlan.candidates)
        assertTrue(router.tryAcquireSlot(AiModelSlot.LITE))

        // Once 60s cooldown finishes, Primary immediately regains priority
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
    fun bothModelsRateLimitedReturnsPositiveWaitWithoutWastedCall() {
        val nowMs = 3_000_000L
        val router = DualModelQuotaRouter(clock = { nowMs }, rpmCooldownMs = 60_000L)

        router.markRateLimited(AiModelSlot.PRIMARY)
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
            listOf(AiModelSlot.PRIMARY, AiModelSlot.LITE),
            router.planCandidates().candidates
        )
        assertTrue(router.tryAcquireSlot(AiModelSlot.PRIMARY))

        // Transient error on Primary puts it on 45s cooldown -> switches to Lite
        router.markTransientFailure(AiModelSlot.PRIMARY)
        val switchedPlan = router.planCandidates()
        assertEquals(listOf(AiModelSlot.LITE), switchedPlan.candidates)

        // Lite succeeds -> stays healthy
        assertTrue(router.tryAcquireSlot(AiModelSlot.LITE))
        router.markSuccess(AiModelSlot.LITE)

        // Repeated transient failures double the cooldown window (45s * 2 = 90s)
        nowMs += 46_000L
        assertEquals(AiModelSlot.PRIMARY, router.planCandidates().candidates.first())
        router.markTransientFailure(AiModelSlot.PRIMARY)
        nowMs += 50_000L
        // Still cooling down at +50s because second consecutive failure triggered 90s backoff
        assertEquals(listOf(AiModelSlot.LITE), router.planCandidates().candidates)

        // After full 90s passes, Primary succeeds and clears failure escalation back to 0
        nowMs += 41_000L
        assertTrue(router.tryAcquireSlot(AiModelSlot.PRIMARY))
        router.markSuccess(AiModelSlot.PRIMARY)
        assertEquals(
            listOf(AiModelSlot.PRIMARY, AiModelSlot.LITE),
            router.planCandidates().candidates
        )
    }

    @Test
    fun algorithmicComplexityCanPreferLiteFirstWhileKeepingPrimaryBackup() {
        val nowMs = 5_000_000L
        val router = DualModelQuotaRouter(clock = { nowMs })

        val liteFirstPlan = router.planCandidates(preferLiteFirst = true)
        assertEquals(
            listOf(AiModelSlot.LITE, AiModelSlot.PRIMARY),
            liteFirstPlan.candidates
        )

        // If Lite hits rate limit, immediately fails back over to Primary (Gemini 3.8 Flash)
        router.markRateLimited(AiModelSlot.LITE)
        val backupPlan = router.planCandidates(preferLiteFirst = true)
        assertEquals(listOf(AiModelSlot.PRIMARY), backupPlan.candidates)
    }
}
