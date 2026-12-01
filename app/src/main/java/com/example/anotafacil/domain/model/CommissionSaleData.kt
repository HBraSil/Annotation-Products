package com.example.anotafacil.domain.model

import com.example.anotafacil.domain.usecase.SellerCommission
import java.time.LocalDate
import kotlin.uuid.Uuid



data class CommissionSaleData(
    val sellerId: String,
    val sellerName: String,
    val customerId: Uuid,
    val customerName: String,
    val purchaseDate: Long,
    val productCount: Int
)

data class WeeklyCommissionDay(
    val date: LocalDate,
    val sellers: List<SellerCommission>
)