package com.example.anotafacil.presentation.onboarding

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.anotafacil.domain.datastore.UserDataStore
import com.example.anotafacil.domain.model.WhichScreenToGo
import com.example.anotafacil.domain.repository.UserRepository
import com.example.anotafacil.domain.usecase.RecoverPendingPurchaseUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

@HiltViewModel
class RoleSectionViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val recoverPendingPurchaseUseCase: RecoverPendingPurchaseUseCase,
    private val userDataStore: UserDataStore
): ViewModel() {

    private val _uiState = MutableStateFlow(LoadingState())
    val uiState = _uiState.asStateFlow()

    init { initialDestination()
/*        viewModelScope.launch {
            userDataStore.clearPurchaseVerificationPending("2ujvF7nSzXYZjfPjQe1NJ5Eel403")
        }*/
    }

    private fun initialDestination() {
        _uiState.update { it.copy(isLoading = true) }

        viewModelScope.launch {
            userRepository.resolveInitialDestination()
                .onSuccess { destination ->
                    _uiState.update {
                        it.copy(goTo = destination)
                    }

                    if (destination == WhichScreenToGo.ROLE_SECTION) {
                        Log.d("RoleSectionViewModel", "initialDestination: $destination")
                        recoverPendingPurchaseUseCase {
                            _uiState.update {
                                it.copy(
                                    isRecoveringPurchase =
                                        "Detectamos uma compra Premium pendente." +
                                        " Aguarde enquanto validamos sua assinatura."
                                )
                            }
                        }
                    }
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable


                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = throwable.message
                        )
                    }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            userRepository.signOut()
        }
    }

    fun cancelLoading() = _uiState.update { it.copy(isLoading = false) }

}

data class LoadingState(
    val isLoading: Boolean = false,
    val isRecoveringPurchase: String? = null,
    val errorMessage: String? = null,
    val goTo: WhichScreenToGo? = null
)