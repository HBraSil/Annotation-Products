package com.example.anotafacil.presentation.seller_commissions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.anotafacil.domain.model.CommissionSaleData
import com.example.anotafacil.domain.usecase.SellerCommission
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.uuid.Uuid

private enum class SellerCommissionTab(val title: String) {
    DAILY("Diário"),
    WEEKLY("Semanal")
}

@Composable
fun SellerCommissionsScreen(
    sellerCommissionsViewModel: SellerCommissionsViewModel = hiltViewModel(),
    onCustomerClick: (Uuid) -> Unit = {},
) {
    val uiState by sellerCommissionsViewModel.uiState.collectAsState()

    SellerCommissionsContent(
        uiState = uiState,
        onCustomerClick = onCustomerClick
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerCommissionsContent(
    uiState: SellerCommissionsUiState,
    onCustomerClick: (Uuid) -> Unit = {},
) {
    val tabs = SellerCommissionTab.entries
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        color = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.People,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(26.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Comissões",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Resumo diário e semanal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }


        Spacer(Modifier.height(8.dp))

        SecondaryTabRow(
            selectedTabIndex = pagerState.currentPage,
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.onPrimary
        ) {
            tabs.forEachIndexed { index, tab ->
                val isSelected = pagerState.currentPage == index
                Tab(
                    selected = isSelected,
                    onClick = {
                        coroutineScope.launch {
                            pagerState.animateScrollToPage(index)
                        }
                    },
                    modifier = Modifier.background(
                        if (isSelected) MaterialTheme.colorScheme.secondary.copy(0.8f)
                        else MaterialTheme.colorScheme.onPrimary
                    ),
                    text = {
                        Text(
                            text = tab.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) { page ->
            when (tabs[page]) {
                SellerCommissionTab.DAILY -> {
                    DailyCommissionsContent(
                        uiState = uiState,
                        onCustomerClick = onCustomerClick
                    )
                }

                SellerCommissionTab.WEEKLY -> {
                    WeeklyCommissionsContent(
                        uiState = uiState,
                        onCustomerClick = onCustomerClick
                    )
                }
            }
        }
    }
}



@Composable
private fun CommissionWarningCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        //border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Autorenew,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = Color(0xFF34C759)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

private data class DayItemUi(
    val dayName: String,
    val dayNumber: String,
    val isEnabled: Boolean = true
)

@Composable
private fun WeeklyDaysSelector(
    selectedDayIndex: Int,
    onDaySelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val currentDayIndex = remember {
        val cal = Calendar.getInstance()
        cal.get(Calendar.DAY_OF_WEEK) - 1
    }

    val days = remember(currentDayIndex) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)

        val dayNames = listOf("Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb")

        (0..6).map { i ->
            val dayName = dayNames[i]
            val dayNumber = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
            val isEnabled = i <= currentDayIndex
            cal.add(Calendar.DAY_OF_MONTH, 1)
            DayItemUi(
                dayName = dayName,
                dayNumber = dayNumber,
                isEnabled = isEnabled
            )
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Escolha o dia",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )

            Text(
                text = "Somente semana atual",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = colors.secondary.copy(0.2f),
            //border = BorderStroke(1.dp, colors.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                days.forEachIndexed { index, day ->
                    val isSelected = index == selectedDayIndex

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) Color(0xFF005A36) else Color.Transparent
                            )
                            .clickable(enabled = day.isEnabled) {
                                onDaySelected(index)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = day.dayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isSelected -> Color.White
                                    !day.isEnabled -> colors.onSurfaceVariant.copy(alpha = 0.4f)
                                    else -> colors.onSurface
                                }
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = day.dayNumber,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isSelected -> Color.White
                                    !day.isEnabled -> colors.onSurfaceVariant.copy(alpha = 0.4f)
                                    else -> colors.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyCommissionsContent(
    uiState: SellerCommissionsUiState,
    onCustomerClick: (Uuid) -> Unit = {}
) {
    val currentDayIndex = remember {
        val cal = Calendar.getInstance()
        cal.get(Calendar.DAY_OF_WEEK) - 1
    }

    var selectedDayIndex by rememberSaveable { mutableIntStateOf(currentDayIndex) }
    var expandedSellerId by rememberSaveable { mutableStateOf<String?>(null) }

    val commissionsForSelectedDay = remember(uiState.commissions, uiState.weeklyDays, selectedDayIndex) {
        if (uiState.weeklyDays.isNotEmpty() && selectedDayIndex < uiState.weeklyDays.size) {
            uiState.weeklyDays[selectedDayIndex].sellers
        } else {
            uiState.commissions
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            CommissionWarningCard(
                title = "Reinicia automaticamente no domingo",
                description = "Selecione um dia abaixo para consultar as primeiras compras até sábado."
            )
        }

        item {
            WeeklyDaysSelector(
                selectedDayIndex = selectedDayIndex,
                onDaySelected = { selectedDayIndex = it }
            )

            Spacer(modifier = Modifier.height(4.dp))
        }

        if (commissionsForSelectedDay.isEmpty()) {
            item {
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Nenhuma venda com comissão encontrada para este dia.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Vendedores com comissões (${commissionsForSelectedDay.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Toque para ver clientes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(
                items = commissionsForSelectedDay,
                key = { seller -> seller.sellerId }
            ) { sellerCommission ->
                SellerSalesCard(
                    seller = sellerCommission,
                    expanded = expandedSellerId == sellerCommission.sellerId,
                    onSellerClick = {
                        expandedSellerId = if (expandedSellerId == sellerCommission.sellerId) null else sellerCommission.sellerId
                    },
                    onCustomerClick = onCustomerClick
                )
            }
        }
    }
}

@Composable
private fun DailyCommissionsContent(
    uiState: SellerCommissionsUiState,
    onCustomerClick: (Uuid) -> Unit = {},
) {
    var expandedSellerId by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            CommissionWarningCard(
                title = "Reinicia automaticamente à meia-noite",
                description = "Ao final do dia, esta parte da tela terá os seus resultados zerados."
            )

            Spacer(Modifier.height(4.dp))
        }

        item {
            Text(
                text = "Somente a primeira compra de cada cliente é considerada para comissão.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(4.dp))
        }

        if (uiState.commissions.isEmpty()) {
            item {
                Spacer(Modifier.height(40.dp))

                Text(
                    text = "Nenhuma venda com comissão encontrada.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }

            return@LazyColumn
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Vendedores com comissões (${uiState.commissions.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (uiState.commissions.isNotEmpty()) {
                    Text(
                        text = "Toque para ver clientes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(
            items = uiState.commissions,
            key = { seller -> seller.sellerId }
        ) { sellerCommssion ->
            SellerSalesCard(
                seller = sellerCommssion,
                expanded = expandedSellerId == sellerCommssion.sellerId,
                onSellerClick = {
                    expandedSellerId = if (expandedSellerId == sellerCommssion.sellerId) null else sellerCommssion.sellerId
                },
                onCustomerClick = onCustomerClick
            )
        }
    }
}

@Composable
private fun SellerSalesCard(
    seller: SellerCommission,
    expanded: Boolean,
    onSellerClick: () -> Unit,
    onCustomerClick: (Uuid) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val customerCount = seller.sales.size

    val initials = remember(seller.sellerName) {
        val names = seller.sellerName.trim().split(Regex("\\s+"))
        val first = names.first().take(1)
        val last = if (names.size > 1) names.last().take(1) else ""
        (first + last).uppercase()
    }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = colors.background,
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) colors.onSurface else colors.outlineVariant
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (expanded) "Ocultar clientes" else "Ver clientes",
                        onClick = onSellerClick
                    )
                    .semantics {
                        stateDescription = if (expanded) "Expandido" else "Recolhido"
                    }
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = CircleShape,
                    color = colors.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.onPrimary
                        )
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = seller.sellerName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (customerCount) {
                                0 -> "Nenhum cliente"
                                1 -> "1 cliente"
                                else -> "$customerCount clientes"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Normal,
                            color = colors.onSurface
                        )

                        HorizontalDivider(
                            modifier = Modifier
                                .padding(4.dp)
                                .width(10.dp),
                            color = colors.outlineVariant
                        )

                        Text(
                            text = "${seller.totalProducts} produtos",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )

                    }
                }

                Spacer(Modifier.width(4.dp))

                Icon(
                    imageVector = if (expanded) {
                        Icons.Default.KeyboardArrowUp
                    } else {
                        Icons.Default.KeyboardArrowDown
                    },
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.onSurfaceVariant
                )
            }

            if (expanded) {
                HorizontalDivider(color = colors.outlineVariant)

                Surface(color = colors.surfaceContainerLow) {
                    seller.sales.forEachIndexed { index, sale ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    colors.onPrimary
                                )
                                .padding(horizontal = 10.dp)
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                    role = Role.Button,
                                    onClickLabel = "Ver detalhes de ${sale.customerName}",
                                    onClick = { onCustomerClick(sale.customerId) }
                                )
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = sale.customerName,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium
                            )

                            Text(
                                text = "${sale.productCount} produtos",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = colors.onSurfaceVariant
                            )
                        }

                        if (index < seller.sales.lastIndex) {
                            HorizontalDivider(color = colors.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Preview(
    name = "Vendas por vendedor",
    showBackground = true,
    widthDp = 390,
    heightDp = 720
)
@Composable
private fun SellerCommissionsScreenPreview() {

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            SellerCommissionsContent(
                uiState = SellerCommissionsUiState(
                    commissions = listOf(
                        SellerCommission(
                            sellerId = "seller1",
                            sellerName = "Vendedor 1",
                            sales = listOf(
                                CommissionSaleData(
                                    sellerId = "seller1",
                                    sellerName = "Vendedor 1",
                                    customerId = Uuid.random(),
                                    customerName = "Cliente 1",
                                    purchaseDate = System.currentTimeMillis(),
                                    productCount = 10
                                ),
                                CommissionSaleData(
                                    sellerId = "seller1",
                                    sellerName = "Vendedor 1",
                                    customerId = Uuid.random(),
                                    customerName = "Cliente 2",
                                    purchaseDate = System.currentTimeMillis(),
                                    productCount = 5
                                )
                            )
                        )
                    )
                ),
            )
        }
    }
}
