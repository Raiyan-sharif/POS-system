package com.supperpos.feature.sales

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.DiscountType
import com.supperpos.core.model.Product
import com.supperpos.core.model.RoundingModeOption
import com.supperpos.core.printing.ReceiptPdfFormat
import com.supperpos.core.printing.ReceiptPdfGenerator
import com.supperpos.core.ui.component.ManagerOverrideDialog
import java.io.File

const val SALES_ROUTE = "sales"

@Composable
fun SalesScreen(modifier: Modifier = Modifier, viewModel: SalesViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(state.scanFeedbackTrigger) {
        if (state.scanFeedbackTrigger > 0L) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            runCatching {
                ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60).startTone(ToneGenerator.TONE_PROP_BEEP, 80)
            }
        }
    }
    LaunchedEffect(state.scanErrorTrigger) {
        if (state.scanErrorTrigger > 0L) {
            runCatching {
                ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70).startTone(ToneGenerator.TONE_PROP_NACK, 150)
            }
        }
    }

    SalesScreenContent(
        state = state,
        onEvent = viewModel::onEvent,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesScreenContent(state: SalesUiState, onEvent: (SalesUiEvent) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val pdfGenerator = remember { ReceiptPdfGenerator() }
    val snackbarHostState = remember { SnackbarHostState() }
    val moneyConfig = remember(state.currencySymbol, state.useBanglaDigits) {
        MoneyFormatConfig(currencySymbol = state.currencySymbol, useBanglaDigits = state.useBanglaDigits)
    }
    val hidBuffer = remember { StringBuilder() }

    LaunchedEffect(state.pendingPdfDispatch) {
        val dispatch = state.pendingPdfDispatch ?: return@LaunchedEffect
        if (dispatch.shareOnly) {
            pdfGenerator.sharePdf(context, dispatch.file, dispatch.jobName)
        } else {
            pdfGenerator.launchSystemPrint(context, dispatch.file, dispatch.jobName)
        }
        onEvent(SalesUiEvent.ConsumePendingPdfDispatch)
    }

    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.snackbarMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onEvent(SalesUiEvent.ClearMessages)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                handlePosKeyShortcuts(keyEvent, hidBuffer, onEvent)
            },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            SalesTopBar(state = state, onEvent = onEvent)
            SalesTabStrip(state = state, onEvent = onEvent)
            when (state.selectedTab) {
                SalesTab.SELL -> SellCheckoutWorkspace(
                    state = state,
                    moneyConfig = moneyConfig,
                    onEvent = onEvent
                )
                SalesTab.HELD -> HeldCartsPane(
                    heldCarts = state.heldCarts,
                    onResume = { onEvent(SalesUiEvent.ResumeHeldCart(it)) },
                    onDelete = { onEvent(SalesUiEvent.DeleteHeldCart(it)) }
                )
                SalesTab.HISTORY -> SalesHistoryPane(
                    sales = state.salesHistory,
                    moneyConfig = moneyConfig,
                    onSearchInvoice = { onEvent(SalesUiEvent.FindSaleByInvoice(it)) },
                    onSelectSale = { onEvent(SalesUiEvent.OpenSaleDetails(it.id)) }
                )
                SalesTab.SHIFT -> ShiftRegisterPane(
                    state = state,
                    moneyConfig = moneyConfig,
                    onEvent = onEvent
                )
            }
        }
    }

    SalesScreenDialogs(state = state, moneyConfig = moneyConfig, onEvent = onEvent)
}

