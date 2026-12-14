package com.supperpos.feature.customers

import com.supperpos.core.common.MoneyFormatConfig
import com.supperpos.core.common.MoneyFormatter
import com.supperpos.core.model.Customer
import com.supperpos.core.model.CustomerGroup
import com.supperpos.core.model.CustomerLedgerEntry
import com.supperpos.core.model.LoyaltyTransaction
import com.supperpos.core.model.PaymentMethod
import com.supperpos.core.printing.ReceiptAlign
import com.supperpos.core.printing.ReceiptDocument
import com.supperpos.core.printing.ReceiptElement
import com.supperpos.core.printing.ReceiptTextStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CustomerEditorState(
    val id: String? = null,
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val groupId: String? = null,
    val creditLimitText: String = "0",
    val openingDueText: String = "0"
)

data class CustomersUiState(
    val isLoading: Boolean = true,
    val businessId: String = "",
    val branchId: String = "",
    val deviceId: String = "",
    val currentUserId: String = "",
    val shopName: String = "SupperPOS",
    val currencySymbol: String = "৳",
    val useBanglaDigits: Boolean = false,
    val searchQuery: String = "",
    val selectedGroupId: String? = null,
    val onlyWithDue: Boolean = false,
    val customers: List<Customer> = emptyList(),
    val filteredCustomers: List<Customer> = emptyList(),
    val groups: List<CustomerGroup> = emptyList(),
    val selectedCustomer: Customer? = null,
    val ledgerEntries: List<CustomerLedgerEntry> = emptyList(),
    val loyaltyTransactions: List<LoyaltyTransaction> = emptyList(),
    val editingCustomer: CustomerEditorState? = null,
    val payingCustomer: Customer? = null,
    val loyaltyTargetCustomer: Customer? = null,
    val showAddGroupDialog: Boolean = false,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

data class CustomersCallbacks(
    val onSearchChange: (String) -> Unit = {},
    val onSelectGroup: (String?) -> Unit = {},
    val onToggleDueOnly: (Boolean) -> Unit = {},
    val onOpenAddCustomer: () -> Unit = {},
    val onOpenEditCustomer: (Customer) -> Unit = {},
    val onDismissCustomerDialog: () -> Unit = {},
    val onSaveCustomer: (CustomerEditorState) -> Unit = {},
    val onOpenAddGroup: (Boolean) -> Unit = {},
    val onSaveGroup: (String) -> Unit = {},
    val onOpenCustomerLedger: (Customer) -> Unit = {},
    val onDismissCustomerLedger: () -> Unit = {},
    val onOpenPayDue: (Customer?) -> Unit = {},
    val onSubmitDuePayment: (Customer, String, PaymentMethod, String) -> Unit = { _, _, _, _ -> },
    val onOpenLoyalty: (Customer?) -> Unit = {},
    val onSubmitLoyalty: (Customer, Long, String) -> Unit = { _, _, _ -> },
    val onClearMessages: () -> Unit = {}
)

object CustomerStatementHelper {

    fun buildDueReminderText(shopName: String, customer: Customer, moneyConfig: MoneyFormatConfig): String {
        val dueFormatted = MoneyFormatter.format(customer.currentDue, moneyConfig)
        return "Dear ${customer.name}, your current due balance at $shopName is $dueFormatted. " +
            "প্রিয় ${customer.name}, $shopName-এ আপনার বর্তমান বাকি $dueFormatted। ধন্যবাদ।"
    }

    fun buildStatementDocument(
        shopName: String,
        customer: Customer,
        entries: List<CustomerLedgerEntry>,
        moneyConfig: MoneyFormatConfig
    ): ReceiptDocument {
        val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val elements = mutableListOf<ReceiptElement>(
            ReceiptElement.TextLine(shopName, ReceiptAlign.CENTER, ReceiptTextStyle.DOUBLE_SIZE),
            ReceiptElement.TextLine("Customer Due Statement", ReceiptAlign.CENTER, ReceiptTextStyle.BOLD),
            ReceiptElement.Divider('='),
            ReceiptElement.KeyValueLine("Customer", customer.name, bold = true),
            ReceiptElement.KeyValueLine("Phone", customer.phone.ifBlank { "-" }),
            ReceiptElement.KeyValueLine("Opening Due", MoneyFormatter.format(customer.openingDue, moneyConfig)),
            ReceiptElement.KeyValueLine(
                "Current Due",
                MoneyFormatter.format(customer.currentDue, moneyConfig),
                bold = true
            ),
            ReceiptElement.Divider('-')
        )
        entries.take(40).forEach { entry ->
            elements += ReceiptElement.KeyValueLine(
                "${fmt.format(Date(entry.createdAt))} ${entry.entryType}",
                MoneyFormatter.format(entry.amount, moneyConfig)
            )
        }
        elements += ReceiptElement.Divider('-')
        elements +=
            ReceiptElement.TextLine("Generated offline by SupperPOS", ReceiptAlign.CENTER, ReceiptTextStyle.NORMAL)
        return ReceiptDocument(paperWidthMm = 80, elements = elements, openCashDrawer = false, cutPaper = false)
    }
}
