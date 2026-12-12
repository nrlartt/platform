package com.nrlartt.platform.data

import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.math.BigDecimal
import java.math.MathContext

internal const val SOL_MINT = "So11111111111111111111111111111111111111112"
private const val USDC_MINT = "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"

// Only dimensionless weights and existing public pool data reach the renderer.
internal class PortfolioTower(val pool: CityBuilding, val share: Float)

internal data class PortfolioState(
    val enabled: Boolean = false,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val towers: List<PortfolioTower> = emptyList(),
    val onWallpaper: Boolean = false,
) {
    val wallpaper get() = if (onWallpaper) towers else emptyList()
}

internal fun portfolioTowers(
    amounts: Map<String, BigDecimal>,
    quotes: List<CityBuilding>,
): List<PortfolioTower> {
    val priced = quotes.asSequence()
        .filter { it.token in amounts && it.marketSource != null &&
            it.priceUsd?.let { price -> price.isFinite() && price > 0 } == true }
        .sortedWith(compareByDescending<CityBuilding> { it.liquidityUsd ?: 0.0 }.thenBy { it.pool })
        .distinctBy { it.token }
        .map { it to amounts.getValue(it.token).multiply(BigDecimal.valueOf(requireNotNull(it.priceUsd))) }
        .filter { it.second.signum() > 0 }
        .sortedByDescending { it.second }
        .toList()
    val total = priced.fold(BigDecimal.ZERO) { sum, entry -> sum + entry.second }
    return priced.take(36).map { (pool, value) ->
        PortfolioTower(pool, value.divide(total, MathContext.DECIMAL64).toFloat())
    }
}

internal fun addHolding(
    totals: MutableMap<String, BigDecimal>, mint: String, raw: String, decimals: Int,
) {
    if (!solanaAddress.matches(mint) || decimals !in 0..255 || raw.length !in 1..20) return
    val amount = raw.toULongOrNull() ?: return
    if (amount == 0uL) return
    val units = BigDecimal(amount.toString()).movePointLeft(decimals)
    totals[mint] = (totals[mint] ?: BigDecimal.ZERO) + units
}

internal object PortfolioReader {
    private fun rpc(method: String, params: JSONArray): Any {
        val payload = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params)
        val result = requestJson(SolanaMainnet.RPC, payload).body
        if (result.has("error")) throw IOException("Account lookup unavailable")
        return result.getJSONObject("result").get("value")
    }

    private fun holdings(owner: String): Map<String, BigDecimal> {
        require(solanaAddress.matches(owner))
        val totals = mutableMapOf<String, BigDecimal>()
        val options = JSONObject().put("commitment", "confirmed")
        val lamports = rpc("getBalance", JSONArray().put(owner).put(options)).toString()
        if (lamports.toULongOrNull() == null) throw IOException("Invalid balance response")
        addHolding(totals, SOL_MINT, lamports, 9)
        for (program in listOf(SeekerVerifier.SPL_TOKEN, SeekerVerifier.TOKEN_2022)) {
            val params = JSONArray().put(owner).put(JSONObject().put("programId", program))
                .put(options.put("encoding", "jsonParsed"))
            val rows = rpc("getTokenAccountsByOwner", params) as JSONArray
            for (i in 0 until rows.length()) {
                val account = rows.optJSONObject(i)?.optJSONObject("account") ?: continue
                if (account.optString("owner") != program) continue
                val info = account.optJSONObject("data")?.optJSONObject("parsed")?.optJSONObject("info") ?: continue
                if (info.optString("owner") != owner) continue
                val value = info.optJSONObject("tokenAmount") ?: continue
                addHolding(totals, info.optString("mint"), value.optString("amount"), value.optInt("decimals", -1))
            }
        }
        return totals
    }

    // Never use the owner's mints as an HTTP query. The same public feed and benchmarks
    // are requested for everyone, including when the wallet has no matching positions.
    private suspend fun quotes(store: CityStore): List<CityBuilding> = coroutineScope {
        store.refreshRadar()
        val catalog = store.radar.value
        val pools = catalog.pools + store.snapshot.value?.buildings.orEmpty() + store.districtBuildings.value
        val extra = listOf(SOL_MINT, USDC_MINT, SeekerVerifier.SKR_MINT)
            .filterNot { mint -> pools.any { it.token == mint && (it.priceUsd ?: 0.0) > 0.0 } }
            .map { mint ->
                async {
                    try {
                        store.token(mint).token
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        (pools + extra).also { if (it.isEmpty()) throw IOException("No quotes") }
    }

    suspend fun read(store: CityStore, owner: String): List<PortfolioTower> = withContext(Dispatchers.IO) {
        val prices = async { quotes(store) }
        portfolioTowers(holdings(owner), prices.await())
    }
}

// Session-only. Changing accounts or view invalidates even an in-flight RPC response.
internal class PortfolioSession(
    private val read: suspend (String) -> List<PortfolioTower>,
    private val now: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private class Selection(val owner: String) {
        var nextRead = 0L
    }

    private val selection = MutableStateFlow<Selection?>(null)
    private val mutableState = MutableStateFlow(PortfolioState())
    val state = mutableState.asStateFlow()
    private val mutex = Mutex()

    @Synchronized fun select(owner: String?) {
        mutableState.value = PortfolioState(enabled = owner != null, loading = owner != null)
        selection.value = owner?.let(::Selection)
    }

    @Synchronized fun useWallpaper(enabled: Boolean) {
        val current = mutableState.value
        mutableState.value = current.copy(onWallpaper = enabled && current.towers.isNotEmpty())
    }

    suspend fun refreshWhileVisible(wallpaperOnly: Boolean = false) {
        selection.collectLatest { active ->
            if (active == null) return@collectLatest
            while (true) {
                val wait = mutex.withLock {
                    if (active !== selection.value) return@withLock 1_000L
                    if (wallpaperOnly && !state.value.onWallpaper) return@withLock 30_000L
                    if (now() >= active.nextRead) {
                        val result = try {
                            read(active.owner)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            null
                        }
                        synchronized(this@PortfolioSession) {
                            if (selection.value === active) {
                                active.nextRead = now() + if (result == null) 60_000L else 300_000L
                                mutableState.value = PortfolioState(
                                    enabled = true, failed = result == null, towers = result.orEmpty(),
                                    onWallpaper = !result.isNullOrEmpty() && state.value.onWallpaper,
                                )
                            }
                        }
                    }
                    (active.nextRead - now()).coerceAtLeast(1_000L)
                }
                delay(wait)
            }
        }
    }
}