@Composable
private fun SalesTopBar(state: SalesUiState, onEvent: (SalesUiEvent) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.feature_sales_title), style = MaterialTheme.typography.titleLarge)
        AssistChip(
            onClick = {
                if (state.activeShift == null) {
                    onEvent(SalesUiEvent.SetOpenShiftVisible(true))
                } else {
                    onEvent(SalesUiEvent.SelectTab(SalesTab.SHIFT))
                }
            },
            label = {
                Text(
                    stringResource(
                        if (state.activeShift != null) R.string.sales_shift_active else R.string.sales_shift_none
                    )
                )
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SalesTabStrip(state: SalesUiState, onEvent: (SalesUiEvent) -> Unit) {
    PrimaryTabRow(selectedTabIndex = state.selectedTab.ordinal) {
        Tab(
            selected = state.selectedTab == SalesTab.SELL,
            onClick = { onEvent(SalesUiEvent.SelectTab(SalesTab.SELL)) },
            text = { Text(stringResource(R.string.sales_tab_sell)) }
        )
        Tab(
            selected = state.selectedTab == SalesTab.HELD,
            onClick = { onEvent(SalesUiEvent.SelectTab(SalesTab.HELD)) },
            text = { Text("${stringResource(R.string.sales_tab_held)} (${state.heldCarts.size})") }
        )
        Tab(
            selected = state.selectedTab == SalesTab.HISTORY,
            onClick = { onEvent(SalesUiEvent.SelectTab(SalesTab.HISTORY)) },
            text = { Text(stringResource(R.string.sales_tab_history)) }
        )
        Tab(
            selected = state.selectedTab == SalesTab.SHIFT,
            onClick = { onEvent(SalesUiEvent.SelectTab(SalesTab.SHIFT)) },
            text = { Text(stringResource(R.string.sales_tab_shift)) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SellCheckoutWorkspace(
    state: SalesUiState,
    moneyConfig: MoneyFormatConfig,
    onEvent: (SalesUiEvent) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 720.dp
        if (isTablet) {
            Row(modifier = Modifier.fillMaxSize()) {
                ProductGridPane(
                    state = state,
                    moneyConfig = moneyConfig,
                    onEvent = onEvent,
                    modifier = Modifier.weight(0.58f).fillMaxHeight()
                )
                Surface(
                    tonalElevation = 2.dp,
                    modifier = Modifier.weight(0.42f).fillMaxHeight()
                ) {
                    CartPanelContent(state = state, moneyConfig = moneyConfig, onEvent = onEvent)
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                ProductGridPane(
                    state = state,
                    moneyConfig = moneyConfig,
                    onEvent = onEvent,
                    modifier = Modifier.fillMaxSize().padding(bottom = 76.dp)
                )
                MobileDockedCartBar(
                    state = state,
                    moneyConfig = moneyConfig,
                    onOpenCart = { onEvent(SalesUiEvent.SetMobileCartSheet(true)) },
                    onPayClick = { onEvent(SalesUiEvent.OpenPaymentDialog) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
            if (state.showMobileCartSheet) {
                ModalBottomSheet(onDismissRequest = { onEvent(SalesUiEvent.SetMobileCartSheet(false)) }) {
                    Box(modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
                        CartPanelContent(state = state, moneyConfig = moneyConfig, onEvent = onEvent)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductGridPane(
    state: SalesUiState,
    moneyConfig: MoneyFormatConfig,
    onEvent: (SalesUiEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { onEvent(SalesUiEvent.SearchQueryChanged(it)) },
                placeholder = { Text(stringResource(R.string.sales_search_barcode_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (state.searchQuery.isNotBlank()) {
                            onEvent(SalesUiEvent.SubmitBarcode(state.searchQuery.trim()))
                        }
                    }
                ),
                modifier = Modifier.weight(1f).testTag("sales_search_field")
            )
            OutlinedButton(
                onClick = { onEvent(SalesUiEvent.SetScannerVisible(true)) },
                modifier = Modifier.height(52.dp).testTag("btn_open_scanner")
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = stringResource(R.string.sales_scan_camera))
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                FilterChip(
                    selected = state.selectedCategoryId == null,
                    onClick = { onEvent(SalesUiEvent.SelectCategory(null)) },
                    label = { Text(stringResource(R.string.sales_all_categories)) }
                )
            }
            items(state.categories, key = { it.id }) { cat ->
                FilterChip(
                    selected = state.selectedCategoryId == cat.id,
                    onClick = { onEvent(SalesUiEvent.SelectCategory(cat.id)) },
                    label = { Text(cat.nameEn) }
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 148.dp),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(state.filteredProducts, key = { it.id }) { product ->
                PosProductTile(
                    product = product,
                    moneyConfig = moneyConfig,
                    onClick = { onEvent(SalesUiEvent.TapProduct(product)) }
                )
            }
        }
    }
}

@Composable
private fun PosProductTile(product: Product, moneyConfig: MoneyFormatConfig, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("pos_tile_${product.sku}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!product.imageUri.isNullOrBlank()) {
                        AsyncImage(
                            model = product.imageUri,
                            contentDescription = product.nameEn,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(36.dp)
                        )
                    } else {
                        Icon(Icons.Default.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = product.nameEn,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = MoneyFormatter.format(product.sellingPrice, moneyConfig),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            if (product.trackStock) {
                Text(
                    text = "Stock: ${product.currentStock}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MobileDockedCartBar(
    state: SalesUiState,
    moneyConfig: MoneyFormatConfig,
    onOpenCart: () -> Unit,
    onPayClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val itemCount = state.cartLines.size
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onOpenCart,
                modifier = Modifier.height(50.dp).testTag("btn_mobile_view_cart")
            ) {
                Text("${stringResource(R.string.sales_cart_title)} ($itemCount)")
            }
            Button(
                onClick = onPayClick,
                enabled = itemCount > 0,
                modifier = Modifier.height(50.dp).testTag("btn_mobile_pay")
            ) {
                Text(
                    "${stringResource(R.string.sales_pay_now)} " +
                        MoneyFormatter.format(state.cartTotals.grandTotal, moneyConfig)
                )
            }
        }
    }
}

@Composable
private fun CartPanelContent(state: SalesUiState, moneyConfig: MoneyFormatConfig, onEvent: (SalesUiEvent) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        CartCustomerHeader(state = state, onEvent = onEvent)
        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
        if (state.cartLines.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.sales_cart_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(state.cartLines, key = { it.key }) { line ->
                    val calc = state.cartTotals.lines.firstOrNull { it.key == line.key }
                    CartLineCard(
                        line = line,
                        lineTotalText = MoneyFormatter.format(calc?.lineTotal ?: line.unitPrice, moneyConfig),
                        onClick = { onEvent(SalesUiEvent.OpenEditCartLine(line.key)) },
                        onDecrement = { onEvent(SalesUiEvent.IncrementLine(line.key, -1.0)) },
                        onIncrement = { onEvent(SalesUiEvent.IncrementLine(line.key, 1.0)) }
                    )
                }
            }
        }
        CartFooterSummary(state = state, moneyConfig = moneyConfig, onEvent = onEvent)
    }
}

@Composable
private fun CartCustomerHeader(state: SalesUiState, onEvent: (SalesUiEvent) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = { onEvent(SalesUiEvent.SetCustomerPickerVisible(true)) },
            modifier = Modifier.weight(1f).testTag("btn_attach_customer")
        ) {
            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                state.attachedCustomer?.name ?: stringResource(R.string.sales_walk_in_customer),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(6.dp))
        OutlinedButton(
            onClick = { onEvent(SalesUiEvent.SetHoldCartVisible(true)) },
            enabled = state.cartLines.isNotEmpty()
        ) {
            Text(stringResource(R.string.sales_hold_cart))
        }
        TextButton(
            onClick = { onEvent(SalesUiEvent.ClearCart) },
            enabled = state.cartLines.isNotEmpty()
        ) {
            Text(stringResource(R.string.sales_clear_cart))
        }
    }
}

@Composable
private fun CartLineCard(
    line: SalesCartLine,
    lineTotalText: String,
    onClick: () -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(line.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Text(lineTotalText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDecrement) { Icon(Icons.Default.Remove, contentDescription = "Decrease") }
                Text("${line.quantity}", fontWeight = FontWeight.Bold)
                IconButton(onClick = onIncrement) { Icon(Icons.Default.Add, contentDescription = "Increase") }
            }
        }
    }
}

@Composable
private fun CartFooterSummary(state: SalesUiState, moneyConfig: MoneyFormatConfig, onEvent: (SalesUiEvent) -> Unit) {
    var discountInput by remember(state.cartDiscountText) { mutableStateOf(state.cartDiscountText) }
    var couponInput by remember(state.couponCodeInput) { mutableStateOf(state.couponCodeInput) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = discountInput,
                onValueChange = {
                    discountInput = it
                    onEvent(SalesUiEvent.UpdateCartDiscount(state.cartDiscountType, it))
                },
                label = {
                    Text(if (state.cartDiscountType == DiscountType.PERCENTAGE) "Disc %" else "Disc ৳")
                },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = state.cartDiscountType == DiscountType.PERCENTAGE,
                onClick = {
                    val next = if (state.cartDiscountType == DiscountType.PERCENTAGE) {
                        DiscountType.FIXED_AMOUNT
                    } else {
                        DiscountType.PERCENTAGE
                    }
                    onEvent(SalesUiEvent.UpdateCartDiscount(next, discountInput))
                },
                label = { Text("%") }
            )
            FilterChip(
                selected = state.roundingOption != RoundingModeOption.NONE,
                onClick = {
                    val next = if (state.roundingOption == RoundingModeOption.NONE) {
                        RoundingModeOption.NEAREST_ONE_TAKA
                    } else {
                        RoundingModeOption.NONE
                    }
                    onEvent(SalesUiEvent.UpdateRounding(next))
                },
                label = { Text("Round") }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = couponInput,
                onValueChange = { couponInput = it },
                label = { Text("Coupon code") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { if (couponInput.isNotBlank()) onEvent(SalesUiEvent.ApplyCouponCode(couponInput)) }
            ) {
                Text("Apply")
            }
        }
        val totals = state.cartTotals
        Text(
            "Subtotal: ${MoneyFormatter.format(totals.subtotal, moneyConfig)} · " +
                "Tax: ${MoneyFormatter.format(totals.taxTotal, moneyConfig)} · " +
                "Disc: ${MoneyFormatter.format(totals.cartDiscountTotal + totals.itemDiscountTotal, moneyConfig)}",
            style = MaterialTheme.typography.bodySmall
        )
        Button(
            onClick = { onEvent(SalesUiEvent.OpenPaymentDialog) },
            enabled = state.cartLines.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("btn_checkout_pay")
        ) {
            Text(
                "${stringResource(R.string.sales_pay_now)} ${MoneyFormatter.format(totals.grandTotal, moneyConfig)}",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
private fun SalesScreenDialogs(state: SalesUiState, moneyConfig: MoneyFormatConfig, onEvent: (SalesUiEvent) -> Unit) {
    if (state.showScannerSheet) {
        BarcodeScannerDialog(
            onBarcodeDetected = { onEvent(SalesUiEvent.SubmitBarcode(it)) },
            onDismiss = { onEvent(SalesUiEvent.SetScannerVisible(false)) }
        )
    }
    state.unknownBarcodePrompt?.let { code ->
        AlertDialog(
            onDismissRequest = { onEvent(SalesUiEvent.DismissUnknownBarcode) },
            title = { Text("Unknown Barcode") },
            text = { Text("No product found matching barcode '$code'.") },
            confirmButton = {
                Button(onClick = { onEvent(SalesUiEvent.DismissUnknownBarcode) }) { Text("OK") }
            }
        )
    }
    state.editingCartLineKey?.let { key ->
        state.cartLines.firstOrNull { it.key == key }?.let { line ->
            CartLineEditDialog(
                line = line,
                onSave = { qty, price, dType, dText, note ->
                    onEvent(SalesUiEvent.UpdateCartLine(key, qty, price, dType, dText, note))
                },
                onRemove = {
                    onEvent(SalesUiEvent.RemoveCartLine(key))
                    onEvent(SalesUiEvent.OpenEditCartLine(null))
                },
                onDismiss = { onEvent(SalesUiEvent.OpenEditCartLine(null)) }
            )
        }
    }
    if (state.showCustomerPicker) {
        CustomerPickerDialog(
            customers = state.customers,
            moneyConfig = moneyConfig,
            onSelect = { onEvent(SalesUiEvent.AttachCustomer(it)) },
            onQuickAdd = { name, phone, limit -> onEvent(SalesUiEvent.QuickCreateCustomer(name, phone, limit)) },
            onDismiss = { onEvent(SalesUiEvent.SetCustomerPickerVisible(false)) }
        )
    }
    if (state.showHoldCartDialog) {
        HoldCartDialog(
            onConfirm = { label, note -> onEvent(SalesUiEvent.HoldCurrentCart(label, note)) },
            onDismiss = { onEvent(SalesUiEvent.SetHoldCartVisible(false)) }
        )
    }
    if (state.showPaymentDialog) {
        PaymentCheckoutDialog(state = state, moneyConfig = moneyConfig, onEvent = onEvent)
    }
    state.lastCompletedSale?.let { details ->
        val context = LocalContext.current
        val pdfOutDir = remember(context) { File(context.cacheDir, "receipts") }
        CompletedSaleReceiptDialog(
            details = details,
            shopName = state.shopName,
            moneyConfig = moneyConfig,
            onPrintThermal = { onEvent(SalesUiEvent.PrintSaleThermal(details)) },
            onPrintPdf = {
                onEvent(SalesUiEvent.ExportSalePdf(details, ReceiptPdfFormat.THERMAL_80MM, false, pdfOutDir))
            },
            onShareA4Pdf = {
                onEvent(SalesUiEvent.ExportSalePdf(details, ReceiptPdfFormat.A4_INVOICE, true, pdfOutDir))
            },
            onDone = { onEvent(SalesUiEvent.DismissCompletedReceipt) }
        )
    }
    SalesHistoryAndShiftDialogs(state = state, moneyConfig = moneyConfig, onEvent = onEvent)
}

@Composable
private fun SalesHistoryAndShiftDialogs(
    state: SalesUiState,
    moneyConfig: MoneyFormatConfig,
    onEvent: (SalesUiEvent) -> Unit
) {
    val context = LocalContext.current
    val pdfOutDir = remember(context) { File(context.cacheDir, "receipts") }
    state.selectedSaleDetails?.let { details ->
        if (state.showReturnDialog) {
            ReturnItemsDialog(
                details = details,
                onSubmit = { lines, method, reason -> onEvent(SalesUiEvent.SubmitReturn(lines, method, reason)) },
                onDismiss = { onEvent(SalesUiEvent.SetReturnDialogVisible(false)) }
            )
        } else if (state.showVoidDialog) {
            VoidSaleDialog(
                onConfirm = { reason -> onEvent(SalesUiEvent.SubmitVoid(reason)) },
                onDismiss = { onEvent(SalesUiEvent.SetVoidDialogVisible(false)) }
            )
        } else {
            SaleDetailsDialog(
                details = details,
                shopName = state.shopName,
                moneyConfig = moneyConfig,
                onOpenReturn = { onEvent(SalesUiEvent.SetReturnDialogVisible(true)) },
                onOpenVoid = { onEvent(SalesUiEvent.SetVoidDialogVisible(true)) },
                onPrintThermal = { onEvent(SalesUiEvent.PrintSaleThermal(details)) },
                onPrintPdf = {
                    onEvent(SalesUiEvent.ExportSalePdf(details, ReceiptPdfFormat.THERMAL_80MM, false, pdfOutDir))
                },
                onShareA4Pdf = {
                    onEvent(SalesUiEvent.ExportSalePdf(details, ReceiptPdfFormat.A4_INVOICE, true, pdfOutDir))
                },
                onDismiss = { onEvent(SalesUiEvent.DismissSaleDetails) }
            )
        }
    }
    if (state.showOpenShiftDialog) {
        OpenShiftDialog(
            onConfirm = { cash, note -> onEvent(SalesUiEvent.OpenShift(cash, note)) },
            onDismiss = { onEvent(SalesUiEvent.SetOpenShiftVisible(false)) }
        )
    }
    if (state.showCloseShiftDialog) {
        CloseShiftZReportDialog(
            report = state.shiftSummary,
            moneyConfig = moneyConfig,
            onConfirm = { cash, note -> onEvent(SalesUiEvent.CloseShift(cash, note)) },
            onDismiss = { onEvent(SalesUiEvent.SetCloseShiftVisible(false)) }
        )
    }
    if (state.showCashMovementDialog) {
        CashMovementDialog(
            onConfirm = { cashIn, amt, reason -> onEvent(SalesUiEvent.SubmitCashMovement(cashIn, amt, reason)) },
            onDismiss = { onEvent(SalesUiEvent.SetCashMovementVisible(false)) }
        )
    }
    state.pendingOverride?.let { pending ->
        ManagerOverrideDialog(
            actionTitle = pending.title,
            reason = pending.reason,
            errorMessage = pending.errorMessage,
            onVerifyPin = { pin -> onEvent(SalesUiEvent.SubmitManagerOverride(pin)) },
            onDismiss = { onEvent(SalesUiEvent.DismissManagerOverride) }
        )
    }
}

private fun handlePosKeyShortcuts(
    keyEvent: androidx.compose.ui.input.key.KeyEvent,
    hidBuffer: StringBuilder,
    onEvent: (SalesUiEvent) -> Unit
): Boolean {
    if (keyEvent.type != KeyEventType.KeyUp) return false
    return when (keyEvent.key) {
        Key.F2 -> {
            onEvent(SalesUiEvent.OpenPaymentDialog)
            true
        }
        Key.F3 -> {
            onEvent(SalesUiEvent.SetHoldCartVisible(true))
            true
        }
        Key.Enter -> {
            if (hidBuffer.length >= 4) {
                val scanned = hidBuffer.toString()
                hidBuffer.setLength(0)
                onEvent(SalesUiEvent.SubmitBarcode(scanned))
                true
            } else {
                hidBuffer.setLength(0)
                false
            }
        }
        else -> {
            val cp = keyEvent.utf16CodePoint
            if (cp in 32..126) hidBuffer.append(cp.toChar())
            false
        }
    }
}
