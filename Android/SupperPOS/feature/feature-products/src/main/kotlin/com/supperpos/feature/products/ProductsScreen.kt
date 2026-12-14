package com.supperpos.feature.products

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.Brand
import com.supperpos.core.model.Category
import com.supperpos.core.model.Product
import com.supperpos.core.model.UnitOfMeasure
import com.supperpos.core.printing.LabelPaperFormat
import com.supperpos.core.ui.component.ManagerOverrideDialog
import kotlinx.coroutines.launch

const val PRODUCTS_ROUTE = "products"

@Composable
fun ProductsScreen(modifier: Modifier = Modifier, viewModel: ProductsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    ProductsScreenContent(
        state = state,
        onEvent = viewModel::onEvent,
        onExportPayload = { kind ->
            scope.launch {
                val bytes = viewModel.buildExportPayload(kind) ?: return@launch
                ProductFileActions.shareBytes(
                    context = context,
                    fileName = kind.fileName,
                    mimeType = kind.mimeType,
                    bytes = bytes,
                    chooserTitle = kind.fileName
                )
            }
        },
        onPrintLabels = { items, format, launchPrint ->
            viewModel.printBarcodeLabels(
                context = context,
                selections = items,
                format = format,
                launchSystemPrint = launchPrint,
                shareTitle = "SupperPOS Barcode Labels"
            )
        },
        modifier = modifier
    )
}

@Composable
fun ProductsScreenContent(
    state: ProductsUiState,
    onEvent: (ProductsUiEvent) -> Unit,
    onExportPayload: (ExportPayloadKind) -> Unit,
    onPrintLabels: (List<Pair<Product, Int>>, LabelPaperFormat, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.snackbarMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onEvent(ProductsUiEvent.ClearMessages)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (state.selectedTab) {
                        ProductsTab.PRODUCTS -> onEvent(ProductsUiEvent.OpenNewProduct)
                        ProductsTab.CATEGORIES -> onEvent(ProductsUiEvent.OpenCategoryEditor(null))
                        ProductsTab.UNITS_AND_BRANDS -> onEvent(ProductsUiEvent.OpenUnitEditor(null))
                    }
                },
                modifier = Modifier.testTag("fab_products_add")
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.products_add_product))
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            ProductsHeaderBar(state = state, onEvent = onEvent)
            ProductsTabBar(selectedTab = state.selectedTab, onSelect = { onEvent(ProductsUiEvent.SelectTab(it)) })
            when (state.selectedTab) {
                ProductsTab.PRODUCTS -> ProductsCatalogPane(state = state, onEvent = onEvent)
                ProductsTab.CATEGORIES -> CategoriesListPane(
                    categories = state.categories,
                    onEdit = { onEvent(ProductsUiEvent.OpenCategoryEditor(it)) },
                    onDelete = { onEvent(ProductsUiEvent.RequestDeleteCategory(it)) }
                )
                ProductsTab.UNITS_AND_BRANDS -> UnitsAndBrandsPane(
                    units = state.units,
                    brands = state.brands,
                    onAddUnit = { onEvent(ProductsUiEvent.OpenUnitEditor(null)) },
                    onEditUnit = { onEvent(ProductsUiEvent.OpenUnitEditor(it)) },
                    onAddBrand = { onEvent(ProductsUiEvent.OpenBrandEditor(null)) },
                    onEditBrand = { onEvent(ProductsUiEvent.OpenBrandEditor(it)) }
                )
            }
        }
    }

    ProductsScreenDialogs(
        state = state,
        onEvent = onEvent,
        onExportPayload = onExportPayload,
        onPrintLabels = onPrintLabels
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductsHeaderBar(state: ProductsUiState, onEvent: (ProductsUiEvent) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.feature_products_title), style = MaterialTheme.typography.titleLarge)
            Text(
                "${state.allProducts.size} items · ${state.categories.size} categories",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onEvent(ProductsUiEvent.SetImportExportVisible(true)) }) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.products_import_export))
            }
            OutlinedButton(onClick = { onEvent(ProductsUiEvent.SetLabelPrintVisible(true)) }) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.products_print_labels))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductsTabBar(selectedTab: ProductsTab, onSelect: (ProductsTab) -> Unit) {
    PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
        Tab(
            selected = selectedTab == ProductsTab.PRODUCTS,
            onClick = { onSelect(ProductsTab.PRODUCTS) },
            text = { Text(stringResource(R.string.products_tab_products)) }
        )
        Tab(
            selected = selectedTab == ProductsTab.CATEGORIES,
            onClick = { onSelect(ProductsTab.CATEGORIES) },
            text = { Text(stringResource(R.string.products_tab_categories)) }
        )
        Tab(
            selected = selectedTab == ProductsTab.UNITS_AND_BRANDS,
            onClick = { onSelect(ProductsTab.UNITS_AND_BRANDS) },
            text = { Text(stringResource(R.string.products_tab_units_brands)) }
        )
    }
}

