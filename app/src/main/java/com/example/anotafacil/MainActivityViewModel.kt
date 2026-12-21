package com.example.anotafacil

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.anotafacil.data.billing.BillingManager
import com.example.anotafacil.data.datastore.LastScreenDatastore
import com.example.anotafacil.data.sync.SyncManager
import com.example.anotafacil.domain.datastore.UserDataStore
import com.example.anotafacil.domain.response.BillingManagerResponse
import com.example.anotafacil.domain.response.SellerConnectionState
import com.example.anotafacil.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val lastScreenDatastore: LastScreenDatastore,
    private val billingManager: BillingManager,
    private val syncManager: SyncManager,
    private val userDataStore: UserDataStore,
): ViewModel() {

    val lastActiveProfile = lastScreenDatastore.lastScreenProfile.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    private val _mainActivityUiState = MutableStateFlow(MainActivityUiState())
    val mainActivityUiState: StateFlow<MainActivityUiState> = _mainActivityUiState.asStateFlow()


    init {
        observeSellerConnection()
        observeSubscriptionState()
    }


    private fun observeSellerConnection() {
        Log.d(
            "SellerDisconnect2",
            "Iniciando observação. ViewModel: ${System.identityHashCode(this)}"
        )

        viewModelScope.launch {
            userRepository
                .observeSellerConnectionWithOwner()
                .collect { response ->
                    Log.d(
                        "SellerDisconnect2",
                        "Estado recebido pelo Flow: $response"
                    )

                    if (
                        (response is SellerConnectionState.Disconnected &&
                                !response.disconnectionReason.isNullOrBlank()) ||
                        response == SellerConnectionState.DisconnectedBySeller
                    ) {

                        // 1. Se o Premium expirou, sincronizamos primeiro.
                        if (
                            response is SellerConnectionState.Disconnected &&
                            response.disconnectionReason == "OWNER_SUBSCRIPTION_EXPIRED"
                        ) {

                            Log.d(
                                "SellerDisconnect", "Iniciando upload automático, \"Motivo recebido: ${response.disconnectionReason}\"")

                            val syncResult = syncManager.upload()

                            Log.d(
                                "SellerDisconnect",
                                "Resultado do upload: sucesso=${syncResult.isSuccess}, valor=${syncResult.getOrNull()}, erro=${syncResult.exceptionOrNull()?.message}"
                            )


                            if (syncResult.getOrNull() != true) {
                                _mainActivityUiState.update {
                                    it.copy(
                                        errorMessage = syncResult.exceptionOrNull()?.message
                                            ?: "Não foi possível sincronizar seus dados."
                                    )
                                }
                                return@collect
                            }

                            // 2. Somente depois da sincronização,
                            // removemos o vínculo no Firestore.
                            val unlinkResult =
                                userRepository.unlinkSellerAfterSubscriptionExpiration()

                            if (unlinkResult.getOrNull() != true) {
                                _mainActivityUiState.update {
                                    it.copy(
                                        errorMessage = unlinkResult.exceptionOrNull()?.message
                                            ?: "Não foi possível concluir a desconexão."
                                    )
                                }
                                return@collect
                            }
                        }

                        // 3. Limpa os dados locais.
                        val clearResult = userRepository.clearData()

                        if (clearResult.getOrNull() != true) {
                            _mainActivityUiState.update {
                                it.copy(
                                    errorMessage = clearResult.exceptionOrNull()?.message
                                        ?: "Não foi possível limpar os dados locais."
                                )
                            }
                            return@collect
                        }

                        // 4. Finaliza a desconexão.
                        lastScreenDatastore.setLastScreenProfile(
                            Screens.ROLE_SECTION.route
                        )


                        if (
                            response is SellerConnectionState.Disconnected &&
                            !response.disconnectionReason.isNullOrBlank()
                        ) {
                            val clearReasonResult =
                                userRepository.clearRemoteSellerDisconnectionReason()

                            if (clearReasonResult.isFailure) {
                                _mainActivityUiState.update {
                                    it.copy(
                                        errorMessage = clearReasonResult.exceptionOrNull()?.message
                                            ?: "Não foi possível finalizar a desconexão."
                                    )
                                }
                                return@collect
                            }
                        }

                        userRepository.acknowledgeSellerDisconnection()

                        // 5. Atualiza a interface.
                        _mainActivityUiState.update {
                            it.copy(
                                sellerConnection = SellerConnectionState.NotConnected,
                                navigateToRoleSection =
                                    response == SellerConnectionState.DisconnectedBySeller,
                                showSellerDisconnectedDialog =
                                    response is SellerConnectionState.Disconnected
                            )
                        }

                    } else {
                        _mainActivityUiState.update {
                            it.copy(sellerConnection = response)
                        }
                    }
                }
        }
    }



    private fun observeSubscriptionState() {
        viewModelScope.launch {
            billingManager
                .observeCurrentSubscriptionState()
                .collect { response ->


                    Log.d(
                        "PremiumDebug",
                        "BillingManagerResponse: $response"
                    )


                    when (response) {
                        is BillingManagerResponse.Disconnected -> {
                            // ATUALIZAR A ROTA AQUI?
                            _mainActivityUiState.update { it.copy(sellerConnection = SellerConnectionState.NotConnected) }
                        }

                        is BillingManagerResponse.HasPremium -> {
                            userDataStore.clearPurchaseVerificationPending(response.uid)
                            val previouslyHadPremium = userDataStore.wasPremiumActive(response.uid)
                            Log.d(
                                "PremiumDebug",
                                "HasPremium recebido | previouslyHadPremium=$previouslyHadPremium"
                            )
                            if (!previouslyHadPremium) {
                                _mainActivityUiState.update {
                                    it.copy(navigateToOwner = true)
                                }
                            }

                            userDataStore.savePreviouslyHadPremium(response.uid, true)
                        }

                        is BillingManagerResponse.NoPremium -> {
                            val previouslyHadPremium = userDataStore.wasPremiumActive(response.uid)

                            if (previouslyHadPremium) {

                                // Salva a tela que deverá abrir na próxima inicialização.
                                lastScreenDatastore.setLastScreenProfile(Screens.ROLE_SECTION.route)

                                // Remove o papel OWNER do Room.
                                userRepository.removeOwnerRole(response.uid)

                                _mainActivityUiState.update {
                                    it.copy(
                                        showPremiumEndedDialog = true,
                                        navigateToOwner = false
                                    )
                                }
                            }

                            userDataStore.savePreviouslyHadPremium(response.uid, false)
                        }

                        else -> Unit
                    }

                }
        }
    }




    fun dismissPremiumEndedDialog() {
        _mainActivityUiState.update { it.copy(showPremiumEndedDialog = false) }
    }

    fun setLastRoute(route: String) {
        viewModelScope.launch { lastScreenDatastore.setLastScreenProfile(route) }
    }

    fun dismissSellerDisconnectedDialog() {
        _mainActivityUiState.update { it.copy(showSellerDisconnectedDialog = false) }
    }

    fun onSellerDisconnectionNavigationHandled() {
        _mainActivityUiState.update { it.copy(navigateToRoleSection = false) }
    }

    fun onOwnerNavigationHandled() {
        _mainActivityUiState.update { it.copy(navigateToOwner = false) }
    }
}



data class MainActivityUiState(
    val errorMessage: String? = null,
    val showPremiumEndedDialog: Boolean = false,
    val navigateToOwner: Boolean = false,
    val navigateToRoleSection: Boolean = false,
    val showSellerDisconnectedDialog: Boolean = false,
    val sellerConnection: SellerConnectionState = SellerConnectionState.NotConnected
)
