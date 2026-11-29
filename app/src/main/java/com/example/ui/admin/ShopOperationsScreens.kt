package com.example.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CustomerRecord
import com.example.data.model.DeviceConditionType
import com.example.data.model.ExpenseRecord
import com.example.data.model.InstallmentCalculator
import com.example.data.model.InventoryItem
import com.example.data.model.InventoryStatus
import com.example.ui.components.KpiStatCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatDateShort
import com.example.ui.theme.DashboardShimmerSkeleton
import com.example.ui.theme.LuxuryGlassCard
import com.example.ui.theme.NeoBankSansFontFamily
import com.example.ui.theme.StatusAmberDue
import com.example.ui.theme.StatusCrimsonAlert
import com.example.ui.theme.StatusVerifiedGreen
import com.example.ui.theme.rememberAppHaptic

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun InventoryManagerScreen(
    inventoryState: UiState<List<InventoryItem>>,
    isBusy: Boolean,
    onAddInventoryItem: (brand: String, model: String, imei1: String, purchaseCostPkr: Long, sellingPricePkr: Long, condition: DeviceConditionType) -> Unit,
    onMarkSold: (InventoryItem) -> Unit,
    onDeleteItem: (InventoryItem) -> Unit,
    onBack: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val haptic = rememberAppHaptic()
    var filterStatus by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Shop Stock & IMEI Inventory", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("inventory_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                .padding(horizontal = 16.dp)
                .testTag("inventory_manager_screen")
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Track phones in hand, cost price & expected margin",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        haptic.tap()
                        showAddDialog = true
                    },
                    enabled = !isBusy,
                    modifier = Modifier.height(48.dp).testTag("add_inventory_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Phone")
                }
            }
            Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "All", "IN_STOCK" to "In Stock", "SOLD" to "Sold").forEach { (key, label) ->
                FilterChip(
                    selected = filterStatus == key,
                    onClick = { filterStatus = key },
                    label = { Text(label) },
                    modifier = Modifier.height(48.dp).testTag("inv_filter_$key")
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        when (inventoryState) {
            is UiState.Loading -> DashboardShimmerSkeleton()
            is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(inventoryState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val all = inventoryState.data
                val inStock = all.filter { it.status == InventoryStatus.IN_STOCK.name }
                val totalStockCost = inStock.sumOf { it.purchaseCostPkr }
                val expectedRetail = inStock.sumOf { it.sellingPricePkr }
                val filtered = remember(all, filterStatus) {
                    if (filterStatus == "ALL") all else all.filter { it.status == filterStatus }
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "inv_kpi_row", contentType = "kpi_row") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            KpiStatCard(
                                title = "Phones In Stock",
                                value = "${inStock.size}",
                                subtitle = "Cost: ${InstallmentCalculator.formatPkr(totalStockCost)}",
                                icon = Icons.Default.Inventory2,
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            KpiStatCard(
                                title = "Expected Sale",
                                value = InstallmentCalculator.formatPkr(expectedRetail),
                                subtitle = "Est. Margin: ${InstallmentCalculator.formatPkr((expectedRetail - totalStockCost).coerceAtLeast(0L))}",
                                icon = Icons.Default.TrendingUp,
                                accentColor = StatusVerifiedGreen,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (filtered.isEmpty()) {
                        item(key = "inv_empty", contentType = "empty") {
                            LuxuryGlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("No stock items found", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Add mobile handsets to track purchase cost, retail value, and IMEI stock.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { haptic.tap(); showAddDialog = true },
                                        enabled = !isBusy,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("+ Add First Phone")
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = filtered,
                            key = { it.id },
                            contentType = { "inventory_item_card" }
                        ) { item ->
                            val margin = (item.sellingPricePkr - item.purchaseCostPkr).coerceAtLeast(0L)
                            val isSold = item.status == InventoryStatus.SOLD.name
                            LuxuryGlassCard(cornerRadius = 16.dp) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${item.brand} ${item.model}".trim(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "IMEI: ${item.imei1} • ${item.conditionType}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = NeoBankSansFontFamily,
                                                    fontFeatureSettings = "tnum"
                                                )
                                            )
                                        }
                                        StatusPill(
                                            label = if (isSold) "SOLD" else "IN STOCK",
                                            color = if (isSold) StatusAmberDue else StatusVerifiedGreen
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Cost: ${InstallmentCalculator.formatPkr(item.purchaseCostPkr)}", style = MaterialTheme.typography.bodySmall)
                                        Text("Sale: ${InstallmentCalculator.formatPkr(item.sellingPricePkr)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        Text("Margin: ${InstallmentCalculator.formatPkr(margin)}", style = MaterialTheme.typography.bodySmall, color = StatusVerifiedGreen, fontWeight = FontWeight.SemiBold)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (!isSold) {
                                            FilledTonalButton(
                                                onClick = { onMarkSold(item) },
                                                enabled = !isBusy,
                                                modifier = Modifier.weight(1f).height(48.dp)
                                            ) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Mark Sold")
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { onDeleteItem(item) },
                                            enabled = !isBusy,
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete stock item", tint = StatusCrimsonAlert)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showAddDialog) {
        var brand by remember { mutableStateOf("Samsung") }
        var model by remember { mutableStateOf("") }
        var imei1 by remember { mutableStateOf("") }
        var costText by remember { mutableStateOf("") }
        var priceText by remember { mutableStateOf("") }
        var cond by remember { mutableStateOf(DeviceConditionType.NEW) }
        var errMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Phone to Shop Stock") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("inv_model_input"))
                    OutlinedTextField(
                        value = imei1,
                        onValueChange = { imei1 = it.filter(Char::isDigit).take(15) },
                        label = { Text("IMEI (15 digits) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("inv_imei_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = costText,
                            onValueChange = { costText = it.filter(Char::isDigit) },
                            label = { Text("Purchase Cost *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("inv_cost_input")
                        )
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { priceText = it.filter(Char::isDigit) },
                            label = { Text("Sale Price *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("inv_price_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DeviceConditionType.entries.forEach { c ->
                            FilterChip(selected = cond == c, onClick = { cond = c }, label = { Text(c.label) })
                        }
                    }
                    errMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cost = costText.toLongOrNull() ?: -1L
                        val price = priceText.toLongOrNull() ?: -1L
                        when {
                            brand.isBlank() || model.isBlank() -> errMsg = "Enter brand and model."
                            !InstallmentCalculator.isValidImeiFormat(imei1) -> errMsg = "Enter a valid 15-digit IMEI."
                            cost < 0L || price <= 0L -> errMsg = "Enter valid purchase cost and sale price."
                            else -> {
                                showAddDialog = false
                                onAddInventoryItem(brand.trim(), model.trim(), imei1.trim(), cost, price, cond)
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_inventory_btn")
                ) { Text("Save Stock") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ExpensesAndProfitScreen(
    customersState: UiState<List<CustomerRecord>>,
    expensesState: UiState<List<ExpenseRecord>>,
    isBusy: Boolean,
    onAddExpense: (title: String, category: String, amountPkr: Long, notes: String) -> Unit,
    onDeleteExpense: (ExpenseRecord) -> Unit,
    onBack: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val haptic = rememberAppHaptic()
    var showAddDialog by remember { mutableStateOf(false) }
    val customers = (customersState as? UiState.Success)?.data.orEmpty()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Shop Expenses & Net Profit", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("expenses_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { scaffoldPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
                .padding(horizontal = 16.dp)
                .testTag("expenses_profit_screen")
        ) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Automated Khata profit & operational cost ledger",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        haptic.tap()
                        showAddDialog = true
                    },
                    enabled = !isBusy,
                    modifier = Modifier.height(48.dp).testTag("add_expense_btn"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Expense")
                }
            }
            Spacer(Modifier.height(12.dp))

        when (expensesState) {
            is UiState.Loading -> DashboardShimmerSkeleton()
            is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(expensesState.message, color = MaterialTheme.colorScheme.error)
            }
            is UiState.Success -> {
                val expenses = expensesState.data
                val summary = remember(customers, expenses) {
                    InstallmentCalculator.computeShopFinancialSummary(customers, expenses)
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "profit_summary_card", contentType = "profit_card") {
                        LuxuryGlassCard(cornerRadius = 20.dp) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Shop Profit & Khata Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Net Profit: ${InstallmentCalculator.formatPkr(summary.netProfitPkr)}",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = NeoBankSansFontFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    color = if (summary.netProfitPkr >= 0L) StatusVerifiedGreen else StatusCrimsonAlert
                                )
                                Text(
                                    text = "Formula: (Sale Revenue ${InstallmentCalculator.formatPkr(summary.grossSalesPkr)} - Device Cost ${InstallmentCalculator.formatPkr(summary.totalPurchaseCostPkr)}) - Shop Expenses ${InstallmentCalculator.formatPkr(summary.totalExpensesPkr)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    KpiStatCard(
                                        title = "Gross Margin",
                                        value = InstallmentCalculator.formatPkr(summary.grossProfitBeforeExpensesPkr),
                                        icon = Icons.Default.TrendingUp,
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiStatCard(
                                        title = "Total Expenses",
                                        value = InstallmentCalculator.formatPkr(summary.totalExpensesPkr),
                                        icon = Icons.Default.Payments,
                                        accentColor = StatusCrimsonAlert,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    if (expenses.isEmpty()) {
                        item(key = "expenses_empty", contentType = "empty") {
                            LuxuryGlassCard(cornerRadius = 18.dp, modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("No shop expenses logged yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Add shop rent, electricity bills, staff salaries, or repairs to compute exact Net Profit.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { haptic.tap(); showAddDialog = true },
                                        enabled = !isBusy,
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("+ Log First Expense")
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = expenses,
                            key = { it.id },
                            contentType = { "expense_card" }
                        ) { exp ->
                            LuxuryGlassCard(cornerRadius = 16.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(exp.title, fontWeight = FontWeight.Bold)
                                            StatusPill(exp.category, MaterialTheme.colorScheme.primary)
                                        }
                                        Text(
                                            text = "${InstallmentCalculator.formatPkr(exp.amountPkr)} • ${formatDateShort(exp.spentAtEpochMs)}",
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = NeoBankSansFontFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = StatusCrimsonAlert,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (exp.notes.isNotBlank()) {
                                            Text(exp.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteExpense(exp) }, enabled = !isBusy) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete expense", tint = StatusCrimsonAlert)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showAddDialog) {
        val categories = listOf("Rent", "Electricity", "Staff Salary", "Repair / Parts", "Marketing", "Misc")
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(categories.first()) }
        var amountText by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var errMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Shop Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Expense Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("expense_title_input"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter(Char::isDigit) },
                        label = { Text("Amount (PKR) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                    )
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    errMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountText.toLongOrNull() ?: 0L
                        when {
                            title.trim().isEmpty() -> errMsg = "Enter expense title."
                            amt <= 0L -> errMsg = "Enter valid expense amount > 0."
                            else -> {
                                showAddDialog = false
                                onAddExpense(title.trim(), category, amt, notes.trim())
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_expense_btn")
                ) { Text("Save Expense") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmiCalculatorDialog(
    onDismiss: () -> Unit
) {
    var priceText by remember { mutableStateOf("100000") }
    var downText by remember { mutableStateOf("25000") }
    var months by remember { mutableStateOf(6) }
    var markupPercentText by remember { mutableStateOf("0") }

    val cashPrice = priceText.toLongOrNull() ?: 0L
    val down = (downText.toLongOrNull() ?: 0L).coerceIn(0L, cashPrice)
    val markupPct = (markupPercentText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
    val financedBase = (cashPrice - down).coerceAtLeast(0L)
    val totalWithMarkup = cashPrice + ((financedBase * markupPct) / 100.0).toLong()
    val plan = remember(totalWithMarkup, down, months) {
        InstallmentCalculator.calculatePlan(totalWithMarkup, down, months, 5, System.currentTimeMillis())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("emi_calculator_dialog"),
        icon = { Icon(Icons.Default.Calculate, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Quick EMI Calculator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it.filter(Char::isDigit) },
                        label = { Text("Phone Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = downText,
                        onValueChange = { downText = it.filter(Char::isDigit) },
                        label = { Text("Down Pmt") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = markupPercentText,
                    onValueChange = { markupPercentText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Plan Markup % (0% = Cash Price)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(3, 6, 9, 12, 18).forEach { m ->
                        FilterChip(
                            selected = months == m,
                            onClick = { months = m },
                            label = { Text("${m}m") }
                        )
                    }
                }
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Total Plan Price: ${InstallmentCalculator.formatPkr(plan.totalPricePkr)}", style = MaterialTheme.typography.bodySmall)
                        Text("Financed Balance: ${InstallmentCalculator.formatPkr(plan.financedPrincipalPkr)}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "Monthly EMI: ${InstallmentCalculator.formatPkr(plan.monthlyInstallmentPkr)} x ${plan.totalInstallments}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = NeoBankSansFontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}
