package com.nrlartt.platform.data

import com.nrlartt.platform.city.CityScene
import com.nrlartt.platform.city.SceneInput
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class PortfolioTest {
    private val mint = "A".repeat(32)
    private val other = "B".repeat(32)

    private fun quote(
        token: String, price: Double, depth: Double = 100.0, change: Double = 5.0,
    ) = CityBuilding(
        id = token, pool = token + depth, token = token, symbol = "TEST", name = "Test",
        volume24h = depth, liquidityUsd = depth, priceChange24h = change,
        buys1h = null, sells1h = null, gtScore = null, mintAuthority = null, freezeAuthority = null,
        isNew = true, ageHours = 1.0, priceUsd = price, marketSource = MarketSource.CoinGecko,
    )

    @Test fun mergesNativeAndWrappedSolAndHandlesUnsignedAmounts() {
        val amounts = mutableMapOf<String, BigDecimal>()
        addHolding(amounts, SOL_MINT, "1000000000", 9)
        addHolding(amounts, SOL_MINT, "250000000", 9)
        addHolding(amounts, mint, "18446744073709551615", 6)
        addHolding(amounts, mint, "-1", 0)
        addHolding(amounts, other, "0", 6)
        addHolding(amounts, other, "20", -1)
        assertEquals(2, amounts.size)
        assertEquals(BigDecimal("1.250000000"), amounts[SOL_MINT])
        assertEquals(BigDecimal("18446744073709.551615"), amounts[mint])
    }

    @Test fun matchesByMintAndUsesOneLiquidQuotePerPosition() {
        val amounts = mapOf(mint to BigDecimal("3"), other to BigDecimal("2"))
        val pools = listOf(quote(mint, 1000.0, 1.0), quote(mint, 2.0), quote(other, 1.0), quote(SOL_MINT, 90.0))
        val result = portfolioTowers(amounts, pools)
        assertEquals(2, result.size)
        assertEquals(.75f, result.first().share, .0001f)
        assertEquals(.25f, result.last().share, .0001f)
        assertEquals(mint, result.first().pool.token)
        assertTrue(portfolioTowers(emptyMap(), pools).isEmpty())
        assertTrue(portfolioTowers(amounts, listOf(quote(mint, Double.NaN), quote(other, 0.0))).isEmpty())
    }

    @Test fun usesPriceDirectionAndShareWithoutMarketActivityOrWatchlistLeakage() {
        val first = quote(mint, 3.0)
        val second = quote(other, 1.0, depth = 99999.0, change = -5.0)
        val publicPool = quote(SOL_MINT, 20.0)
        val snapshot = CitySnapshot("", CitySky(null, "neutral"), listOf(publicPool))
        val scene = SceneInput(snapshot, setOf(SOL_MINT), listOf(publicPool))
        val weights = portfolioTowers(mapOf(mint to BigDecimal.ONE, other to BigDecimal.ONE), listOf(first, second))
        val model = CityScene.build(scene.copy(portfolio = weights))
        assertEquals(listOf(mint, other), model.picks.map { it.token })
        assertTrue(model.picks.first().height > model.picks.last().height)
        assertTrue(model.buildings[9] > model.buildings[8])
        assertTrue(model.buildings.all(Float::isFinite))
        val down = CityScene.build(scene.copy(portfolio = listOf(weights.last())))
        assertTrue(down.buildings[8] > down.buildings[9])
        assertEquals(MarketSource.CoinGecko, model.credit)
        assertTrue(model.activity.isEmpty())
        assertEquals(SOL_MINT, CityScene.build(scene).picks.single().token)
    }

    @Test fun portfolioUsesOnlyAvailableLotsAndKeepsUnshownWeightInTotal() {
        val pools = (0 until 50).map { quote("test$it", 1.0) }
        val towers = portfolioTowers(pools.associate { it.token to BigDecimal.ONE }, pools)
        assertEquals(36, towers.size)
        assertEquals(.02f, towers.first().share, .0001f)
        assertEquals(36, CityScene.build(SceneInput(portfolio = towers)).picks.size)
    }

    @Test fun wallpaperRequiresOptInAndDisconnectClearsBothViews() = runBlocking {
        val position = PortfolioTower(quote(mint, 1.0), 1f)
        val session = PortfolioSession({ listOf(position) }, { 0L })
        val job = launch { session.refreshWhileVisible() }
        session.select("fixture")
        withTimeout(3000) { session.state.first { it.towers.isNotEmpty() } }
        assertTrue(session.state.value.wallpaper.isEmpty())
        session.useWallpaper(true)
        assertSame(position, session.state.value.wallpaper.single())
        session.select(null)
        assertEquals(PortfolioState(), session.state.value)
        job.cancelAndJoin()
    }

    @Test fun lateReadCannotRestoreAnOldAccount() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val session = PortfolioSession({ owner ->
            if (owner == "previous") {
                started.complete(Unit)
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    kotlinx.coroutines.delay(20)
                }
                listOf(PortfolioTower(quote(mint, 1.0), 1f))
            } else error("Unavailable")
        }, { 0L })
        val job = launch { session.refreshWhileVisible() }
        session.select("previous")
        withTimeout(3000) { started.await() }
        session.select("next")
        withTimeout(3000) { session.state.first { it.failed } }
        assertTrue(session.state.value.towers.isEmpty())
        assertTrue(session.state.value.wallpaper.isEmpty())
        job.cancelAndJoin()
    }

    @Test fun inactiveAndWallpaperOnlyObserversCannotStartAccountLookups() = runBlocking {
        var reads = 0
        val session = PortfolioSession({ reads++; emptyList() }, { 0L })
        val job = launch { session.refreshWhileVisible(wallpaperOnly = true) }
        session.select("fixture")
        session.useWallpaper(true)
        kotlinx.coroutines.delay(30)
        assertFalse(session.state.value.onWallpaper)
        assertEquals(0, reads)
        job.cancelAndJoin()
    }

    @Test fun recentResultsAreReusedAcrossWallpaperAndApp() = runBlocking {
        val position = PortfolioTower(quote(mint, 1.0), 1f)
        var reads = 0
        var now = 0L
        val session = PortfolioSession({ reads++; listOf(position) }, { now })
        session.select("fixture")
        val app = launch { session.refreshWhileVisible() }
        withTimeout(3000) { session.state.first { it.towers.isNotEmpty() } }
        app.cancelAndJoin()
        session.useWallpaper(true)
        val wallpaper = launch { session.refreshWhileVisible(wallpaperOnly = true) }
        kotlinx.coroutines.delay(30)
        assertEquals(1, reads)
        wallpaper.cancelAndJoin()
        now += 300001
        val next = launch { session.refreshWhileVisible(wallpaperOnly = true) }
        withTimeout(3000) { while (reads < 2) kotlinx.coroutines.yield() }
        next.cancelAndJoin()
        assertEquals(2, reads)
    }
}