@Composable
private fun ProductsCatalogPane(state: ProductsUiState, onEvent: (ProductsUiEvent) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { onEvent(ProductsUiEvent.SearchChanged(it)) },
            placeholder = { Text(stringResource(R.string.products_search_hint)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onEvent(ProductsUiEvent.SearchChanged("")) }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("products_search_field")
        )
        ProductsFilterStrip(state = state, onEvent = onEvent)

        if (state.filteredProducts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.products_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val categoryById = state.categories.associateBy { it.id }
            val unitById = state.units.associateBy { it.id }
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.filteredProducts, key = { it.id }) { product ->
                    ProductListItemCard(
                        product = product,
                        categoryName = categoryById[product.categoryId]?.nameEn,
                        unitShort = unitById[product.unitId]?.shortName ?: "pcs",
                        currencySymbol = state.currencySymbol,
                        useBanglaDigits = state.useBanglaDigits,
                        onEdit = { onEvent(ProductsUiEvent.OpenEditProduct(product)) },
                        onDelete = { onEvent(ProductsUiEvent.RequestDeleteProduct(product)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductsFilterStrip(state: ProductsUiState, onEvent: (ProductsUiEvent) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = state.stockFilter == ProductStockFilter.ALL && state.selectedCategoryId == null,
                onClick = {
                    onEvent(ProductsUiEvent.SelectStockFilter(ProductStockFilter.ALL))
                    onEvent(ProductsUiEvent.SelectCategoryFilter(null))
                },
                label = { Text(stringResource(R.string.products_filter_all)) }
            )
        }
        item {
            FilterChip(
                selected = state.stockFilter == ProductStockFilter.LOW_STOCK,
                onClick = {
                    val next = if (state.stockFilter == ProductStockFilter.LOW_STOCK) {
                        ProductStockFilter.ALL
                    } else {
                        ProductStockFilter.LOW_STOCK
                    }
                    onEvent(ProductsUiEvent.SelectStockFilter(next))
                },
                label = { Text(stringResource(R.string.products_filter_low_stock)) }
            )
        }
        item {
            AssistChip(
                onClick = {
                    val orders = ProductSortOrder.entries
                    val nextOrder = orders[(state.sortOrder.ordinal + 1) % orders.size]
                    onEvent(ProductsUiEvent.SelectSortOrder(nextOrder))
                },
                label = {
                    Text(
                        stringResource(
                            when (state.sortOrder) {
                                ProductSortOrder.NAME_ASC -> R.string.products_sort_name
                                ProductSortOrder.PRICE_DESC -> R.string.products_sort_price
                                ProductSortOrder.STOCK_ASC -> R.string.products_sort_stock
                            }
                        )
                    )
                }
            )
        }
        items(state.categories, key = { it.id }) { cat ->
            FilterChip(
                selected = state.selectedCategoryId == cat.id,
                onClick = {
                    val target = if (state.selectedCategoryId == cat.id) null else cat.id
                    onEvent(ProductsUiEvent.SelectCategoryFilter(target))
                },
                label = { Text(cat.nameEn) }
            )
        }
    }
}

@Composable
private fun ProductListItemCard(
    product: Product,
    categoryName: String?,
    unitShort: String,
    currencySymbol: String,
    useBanglaDigits: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val lowStock = product.trackStock && product.currentStock <= product.lowStockAlertLevel
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("product_card_${product.sku}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProductThumbnail(imageUri = product.imageUri, contentDescription = product.nameEn)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = product.nameEn,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (product.nameBn.isNotBlank()) {
                    Text(
                        text = product.nameBn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                val meta = listOfNotNull(
                    product.sku,
                    categoryName,
                    product.primaryBarcode.takeIf { it.isNotBlank() }
                )
                Text(
                    text = meta.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                val stockText = if (product.trackStock) "${product.currentStock} $unitShort" else "Unlimited"
                Text(
                    text = stockText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (lowStock) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = MoneyFormatter.format(
                        money = product.sellingPrice,
                        config = MoneyFormatConfig(
                            currencySymbol = currencySymbol,
                            useBanglaDigits = useBanglaDigits
                        )
                    ),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit ${product.nameEn}")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete ${product.nameEn}")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductThumbnail(imageUri: String?, contentDescription: String) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (!imageUri.isNullOrBlank()) {
            AsyncImage(
                model = imageUri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(52.dp)
            )
        } else {
            Icon(Icons.Default.Inventory2, contentDescription = null)
        }
    }
}

@Composable
private fun CategoriesListPane(categories: List<Category>, onEdit: (Category) -> Unit, onDelete: (Category) -> Unit) {
    if (categories.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.products_categories_empty))
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(categories, key = { it.id }) { category ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(category.nameEn, style = MaterialTheme.typography.titleMedium)
                        if (category.nameBn.isNotBlank()) {
                            Text(category.nameBn, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row {
                        IconButton(onClick = { onEdit(category) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit ${category.nameEn}")
                        }
                        IconButton(onClick = { onDelete(category) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete ${category.nameEn}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitsAndBrandsPane(
    units: List<UnitOfMeasure>,
    brands: List<Brand>,
    onAddUnit: () -> Unit,
    onEditUnit: (UnitOfMeasure) -> Unit,
    onAddBrand: () -> Unit,
    onEditBrand: (Brand) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Units of Measure", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onAddUnit) { Text(stringResource(R.string.products_add_unit)) }
            }
        }
        items(units, key = { it.id }) { unit ->
            Card(modifier = Modifier.fillMaxWidth().clickable { onEditUnit(unit) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${unit.name} (${unit.shortName})", style = MaterialTheme.typography.bodyLarge)
                    Text(if (unit.allowDecimal) "Decimal" else "Whole")
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Brands", style = MaterialTheme.typography.titleMedium)
                Button(onClick = onAddBrand) { Text(stringResource(R.string.products_add_brand)) }
            }
        }
        items(brands, key = { it.id }) { brand ->
            Card(modifier = Modifier.fillMaxWidth().clickable { onEditBrand(brand) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(brand.name, style = MaterialTheme.typography.bodyLarge)
                    Text(if (brand.isActive) "Active" else "Inactive")
                }
            }
        }
    }
}

@Composable
private fun ProductsScreenDialogs(
    state: ProductsUiState,
    onEvent: (ProductsUiEvent) -> Unit,
    onExportPayload: (ExportPayloadKind) -> Unit,
    onPrintLabels: (List<Pair<Product, Int>>, LabelPaperFormat, Boolean) -> Unit
) {
    state.editorDraft?.let { draft ->
        ProductEditorDialog(state = state, draft = draft, onEvent = onEvent)
    }
    if (state.showCategoryDialog) {
        CategoryEditorDialog(
            initial = state.editingCategory,
            onDismiss = { onEvent(ProductsUiEvent.DismissCategoryEditor) },
            onSave = { id, en, bn, order -> onEvent(ProductsUiEvent.SaveCategory(id, en, bn, order)) }
        )
    }
    if (state.showUnitDialog) {
        UnitEditorDialog(
            initial = state.editingUnit,
            onDismiss = { onEvent(ProductsUiEvent.DismissUnitEditor) },
            onSave = { id, name, shortName, allowDecimal ->
                onEvent(ProductsUiEvent.SaveUnit(id, name, shortName, allowDecimal))
            }
        )
    }
    if (state.showBrandDialog) {
        BrandEditorDialog(
            initial = state.editingBrand,
            onDismiss = { onEvent(ProductsUiEvent.DismissBrandEditor) },
            onSave = { id, name, active -> onEvent(ProductsUiEvent.SaveBrand(id, name, active)) }
        )
    }
    if (state.showImportExportDialog) {
        ImportExportDialog(
            importResult = state.importResult,
            onExport = onExportPayload,
            onImportBytes = { bytes, isXlsx ->
                if (isXlsx) {
                    onEvent(ProductsUiEvent.ImportXlsx(bytes))
                } else {
                    onEvent(ProductsUiEvent.ImportCsv(bytes.toString(Charsets.UTF_8)))
                }
            },
            onDismiss = { onEvent(ProductsUiEvent.SetImportExportVisible(false)) }
        )
    }
    if (state.showLabelPrintDialog) {
        LabelPrintDialog(
            products = state.filteredProducts,
            onPrint = onPrintLabels,
            onDismiss = { onEvent(ProductsUiEvent.SetLabelPrintVisible(false)) }
        )
    }
    state.pendingDeleteProduct?.let { product ->
        DeleteConfirmDialog(
            itemName = product.nameEn,
            onConfirm = { onEvent(ProductsUiEvent.ConfirmDeleteProduct) },
            onDismiss = { onEvent(ProductsUiEvent.DismissDeleteProduct) }
        )
    }
    state.pendingDeleteCategory?.let { category ->
        DeleteConfirmDialog(
            itemName = category.nameEn,
            onConfirm = { onEvent(ProductsUiEvent.ConfirmDeleteCategory) },
            onDismiss = { onEvent(ProductsUiEvent.DismissDeleteCategory) }
        )
    }
    state.pendingOverride?.let { pending ->
        ManagerOverrideDialog(
            actionTitle = pending.title,
            reason = pending.reason,
            errorMessage = pending.errorMessage,
            onVerifyPin = { pin -> onEvent(ProductsUiEvent.SubmitManagerOverride(pin)) },
            onDismiss = { onEvent(ProductsUiEvent.DismissManagerOverride) }
        )
    }
}

@Composable
private fun DeleteConfirmDialog(itemName: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.products_confirm_delete_title)) },
        text = { Text(stringResource(R.string.products_confirm_delete_msg, itemName)) },
        confirmButton = {
            Button(onClick = onConfirm) { Text(stringResource(R.string.products_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.products_cancel)) }
        }
    )
}
