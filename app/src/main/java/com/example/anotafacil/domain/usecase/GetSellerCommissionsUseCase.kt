package com.example.anotafacil.domain.usecase

import com.example.anotafacil.domain.model.CommissionSaleData
import com.example.anotafacil.domain.model.UserRole
import com.example.anotafacil.domain.repository.CustomerRepository
import com.example.anotafacil.domain.repository.UserRepository
import jakarta.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class GetSellerCommissionsUseCase @Inject constructor(
    private val userRepository: UserRepository,
    private val customerRepository: CustomerRepository
) {

    suspend operator fun invoke(
        startOfDay: Long,
        startOfNextDay: Long
    ): Result<Flow<List<SellerCommission>>> {

        val currentUser = userRepository.getCurrentUser()
            .getOrElse {
                return Result.failure(it)
            }

        if (currentUser.role != UserRole.OWNER) {
            return Result.failure(
                Exception("Apenas proprietários podem consultar comissões.")
            )
        }

        val ownerId = currentUser.uid

        val commissions = customerRepository
            .observeCommissionSales(ownerId, startOfDay, startOfNextDay)
            .map { sales ->

                sales.groupBy { it.sellerId }
                    .map { (sellerId, sellerSales) ->

                        SellerCommission(
                            sellerId = sellerId,
                            sellerName = sellerSales.first().sellerName,
                            sales = sellerSales
                        )
                    }
                    .sortedBy { it.sellerName }
            }

        return Result.success(commissions)
    }
}


data class SellerCommission(
    val sellerId: String,
    val sellerName: String,
    val sales: List<CommissionSaleData>
) {
    val totalSales: Int
        get() = sales.size

    val totalCustomers: Int
        get() = sales.size

    val totalProducts: Int
        get() = sales.sumOf { it.productCount }
}