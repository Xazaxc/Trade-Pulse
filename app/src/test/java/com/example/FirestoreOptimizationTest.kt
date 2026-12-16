package com.example

import com.example.data.AssetCategory
import com.example.data.CloudBackupRepository
import com.example.data.FirestoreBatchWriter
import com.example.data.PortfolioRepository
import com.example.data.ResolvedAsset
import com.example.data.TradingFeaturesRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreOptimizationTest {

    @Test
    fun batchChunkSizesPartitionSafelyUnderFirestore500OpLimit() {
        assertEquals(emptyList<Int>(), FirestoreBatchWriter.computeBatchChunkSizes(0))
        assertEquals(listOf(12), FirestoreBatchWriter.computeBatchChunkSizes(12))
        assertEquals(listOf(450), FirestoreBatchWriter.computeBatchChunkSizes(450))
        assertEquals(listOf(450, 50), FirestoreBatchWriter.computeBatchChunkSizes(500))
        assertEquals(listOf(450, 450, 101), FirestoreBatchWriter.computeBatchChunkSizes(1001))
    }

    @Test
    fun cloudBackupDiffHelpersSkipUnchangedDocumentsAndDetectMutations() {
        assertFalse(
            CloudBackupRepository.hasHoldingChanged(
                quantity = 10.0,
                averagePrice = 142.5,
                notes = "Core AI",
                remoteQty = 10.0,
                remoteAvg = 142.5,
                remoteNotes = "Core AI"
            )
        )
        assertFalse(
            CloudBackupRepository.hasHoldingChanged(
                quantity = 10.0,
                averagePrice = 142.5,
                notes = "   ",
                remoteQty = 10.0,
                remoteAvg = 142.5,
                remoteNotes = null
            )
        )
        assertTrue(
            CloudBackupRepository.hasHoldingChanged(
                quantity = 12.0,
                averagePrice = 142.5,
                notes = "Core AI",
                remoteQty = 10.0,
                remoteAvg = 142.5,
                remoteNotes = "Core AI"
            )
        )
        assertTrue(
            CloudBackupRepository.hasHoldingChanged(
                quantity = 10.0,
                averagePrice = 142.5,
                notes = "Updated thesis",
                remoteQty = 10.0,
                remoteAvg = 142.5,
                remoteNotes = "Core AI"
            )
        )

        assertFalse(
            CloudBackupRepository.hasWatchlistChanged(
                displayName = "NVIDIA Corporation",
                sortOrder = 2,
                remoteDisplayName = "NVIDIA Corporation",
                remoteSortOrder = 2
            )
        )
        assertTrue(
            CloudBackupRepository.hasWatchlistChanged(
                displayName = "NVIDIA Corporation",
                sortOrder = 0,
                remoteDisplayName = "NVIDIA Corporation",
                remoteSortOrder = 2
            )
        )

        assertFalse(
            CloudBackupRepository.hasGoldHoldingChanged(
                providerId = "ANTAM_LM",
                label = "Antam 5g",
                grams = 5.0,
                avgBuyPricePerGramIdr = 2_100_000.0,
                notes = null,
                remoteProviderId = "ANTAM_LM",
                remoteLabel = "Antam 5g",
                remoteGrams = 5.0,
                remoteAvgBuy = 2_100_000.0,
                remoteNotes = ""
            )
        )
        assertTrue(
            CloudBackupRepository.hasGoldHoldingChanged(
                providerId = "GALERI_24",
                label = "Antam 5g",
                grams = 5.0,
                avgBuyPricePerGramIdr = 2_100_000.0,
                notes = null,
                remoteProviderId = "ANTAM_LM",
                remoteLabel = "Antam 5g",
                remoteGrams = 5.0,
                remoteAvgBuy = 2_100_000.0,
                remoteNotes = null
            )
        )
    }

    @Test
    fun watchlistPayloadSupportsOptionalSortOrderAndQueryLimitsStayWithinRulesCeilings() {
        val asset = ResolvedAsset(
            symbol = "NVDA",
            tvSymbol = "NASDAQ:NVDA",
            dataSymbol = "NVDA",
            displayName = "NVIDIA Corporation",
            exchange = "NASDAQ",
            category = AssetCategory.US_STOCK,
            benchmarkSymbol = "^GSPC"
        )
        val withoutOrder = PortfolioRepository.buildCreateWatchlistPayload("uid_1", asset)
        assertFalse(withoutOrder.containsKey("sortOrder"))

        val withOrder = PortfolioRepository.buildCreateWatchlistPayload("uid_1", asset, sortOrder = 3)
        assertEquals(3, withOrder["sortOrder"])

        // Verify all repository query limits remain strictly within firestore.rules isBoundedList ceilings
        assertTrue(PortfolioRepository.HOLDINGS_QUERY_LIMIT in 1L..250L)
        assertTrue(PortfolioRepository.WATCHLIST_QUERY_LIMIT in 1L..250L)
        assertTrue(CloudBackupRepository.COLLECTION_PAGE_SIZE in 1L..250L)
        assertTrue(CloudBackupRepository.PREDICTIONS_BACKUP_LIMIT in 1L..100L)
        assertTrue(TradingFeaturesRepository.ALERTS_QUERY_LIMIT in 1L..100L)
        assertTrue(TradingFeaturesRepository.DRAWINGS_QUERY_LIMIT in 1L..100L)
        assertTrue(TradingFeaturesRepository.JOURNAL_PAGE_SIZE in 1L..100L)
        assertTrue(TradingFeaturesRepository.PREDICTIONS_PAGE_SIZE in 1L..100L)
    }
}
