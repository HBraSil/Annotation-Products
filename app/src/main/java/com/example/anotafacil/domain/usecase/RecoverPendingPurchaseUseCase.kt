package com.example.anotafacil.domain.usecase

import android.util.Log
import com.example.anotafacil.data.billing.BillingManager
import com.example.anotafacil.domain.datastore.UserDataStore
import com.example.anotafacil.domain.repository.UserRepository
import com.example.anotafacil.domain.response.SubscriptionRestoreResponse
import jakarta.inject.Inject


class RecoverPendingPurchaseUseCase @Inject constructor(
    private val userRepository: UserRepository,
    private val userDataStore: UserDataStore,
    private val billingManager: BillingManager
) {

    suspend operator fun invoke(onPendingPurchaseDetected: () -> Unit): SubscriptionRestoreResponse? {

        // 1. Descobre quem está logado.
        val uid = userRepository.getCurrentUserUid() ?: return null
        Log.d("RecoverPendingPurchaseUseCase", "invoke: $uid")

        // 2. Verifica se existe uma compra pendente.
        val isPending = userDataStore.isPurchaseVerificationPending(uid)
        Log.d("RecoverPendingPurchaseUseCase", "invoke: $isPending")

        if (!isPending) return null

        onPendingPurchaseDetected()

        // 3. Recupera a compra no Google Play.
        return billingManager.restoreSubscriptionPurchases()
    }
}