package com.example.anotafacil.domain.usecase

import com.example.anotafacil.data.network.RemoteDatabase
import com.example.anotafacil.domain.model.Purchase
import com.example.anotafacil.domain.model.UserRole
import com.example.anotafacil.domain.model.toEntity
import com.example.anotafacil.domain.repository.CustomerRepository
import com.example.anotafacil.domain.repository.UserRepository
import jakarta.inject.Inject


class NewPurchaseUseCase @Inject constructor(
    private val userRepository: UserRepository,
    private val customerRepository: CustomerRepository
) {

    suspend operator fun invoke(
        purchase: Purchase
    ): Result<Unit> {

        val currentUser = userRepository.getCurrentUser().getOrElse {
            return Result.failure(it)
        }

        val ownerId = currentUser.currentOwnerUid
            ?: return Result.failure(
                Exception("Você não está mais conectado a um proprietário")
            )

        val isSeller = currentUser.role == UserRole.SELLER

        val purchaseWithUser = purchase.copy(
            ownerId = ownerId,
            sellerId = if (isSeller) currentUser.uid else null,
            sellerName = if (isSeller) currentUser.name else null
        )

        return customerRepository.newPurchase(purchaseWithUser)
    }
}