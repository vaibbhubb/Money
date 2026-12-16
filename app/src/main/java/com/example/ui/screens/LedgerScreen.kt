package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountKind
import com.example.data.model.BankAccount
import com.example.data.model.BankTransaction
import com.example.data.model.formatInr
import com.example.ui.components.AccountBalanceEditDialog
import com.example.ui.components.CategorizeTransactionDialog
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.CurrencyCardStyle
import com.example.viewmodel.MoneyUiState

@Composable
fun LedgerScreen(
    state: MoneyUiState.Ready,
    selectedAccountId: String?,
    onSelectAccountFilter: (String?) -> Unit,
    onOpenQuickAdd: () -> Unit,
    onCategorizeTransaction: (transactionId: String, category: String, note: String?, isCustom: Boolean) -> Unit,
    onTellCoachAboutTx: (BankTransaction) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onUpdateAccountBalance: (accountId: String, balanceInr: Double, creditLimitInr: Double?) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var categorizingTx by remember { mutableStateOf<BankTransaction?>(null) }
    var editingAccount by remember { mutableStateOf<BankAccount?>(null) }
    var pendingDelete by remember { mutableStateOf<BankTransaction?>(null) }

    val selectedAccount = remember(state.accounts, selectedAccountId) {
        state.accounts.firstOrNull { it.id == selectedAccountId }
    }

    val filteredTransactions = remember(state.transactions, selectedAccountId, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        state.transactions.filter { tx ->
            val matchAccount = selectedAccountId == null || tx.accountId == selectedAccountId
            val matchCat = when (selectedCategory) {
                null -> true
                "Uncategorized" -> tx.needsClarification || tx.category.equals("Uncategorized", ignoreCase = true)
                else -> tx.category.equals(selectedCategory, ignoreCase = true)
            }
            val matchQuery = q.isEmpty() ||
                tx.merchant.lowercase().contains(q) ||
                tx.category.lowercase().contains(q) ||
                tx.accountName.lowercase().contains(q) ||
                tx.userNote.lowercase().contains(q)
            matchAccount && matchCat && matchQuery
        }
    }

    pendingDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete transaction?") },
            text = { Text("Remove ${formatInr(tx.amountInr)} for ${tx.merchant} from your ledger?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDeleteTransaction(tx.id)
                    }
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    categorizingTx?.let { tx ->
        CategorizeTransactionDialog(
            transaction = tx,
            categories = state.settings.categories,
            onDismiss = { categorizingTx = null },
            onSaveCategory = { cat, note, isCustom ->
                onCategorizeTransaction(tx.id, cat, note, isCustom)
            },
            onAskCoach = { onTellCoachAboutTx(tx) }
        )
    }

    editingAccount?.let { acc ->
        AccountBalanceEditDialog(
            account = acc,
            onDismiss = { editingAccount = null },
            onSave = { bal, limit -> onUpdateAccountBalance(acc.id, bal, limit) }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "ledger_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Accounts & Ledger",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${filteredTransactions.size} transaction(s) shown",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = onOpenQuickAdd,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("ledger_quick_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add transaction",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (state.accounts.isEmpty()) "Add account" else "Add entry")
                }
            }
        }

        // Bank Account Filter Chips
        item(key = "account_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "all_accounts") {
                    FilterChip(
                        selected = selectedAccountId == null,
                        onClick = { onSelectAccountFilter(null) },
                        label = { Text("All Accounts (${state.accounts.size})") }
                    )
                }
                items(state.accounts, key = { it.id }) { acc ->
                    FilterChip(
                        selected = selectedAccountId == acc.id,
                        onClick = { onSelectAccountFilter(acc.id) },
                        label = { Text("${acc.accountName} • ${formatInr(acc.balanceInr)}") }
                    )
                }
            }
        }

        // Selected Account Detail Card (with quick Edit Balance)
        if (selectedAccount != null) {
            item(key = "selected_account_banner") {
                val isCc = selectedAccount.kind() == AccountKind.CREDIT_CARD
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedAccount.accountName} (${selectedAccount.bankName})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatInr(selectedAccount.balanceInr),
                                style = CurrencyCardStyle,
                                color = if (isCc && selectedAccount.balanceInr > 0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                            Text(
                                text = if (isCc) {
                                    if (selectedAccount.creditLimitInr > 0) "Unbilled due • Limit ${formatInr(selectedAccount.creditLimitInr)}" else "Unbilled due • No limit set"
                                } else {
                                    "${selectedAccount.kind().label} • ${selectedAccount.alertChannel}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        TextButton(onClick = { editingAccount = selectedAccount }) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Update balance",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit")
                        }
                    }
                }
            }
        }

        // Search Input
        item(key = "search_bar") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search merchants, accounts, or categories") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search ledger"
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ledger_search_input")
            )
        }

        // Category Filter Chips
        item(key = "category_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "cat_all") {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All Categories") }
                    )
                }
                item(key = "cat_uncat") {
                    FilterChip(
                        selected = selectedCategory == "Uncategorized",
                        onClick = {
                            selectedCategory = if (selectedCategory == "Uncategorized") null else "Uncategorized"
                        },
                        label = { Text("Needs Input (${state.pendingClarifications.size})") }
                    )
                }
                items(state.settings.categories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = {
                            selectedCategory = if (selectedCategory == cat) null else cat
                        },
                        label = { Text(cat) }
                    )
                }
            }
        }

        if (filteredTransactions.isEmpty()) {
            item(key = "empty_ledger") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No matching transactions",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (state.accounts.isEmpty()) {
                                "Add an account to start logging transactions."
                            } else {
                                "Change your filters or add a transaction."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredTransactions, key = { it.id }) { tx ->
                TransactionRowCard(
                    transaction = tx,
                    onClick = { categorizingTx = tx },
                    onDelete = { pendingDelete = tx }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
