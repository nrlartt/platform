package com.nrlartt.platform

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.funkatronics.encoders.Base58
import com.nrlartt.platform.data.CityStore
import com.nrlartt.platform.data.SolanaMainnet
import com.nrlartt.platform.data.SeekerAccess
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WalletUiState(
    val address: String? = null,
    val busy: Boolean = false,
    val seekerAccess: SeekerAccess? = null,
    val message: String? = null,
    val transaction: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val store = CityStore.get(application)
    val dialogs = SeekerConnectDialogState()
    private val mutableWallet = MutableStateFlow(WalletUiState())
    val wallet = mutableWallet.asStateFlow()
    private var seekerJob: Job? = null
    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("Platform", "https://platform-api-production-cffd3f9a.up.railway.app/", "icon.webp"),
            chain = SolanaMainnet.CHAIN,
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application, SolanaMainnet.AUTHORIZATION),
        dialogs,
    )

    init {
        viewModelScope.launch {
            val restoredAddress = seekerConnect.restore()?.accounts?.firstOrNull()?.address
            if (mutableWallet.value.address == null && !mutableWallet.value.busy) {
                if (restoredAddress == null) store.clearSeeker() else connected(restoredAddress)
            }
        }
    }

    fun connect(host: ComponentActivity) = host.lifecycleScope.launch {
        perform {
            val account = seekerConnect.connect(host).accounts.firstOrNull()
                ?: error("The wallet returned no account.")
            connected(account.address)
            "Wallet connected."
        }
    }

    fun disconnect() = viewModelScope.launch {
        perform {
            store.portfolio.select(null)
            seekerConnect.disconnect()
            seekerJob?.cancel()
            store.clearSeeker()
            mutableWallet.value = WalletUiState(busy = true)
            "Wallet disconnected."
        }
    }

    fun signDistrict(host: ComponentActivity) = host.lifecycleScope.launch {
        perform {
            val address = mutableWallet.value.address ?: error("Connect a wallet first.")
            val message = store.districtMessage(address)
            val signature = seekerConnect.transact(host) { authorization ->
                require(authorization.accounts.any { it.address == address }) { "The wallet account changed. Reconnect and try again." }
                signMessages(listOf(address), listOf(message.encodeToByteArray())).single()
            }
            check(store.saveDistrictSignature(address, message, Base58.encodeToString(signature))) {
                "The district changed while signing. Sign the updated district."
            }
            "District signed."
        }
    }

    fun sendMemo(host: ComponentActivity, token: String?) = host.lifecycleScope.launch {
        perform(memo = true) {
            val address = mutableWallet.value.address ?: error("Connect a wallet first.")
            val payload = MemoTransaction.build(address, token)
            val signature = seekerConnect.transact(host) { authorization ->
                require(authorization.accounts.any { it.address == address }) { "The wallet account changed. Reconnect and try again." }
                signAndSendTransactions(listOf(payload), null).single()
            }
            mutableWallet.update { it.copy(transaction = Base58.encodeToString(signature)) }
            "Memo submitted to Solana Mainnet."
        }
    }

    internal fun selectPortfolio(enabled: Boolean) {
        store.portfolio.select(mutableWallet.value.address.takeIf { enabled })
    }

    override fun onCleared() {
        store.portfolio.select(null)
    }

    fun checkSeeker() {
        mutableWallet.value.address?.let(::connected)
    }

    private fun connected(address: String) {
        if (address != mutableWallet.value.address) store.portfolio.select(null)
        seekerJob?.cancel()
        mutableWallet.update { it.copy(address = address, seekerAccess = null) }
        seekerJob = viewModelScope.launch {
            val access = store.verifySeeker(address)
            mutableWallet.update {
                if (it.address == address) it.copy(seekerAccess = access) else it
            }
        }
    }

    private suspend fun perform(memo: Boolean = false, action: suspend () -> String) {
        if (mutableWallet.value.busy) return
        mutableWallet.update { it.copy(busy = true, message = null) }
        try {
            val result = action()
            mutableWallet.update { it.copy(message = result) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: SeekerConnectException) {
            val message = when (failure.code) {
                SeekerConnectException.Code.NO_WALLET_FOUND -> "Install a Solana Mainnet wallet that supports Mobile Wallet Adapter."
                SeekerConnectException.Code.CANCELLED -> "Wallet request cancelled."
                SeekerConnectException.Code.REQUEST_DECLINED,
                SeekerConnectException.Code.AUTHORIZATION_DECLINED -> if (memo) {
                    "The wallet declined the memo. Check the reason shown in your wallet."
                } else "The wallet declined the request."
                SeekerConnectException.Code.ASSOCIATION_FAILED,
                SeekerConnectException.Code.SESSION_CLOSED -> "Wallet connection ended. Try again."
                SeekerConnectException.Code.WALLET_ERROR -> if (memo) {
                    "No memo submission was confirmed. Check the reason shown in your wallet."
                } else "The wallet could not complete the request."
            }
            mutableWallet.update { it.copy(message = message) }
        } catch (failure: Exception) {
            mutableWallet.update { it.copy(message = failure.message ?: "The wallet request could not be completed.") }
        } finally {
            mutableWallet.update { it.copy(busy = false) }
        }
    }
}
