package com.nrlartt.platform.data

import android.content.Context
import android.content.SharedPreferences
import java.io.File

internal object SolanaMainnet {
    const val CHAIN = "solana:mainnet"
    const val RPC = "https://api.mainnet-beta.solana.com"
    const val AUTHORIZATION = "platform-mwa-$CHAIN"
    private const val MIGRATED = "mainnetOnly"

    fun migrate(context: Context, preferences: SharedPreferences) {
        if (preferences.getBoolean(MIGRATED, false)) return
        val previous = preferences.getString("chain", null)
        // Older builds kept one MWA preferences file per chain, even after a network change.
        val directory = File(context.applicationInfo.dataDir, "shared_prefs")
        for (file in directory.list().orEmpty()) {
            if (!file.endsWith(".xml")) continue
            val name = file.removeSuffix(".xml")
            if (obsoleteCache(name, previous)) context.deleteSharedPreferences(name)
        }
        val editor = preferences.edit().remove("chain")
        for (key in obsoleteProofs(previous)) editor.remove(key)
        editor.putBoolean(MIGRATED, true).apply()
    }

    internal fun obsoleteCache(name: String, previous: String?): Boolean =
        name.startsWith("platform-mwa-solana:") && (previous != CHAIN || name != AUTHORIZATION)

    // No stored chain meant the old installation was using its default test network.
    internal fun obsoleteProofs(previous: String?): List<String> =
        if (previous == CHAIN) emptyList()
        else listOf("districtOwner", "districtSignature", "seekerWallet", "seekerSgt", "seekerSkr")
}
