package com.example.anotafacil.presentation.seller_commissions

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.anotafacil.domain.model.WeeklyCommissionDay
import com.example.anotafacil.domain.usecase.GetSellerCommissionsUseCase
import com.example.anotafacil.domain.usecase.SellerCommission
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds


@HiltViewModel
class SellerCommissionsViewModel @Inject constructor(
    private val getSellerCommissionsUseCase: GetSellerCommissionsUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(SellerCommissionsUiState())

    val uiState = _uiState.asStateFlow()

    init {
        loadCommissions(CommissionPeriod.DAILY)
        loadCommissions(CommissionPeriod.WEEKLY)
    }

    private fun loadCommissions(period: CommissionPeriod) {
        viewModelScope.launch {

            observeCommissionPeriod(period).collectLatest { range ->

                _uiState.update { state ->
                    when (period) {
                        CommissionPeriod.DAILY -> state.copy(
                            isLoading = true,
                            commissions = emptyList(),
                            errorMessage = null
                        )

                        CommissionPeriod.WEEKLY -> state.copy(
                            isWeeklyLoading = true,
                            weeklyDays = emptyList(),
                            weeklyErrorMessage = null
                        )
                    }
                }

                try {
                    val commissionsFlow = getSellerCommissionsUseCase(
                        startOfDay = range.start,
                        startOfNextDay = range.endExclusive
                    ).getOrThrow()

                    commissionsFlow.collect { commissions ->

                        _uiState.update { state ->
                            when (period) {

                                CommissionPeriod.DAILY -> state.copy(
                                    commissions = commissions,
                                    isLoading = false,
                                    errorMessage = null
                                )

                                CommissionPeriod.WEEKLY -> state.copy(
                                    weeklyDays = groupCommissionsByDay(commissions),
                                    isWeeklyLoading = false,
                                    weeklyErrorMessage = null
                                )
                            }
                        }
                    }

                } catch (e: CancellationException) {
                    throw e

                } catch (e: Exception) {

                    _uiState.update { state ->
                        when (period) {

                            CommissionPeriod.DAILY -> state.copy(
                                isLoading = false,
                                errorMessage = e.message
                            )

                            CommissionPeriod.WEEKLY -> state.copy(
                                isWeeklyLoading = false,
                                weeklyErrorMessage = e.message
                            )
                        }
                    }
                }
            }
        }
    }


    @RequiresApi(Build.VERSION_CODES.O)
    private fun observeCommissionPeriod(
        period: CommissionPeriod
    ): Flow<CommissionDateRange> = flow {

        while (true) {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)

            val startDate = when (period) {
                CommissionPeriod.DAILY -> today

                CommissionPeriod.WEEKLY -> today.with(
                    TemporalAdjusters.previousOrSame(
                        DayOfWeek.SUNDAY
                    )
                )
            }

            val endDate = when (period) {
                CommissionPeriod.DAILY -> startDate.plusDays(1)
                CommissionPeriod.WEEKLY -> startDate.plusWeeks(1)
            }

            val start = startDate
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

            val end = endDate
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

            emit(
                CommissionDateRange(
                    start = start,
                    endExclusive = end
                )
            )

            val remaining = (
                    end - System.currentTimeMillis()
                    ).coerceAtLeast(1L)

            delay((minOf(remaining, 60_000L) + 50L).milliseconds)
        }

    }.distinctUntilChanged()


    // Coloque aqui a função observeCommissionPeriod()
    // que implementamos na etapa 2.
    @RequiresApi(Build.VERSION_CODES.O)
    private fun observeDayPeriod(): Flow<DayPeriod> = flow {

        while (true) {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)

            val startOfDay = today
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

            val startOfNextDay = today
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()

            emit(
                DayPeriod(
                    startOfDay = startOfDay,
                    startOfNextDay = startOfNextDay
                )
            )

            val remaining = (
                    startOfNextDay - System.currentTimeMillis()
                    ).coerceAtLeast(1L)

            delay((minOf(remaining, 60_000L) + 50L).milliseconds)
        }

    }.distinctUntilChanged()

    @RequiresApi(Build.VERSION_CODES.O)
    private fun groupCommissionsByDay(
        commissions: List<SellerCommission>
    ): List<WeeklyCommissionDay> {

        val zone = ZoneId.systemDefault()

        return commissions
            .flatMap { it.sales }
            .groupBy { sale ->
                Instant.ofEpochMilli(sale.purchaseDate)
                    .atZone(zone)
                    .toLocalDate()
            }
            .entries
            .sortedByDescending { it.key }
            .map { (date, sales) ->

                val sellers = sales
                    .groupBy { it.sellerId }
                    .values
                    .map { sellerSales ->
                        SellerCommission(
                            sellerId = sellerSales.first().sellerId,
                            sellerName = sellerSales.first().sellerName,
                            sales = sellerSales
                        )
                    }

                WeeklyCommissionDay(
                    date = date,
                    sellers = sellers
                )
            }
    }
}

private data class DayPeriod(
    val startOfDay: Long,
    val startOfNextDay: Long
)
data class SellerCommissionsUiState(
    val commissions: List<SellerCommission> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val weeklyDays: List<WeeklyCommissionDay> = emptyList(),
    val isWeeklyLoading: Boolean = false,
    val weeklyErrorMessage: String? = null,
)

private enum class CommissionPeriod {
    DAILY,
    WEEKLY
}

private data class CommissionDateRange(
    val start: Long,
    val endExclusive: Long
)