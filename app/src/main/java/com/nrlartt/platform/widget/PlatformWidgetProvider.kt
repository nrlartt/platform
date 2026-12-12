package com.nrlartt.platform.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.nrlartt.platform.MainActivity
import com.nrlartt.platform.R
import com.nrlartt.platform.city.PlatformCredit
import com.nrlartt.platform.data.CityBuilding
import com.nrlartt.platform.data.CityRefreshWorker
import com.nrlartt.platform.data.CitySnapshot
import com.nrlartt.platform.data.CityStore
import com.nrlartt.platform.data.MarketSource
import com.nrlartt.platform.data.solanaAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

class PlatformWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val response = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val store = CityStore.get(app)
                val snapshot = withTimeoutOrNull(2_000L) { store.cachedSnapshot() }
                manager.updateAppWidget(widgetIds, views(app, snapshot))
                if (snapshot == null) {
                    val request = OneTimeWorkRequestBuilder<CityRefreshWorker>()
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .build()
                    WorkManager.getInstance(app).enqueueUniqueWork(INITIAL_REFRESH, ExistingWorkPolicy.KEEP, request)
                }
            } catch (failure: RuntimeException) {
                Log.w(TAG, "Cannot update the market widget", failure)
            } finally {
                response.finish()
            }
        }
    }

    override fun onDisabled(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(INITIAL_REFRESH)
    }

    companion object {
        const val ACTION_OPEN_RADAR = "com.nrlartt.platform.action.OPEN_RADAR"
        private const val TAG = "PlatformWidget"
        private const val INITIAL_REFRESH = "platform-widget-first-snapshot"
        private val gain = 0xff7adbbc.toInt()
        private val loss = 0xffffa99f.toInt()
        private val neutral = 0xffc1b9d6.toInt()
        private val volumeComparator = compareByDescending<CityBuilding> { it.volume24h ?: -1.0 }.thenBy { it.pool }

        /** Launcher's confirmation dialog for adding the native widget. */
        fun requestPin(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, PlatformWidgetProvider::class.java)
            return runCatching {
                manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(component, null, null)
            }.getOrDefault(false)
        }

        /** Paint the same snapshot that CityStore published to City, Radar, and the wallpaper. */
        internal fun publish(context: Context, snapshot: CitySnapshot) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, PlatformWidgetProvider::class.java))
                if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, snapshot))
            }.onFailure { Log.w(TAG, "Cannot publish city data to the market widget", it) }
        }

        private fun views(context: Context, snapshot: CitySnapshot?): RemoteViews {
            val pools = snapshot?.buildings.orEmpty()
            val observedPools = pools.filter { it.priceChange24h?.isFinite() == true }
            val leadingPool = pools.asSequence()
                .filter { (it.volume24h ?: 0.0) > 0.0 && solanaAddress.matches(it.token) && solanaAddress.matches(it.pool) }
                .minWithOrNull(volumeComparator)
            val radar = activity(
                context, requestCode = 1,
                Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_RADAR).openAppTask(),
            )
            val token = leadingPool?.let { pool ->
                val uri = Uri.Builder().scheme("platform").authority("token")
                    .appendPath(pool.token).appendQueryParameter("pool", pool.pool).build()
                activity(context, requestCode = 2, Intent(Intent.ACTION_VIEW, uri, context, MainActivity::class.java).openAppTask())
            } ?: radar
            val source = creditSource(snapshot?.marketSource, observedPools, leadingPool)
                ?: snapshot?.marketSource ?: MarketSource.CoinGecko
            return RemoteViews(context.packageName, R.layout.platform_widget).apply {
                setOnClickPendingIntent(R.id.platform_widget_radar, radar)
                setOnClickPendingIntent(R.id.platform_widget_pool, token)
                setCredits(context, source)
                val rising = observedPools.count { (it.priceChange24h ?: 0.0) > 0.0 }
                val falling = observedPools.count { (it.priceChange24h ?: 0.0) < 0.0 }
                setTextViewText(R.id.platform_widget_rising, context.getString(R.string.platform_widget_rising, rising))
                setTextViewText(R.id.platform_widget_falling, context.getString(R.string.platform_widget_falling, falling))
                val movers = rising + falling
                setViewVisibility(R.id.platform_widget_balance, if (movers > 0) View.VISIBLE else View.GONE)
                if (movers > 0) setProgressBar(R.id.platform_widget_balance, movers, rising, false)
                setContentDescription(R.id.platform_widget_breadth, context.getString(R.string.platform_widget_breadth_description, rising, falling))
                setViewVisibility(R.id.platform_widget_breadth, if (observedPools.isEmpty()) View.GONE else View.VISIBLE)

                val poolDetails = if (leadingPool == null) View.GONE else View.VISIBLE
                setViewVisibility(R.id.platform_widget_pool_label, poolDetails)
                setViewVisibility(R.id.platform_widget_change, poolDetails)
                if (leadingPool == null) {
                    setTextViewText(R.id.platform_widget_symbol, context.getString(R.string.platform_widget_no_pool))
                } else {
                    val change = leadingPool.priceChange24h
                    setTextViewText(R.id.platform_widget_symbol, leadingPool.symbol)
                    setTextViewText(
                        R.id.platform_widget_change,
                        change?.let { String.format(Locale.getDefault(), "%+.2f%%", it) } ?: context.getString(R.string.platform_widget_empty),
                    )
                    setTextColor(R.id.platform_widget_change, marketColor(change))
                }
            }
        }

        internal fun creditSource(
            snapshotSource: MarketSource?, observedPools: List<CityBuilding>, leadingPool: CityBuilding?,
        ): MarketSource? = MarketSource.combine(buildList {
            addAll(observedPools.map { it.marketSource ?: snapshotSource })
            if (leadingPool != null) add(leadingPool.marketSource ?: snapshotSource)
        })

        private fun RemoteViews.setCredits(context: Context, source: MarketSource) {
            val mixed = source == MarketSource.Mixed
            val symbol = if (source == MarketSource.CoinGecko) PlatformCredit.coinGeckoSymbol(context.assets) else null
            setViewVisibility(R.id.platform_widget_credit_icon, if (symbol != null) View.VISIBLE else View.GONE)
            if (symbol != null) setImageViewBitmap(R.id.platform_widget_credit_icon, symbol)
            setViewVisibility(R.id.platform_widget_credit_separator, if (mixed) View.VISIBLE else View.GONE)
            setCredit(context, R.id.platform_widget_credit_coin, MarketSource.CoinGecko, source, requestCode = 3,
                R.string.platform_widget_credit_coin)
            setCredit(context, R.id.platform_widget_credit_gt, MarketSource.GeckoTerminal, source, requestCode = 4,
                if (mixed) R.string.platform_widget_credit_gt_short else R.string.platform_widget_credit_gt)
        }

        private fun RemoteViews.setCredit(
            context: Context, view: Int, provider: MarketSource, source: MarketSource, requestCode: Int, label: Int,
        ) {
            val visible = source == provider || source == MarketSource.Mixed
            setViewVisibility(view, if (visible) View.VISIBLE else View.GONE)
            if (!visible) return
            setTextViewText(view, context.getString(label))
            val link = activity(context, requestCode, Intent(Intent.ACTION_VIEW, Uri.parse(provider.url)))
            setOnClickPendingIntent(view, link)
            if (provider == MarketSource.CoinGecko) setOnClickPendingIntent(R.id.platform_widget_credit_icon, link)
        }

        private fun marketColor(change: Double?) = when {
            change == null || change == 0.0 -> neutral
            change > 0.0 -> gain
            else -> loss
        }

        private fun activity(context: Context, requestCode: Int, intent: Intent): PendingIntent =
            PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun Intent.openAppTask(): Intent = addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
