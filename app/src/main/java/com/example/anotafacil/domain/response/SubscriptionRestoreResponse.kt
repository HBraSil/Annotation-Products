package com.example.anotafacil.domain.response

sealed interface SubscriptionRestoreResponse {

    data object VerificationSubmitted : SubscriptionRestoreResponse

    data object NoEligiblePurchase : SubscriptionRestoreResponse

    data object PurchasePending : SubscriptionRestoreResponse

    data object AlreadyRunning : SubscriptionRestoreResponse

    data object NotAuthenticated : SubscriptionRestoreResponse

    data class Failed(val exception: Exception) : SubscriptionRestoreResponse
}