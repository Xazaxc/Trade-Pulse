package com.example

import com.example.data.PortfolioRepository
import com.example.data.WatchlistItem
import com.example.data.local.LocalPortfolioDao
import com.example.data.local.LocalPortfolioHoldingEntity
import com.example.data.local.LocalWatchlistEntity
import com.example.ui.components.moveWatchlistItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchlistReorderPersistenceTest {

    private class FakeLocalPortfolioDao : LocalPortfolioDao {
        private val watchlistFlow = MutableStateFlow<List<LocalWatchlistEntity>>(emptyList())

        override fun observeHoldingsForUser(userId: String): Flow<List<LocalPortfolioHoldingEntity>> =
            MutableStateFlow(emptyList())

        override suspend fun getHoldingsForUser(userId: String): List<LocalPortfolioHoldingEntity> =
            emptyList()

        override suspend fun upsertHolding(holding: LocalPortfolioHoldingEntity) {}
        override suspend fun upsertAllHoldings(holdings: List<LocalPortfolioHoldingEntity>) {}
        override suspend fun getHoldingById(holdingId: String): LocalPortfolioHoldingEntity? = null
        override suspend fun updateHoldingFields(
            holdingId: String,
            quantity: Double,
            averagePrice: Double,
            notes: String?,
            updatedAtMillis: Long
        ) {}
        override suspend fun deleteHoldingById(holdingId: String) {}
        override suspend fun clearHoldingsForUser(userId: String) {}

        override fun observeWatchlist(): Flow<List<LocalWatchlistEntity>> =
            watchlistFlow.map { list -> list.sortedByDescending { it.updatedAtMillis } }

        override suspend fun upsertWatchlistItem(item: LocalWatchlistEntity) {
            val current = watchlistFlow.value.filterNot { it.tvSymbol == item.tvSymbol }
            watchlistFlow.value = current + item
        }

        override suspend fun upsertAllWatchlistItems(items: List<LocalWatchlistEntity>) {
            val byKey = watchlistFlow.value.associateBy { it.tvSymbol }.toMutableMap()
            items.forEach { byKey[it.tvSymbol] = it }
            watchlistFlow.value = byKey.values.toList()
        }

        override suspend fun getAllWatchlist(): List<LocalWatchlistEntity> =
            watchlistFlow.value.sortedByDescending { it.updatedAtMillis }

        override suspend fun deleteWatchlistByTvSymbol(tvSymbol: String) {
            watchlistFlow.value = watchlistFlow.value.filterNot { it.tvSymbol == tvSymbol }
        }

        override suspend fun clearWatchlist() {
            watchlistFlow.value = emptyList()
        }
    }

    private fun sampleWatchlist(): List<WatchlistItem> = listOf(
        WatchlistItem(id = "NASDAQ:NVDA", symbol = "NVDA", tvSymbol = "NASDAQ:NVDA", dataSymbol = "NVDA", displayName = "NVIDIA", exchange = "NASDAQ"),
        WatchlistItem(id = "BINANCE:BTCUSDT", symbol = "BTC", tvSymbol = "BINANCE:BTCUSDT", dataSymbol = "BTC-USD", displayName = "Bitcoin", exchange = "BINANCE"),
        WatchlistItem(id = "OANDA:XAUUSD", symbol = "XAUUSD", tvSymbol = "OANDA:XAUUSD", dataSymbol = "GC=F", displayName = "Gold", exchange = "OANDA"),
        WatchlistItem(id = "IDX:BBCA", symbol = "BBCA", tvSymbol = "IDX:BBCA", dataSymbol = "BBCA.JK", displayName = "Bank Central Asia", exchange = "IDX")
    )

    @Test
    fun moveWatchlistItem_reordersAndHandlesBoundsSafely() {
        val initial = sampleWatchlist()

        val movedDown = moveWatchlistItem(initial, 0, 2)
        assertEquals(listOf("BTC", "XAUUSD", "NVDA", "BBCA"), movedDown.map { it.symbol })

        val movedUp = moveWatchlistItem(movedDown, 3, 0)
        assertEquals(listOf("BBCA", "BTC", "XAUUSD", "NVDA"), movedUp.map { it.symbol })

        val outOfBounds = moveWatchlistItem(initial, -1, 10)
        assertEquals(initial, outOfBounds)
    }

    @Test
    fun repositoryReorderWatchlist_persistsExactPriorityOrderDescendingByTimestamp() = runBlocking {
        val dao = FakeLocalPortfolioDao()
        val repo = PortfolioRepository(dao)

        val prioritized = moveWatchlistItem(sampleWatchlist(), 3, 0)
        val result = repo.reorderWatchlist(prioritized)
        assertTrue(result.isSuccess)

        val observed = repo.observeWatchlist().first()
        assertEquals(listOf("BBCA", "NVDA", "BTC", "XAUUSD"), observed.map { it.symbol })
    }
}
