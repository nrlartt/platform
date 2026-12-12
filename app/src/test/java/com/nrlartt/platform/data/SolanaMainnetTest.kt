package com.nrlartt.platform.data

import org.junit.Assert.*
import org.junit.Test

class SolanaMainnetTest {
    private val oldCache = "platform-mwa-solana:legacy"

    @Test fun mainnetKeepsTheExistingAuthorizationAndSignedDistrict() {
        assertEquals("solana:mainnet", SolanaMainnet.CHAIN)
        assertEquals("https://api.mainnet-beta.solana.com", SolanaMainnet.RPC)
        assertEquals("platform-mwa-solana:mainnet", SolanaMainnet.AUTHORIZATION)
        assertFalse(SolanaMainnet.obsoleteCache(SolanaMainnet.AUTHORIZATION, SolanaMainnet.CHAIN))
        assertTrue(SolanaMainnet.obsoleteCache(oldCache, SolanaMainnet.CHAIN))
        assertTrue(SolanaMainnet.obsoleteProofs(SolanaMainnet.CHAIN).isEmpty())
    }

    @Test fun previousDefaultAndOtherNetworksRequireFreshAuthorization() {
        for (previous in listOf(null, "solana:legacy", "")) {
            assertTrue(SolanaMainnet.obsoleteCache(oldCache, previous))
            assertTrue(SolanaMainnet.obsoleteCache(SolanaMainnet.AUTHORIZATION, previous))
            val removed = SolanaMainnet.obsoleteProofs(previous)
            assertTrue(removed.containsAll(listOf("districtSignature", "districtOwner", "seekerWallet", "seekerSgt", "seekerSkr")))
            assertFalse("districtTokens" in removed)
            assertFalse("theme" in removed)
        }
    }

    @Test fun unrelatedPreferencesAreNeverAuthorizationCaches() {
        for (name in listOf("platform", "platform-weather", "other-mwa-solana:legacy")) {
            assertFalse(SolanaMainnet.obsoleteCache(name, null))
            assertFalse(SolanaMainnet.obsoleteCache(name, SolanaMainnet.CHAIN))
        }
    }
}
