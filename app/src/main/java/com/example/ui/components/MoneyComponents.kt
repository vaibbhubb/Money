package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountKind
import com.example.data.model.BankAccount
import com.example.data.model.BankTransaction
import com.example.data.model.CoachVerdict
import com.example.data.model.TransactionDirection
import com.example.data.model.TransactionSource
import com.example.data.model.formatInr
import com.example.data.model.formatShortDate
import com.example.ui.theme.CurrencyRowStyle
import com.example.ui.theme.JadeHighlight
import com.example.ui.theme.KotakCrimson
import com.example.ui.theme.PnbMaroon
import com.example.ui.theme.SlicePlum
import com.example.ui.theme.TerracottaSpend
import com.example.ui.theme.WarmAmberAlert

fun bankAccentColor(bankName: String): Color = when {
    bankName.contains("Kotak", ignoreCase = true) -> KotakCrimson
    bankName.contains("Slice", ignoreCase = true) -> SlicePlum
    bankName.contains("Punjab", ignoreCase = true) || bankName.contains("PNB", ignoreCase = true) -> PnbMaroon
    else -> JadeHighlight
}

fun accountIcon(kind: AccountKind): ImageVector = when (kind) {
    AccountKind.CREDIT_CARD -> Icons.Rounded.CreditCard
    AccountKind.BANK -> Icons.Rounded.AccountBalanceWallet
    AccountKind.SAVINGS -> Icons.Rounded.AccountBalance
}

fun categoryIcon(category: String): ImageVector = when (category.lowercase()) {
    "skin care", "skincare" -> Icons.Rounded.Spa
    "gym", "fitness" -> Icons.Rounded.FitnessCenter
    "food & dining", "food", "dining" -> Icons.Rounded.Restaurant
    "groceries" -> Icons.Rounded.ShoppingBasket
    "bills & recharges", "bills" -> Icons.Rounded.ReceiptLong
    "shopping" -> Icons.Rounded.ShoppingBag
    "travel", "transport" -> Icons.Rounded.DirectionsCar
    "health", "medical" -> Icons.Rounded.MedicalServices
    "subscriptions" -> Icons.Rounded.Subscriptions
    "transfer", "transfers" -> Icons.Rounded.SwapHoriz
    "salary & income", "salary", "income" -> Icons.Rounded.Savings
    "uncategorized" -> Icons.Rounded.HelpOutline
    else -> Icons.Rounded.Paid
}

@Composable
fun VerdictBadge(
    verdict: CoachVerdict,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon) = when (verdict) {
        CoachVerdict.GOOD_TO_GO -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Rounded.CheckCircle
        )
        CoachVerdict.CAUTION -> Triple(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            Icons.Rounded.WarningAmber
        )
        CoachVerdict.HOLD_OFF -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.WarningAmber
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = verdict.badgeLabel,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = verdict.badgeLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}

@Composable
fun TransactionRowCard(
    transaction: BankTransaction,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isDebit = transaction.txDirection() == TransactionDirection.DEBIT
    val amountColor = if (isDebit) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.primary
    }
    val amountPrefix = if (isDebit) "-" else "+"
    val needsHelp = transaction.needsClarification ||
        transaction.category.equals("Uncategorized", ignoreCase = true)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (needsHelp) {
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (needsHelp) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(transaction.category),
                    contentDescription = transaction.category,
                    tint = if (needsHelp) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = transaction.merchant,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(bankAccentColor(transaction.bankName))
                    )
                    Text(
                        text = "${transaction.accountName} • ${transaction.category}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (needsHelp) {
                            WarmAmberAlert
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (transaction.userNote.isNotBlank()) {
                    Text(
                        text = transaction.userNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = buildString {
                        append(formatShortDate(transaction.occurredAtMillis))
                        if (transaction.txSource() == TransactionSource.GMAIL) {
                            append(" • Gmail")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$amountPrefix${formatInr(transaction.amountInr)}",
                    style = CurrencyRowStyle,
                    color = amountColor
                )
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete transaction",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AccountBalanceEditDialog(
    account: BankAccount,
    onDismiss: () -> Unit,
    onSave: (balanceInr: Double, creditLimitInr: Double?) -> Unit,
    onViewLedger: (() -> Unit)? = null
) {
    val isCreditCard = account.kind() == AccountKind.CREDIT_CARD
    var balanceText by remember(account.id) {
        mutableStateOf(
            formatMoneyInput(account.balanceInr)
        )
    }
    var limitText by remember(account.id) {
        mutableStateOf(
            formatMoneyInput(account.creditLimitInr)
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = account.accountName,
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${account.bankName} • ${account.alertChannel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = {
                        balanceText = it
                        errorMsg = null
                    },
                    label = {
                        Text(if (isCreditCard) "Current Unbilled Due (₹)" else "Current Balance (₹)")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_balance_input")
                )

                if (isCreditCard) {
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = {
                            limitText = it
                            errorMsg = null
                        },
                        label = { Text("Credit Card Limit (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (onViewLedger != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onViewLedger()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View ${account.accountName} Transactions")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedBalance = parseMoneyInput(balanceText, allowNegative = true)
                    if (parsedBalance == null) {
                        errorMsg = "Enter a valid rupee amount."
                        return@Button
                    }
                    val parsedLimit = if (isCreditCard) parseMoneyInput(limitText) else null
                    if (isCreditCard && parsedLimit == null) {
                        errorMsg = "Enter a valid credit limit of ₹0 or more."
                        return@Button
                    }
                    onSave(parsedBalance, parsedLimit)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_account_balance_button")
            ) {
                Text("Save Balance")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorizeTransactionDialog(
    transaction: BankTransaction,
    categories: List<String>,
    onDismiss: () -> Unit,
    onSaveCategory: (category: String, note: String, isCustom: Boolean) -> Unit,
    onAskCoach: () -> Unit
) {
    var selectedCategory by remember(transaction.id) {
        mutableStateOf(
            if (transaction.category.equals("Uncategorized", ignoreCase = true)) {
                categories.firstOrNull() ?: "Skin Care"
            } else {
                transaction.category
            }
        )
    }
    var customCategory by remember { mutableStateOf("") }
    var noteText by remember(transaction.id) { mutableStateOf(transaction.userNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = "Ye ${formatInr(transaction.amountInr)} kaha gya?",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "${transaction.merchant} • ${transaction.accountName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val selected = customCategory.isBlank() && selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedCategory = cat
                                customCategory = ""
                            },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = customCategory,
                    onValueChange = { customCategory = it },
                    label = { Text("Or new category (e.g., Pet Care, Gifts)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Short note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                TextButton(
                    onClick = {
                        onDismiss()
                        onAskCoach()
                    },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Tell Coach",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Explain to Hinglish Coach instead")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val isCustom = customCategory.trim().isNotEmpty()
                    val finalCat = if (isCustom) customCategory.trim() else selectedCategory
                    onSaveCategory(finalCat, noteText.trim(), isCustom)
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_category_button")
            ) {
                Text("Save Category")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun PreSpendAskDialog(
    totalLiquidInr: Double,
    onDismiss: () -> Unit,
    onAskCoach: (prompt: String) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var itemText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Kharcha karne se pehle pucho",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Current liquid balance: ${formatInr(totalLiquidInr)}. Enter what you plan to buy and Coach will check if it's Good to Go!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Amount to spend (₹)") },
                    placeholder = { Text("e.g. 1700") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prespend_amount_input")
                )
                OutlinedTextField(
                    value = itemText,
                    onValueChange = { itemText = it },
                    label = { Text("Kis cheez ke liye? (Item / Category)") },
                    placeholder = { Text("e.g. Skin care serum, Gym shoes") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prespend_item_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull()
                    val prompt = when {
                        amt != null && itemText.isNotBlank() ->
                            "Mera current balance kitna hai? Kya ₹${amt.toLong()} ${itemText.trim()} pe spend karna good to go hai?"
                        amt != null ->
                            "Mera current balance kitna hai? Kya ₹${amt.toLong()} spend karna good to go hai?"
                        else ->
                            "Mera current balance kitna hai across Kotak, Slice aur PNB? Abhi kitna safe hai spend karna?"
                    }
                    onDismiss()
                    onAskCoach(prompt)
                },
                modifier = Modifier.testTag("prespend_submit_button")
            ) {
                Text("Check with Coach")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddAndPasteSheet(
    accounts: List<BankAccount>,
    categories: List<String>,
    onDismiss: () -> Unit,
    onParsePastedEmail: (String, (Boolean, String) -> Unit) -> Unit,
    onAddManual: (
        account: BankAccount,
        amountInr: Double,
        direction: TransactionDirection,
        merchant: String,
        category: String,
        note: String,
        onDone: (Boolean, String) -> Unit
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }

    // Paste Email State
    var rawEmailText by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var sheetError by remember { mutableStateOf<String?>(null) }

    // Manual Entry State
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf(TransactionDirection.DEBIT) }
    var merchantText by remember { mutableStateOf("") }
    var selectedCategory by remember(categories) { mutableStateOf("Uncategorized") }
    var noteText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Log Transaction or Parse Bank Email",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0; sheetError = null },
                    text = { Text("Paste Bank Email") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1; sheetError = null },
                    text = { Text("Manual Entry") }
                )
            }

            if (sheetError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = sheetError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (selectedTab == 0) {
                Text(
                    text = "Paste any Kotak, Slice, or Punjab National Bank email alert below. Gemini extracts the bank account, amount, balance, and asks if a category is unclear.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = rawEmailText,
                    onValueChange = { rawEmailText = it; sheetError = null },
                    label = { Text("Bank email alert text") },
                    placeholder = {
                        Text("e.g. INR 1,700.00 debited from your PNB A/c XX4321 via UPI to VPA... Avl Bal INR 24,300")
                    },
                    minLines = 4,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_email_input")
                )

                Button(
                    onClick = {
                        isProcessing = true
                        sheetError = null
                        onParsePastedEmail(rawEmailText) { ok, msg ->
                            isProcessing = false
                            if (ok) onDismiss() else sheetError = msg
                        }
                    },
                    enabled = !isProcessing && rawEmailText.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("parse_pasted_email_button")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Parsing with Gemini...")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Parse with Gemini",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Parse & Save Alert")
                    }
                }
            } else {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = direction == TransactionDirection.DEBIT,
                        onClick = { direction = TransactionDirection.DEBIT },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("Expense (Debit)") }
                    )
                    SegmentedButton(
                        selected = direction == TransactionDirection.CREDIT,
                        onClick = { direction = TransactionDirection.CREDIT },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("Income (Credit)") }
                    )
                }

                Text(
                    text = "Select Bank Account",
                    style = MaterialTheme.typography.labelLarge
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(accounts, key = { it.id }) { acc ->
                        FilterChip(
                            selected = selectedAccountId == acc.id,
                            onClick = {
                                selectedAccountId = acc.id
                                sheetError = null
                            },
                            label = { Text(acc.accountName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; sheetError = null },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_amount_input")
                )

                OutlinedTextField(
                    value = merchantText,
                    onValueChange = { merchantText = it },
                    label = { Text("Merchant / Payee") },
                    placeholder = { Text("e.g. Nykaa, Cult.fit, UPI Transfer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Category (leave Uncategorized to test 'Ye Kaha Gya?')",
                    style = MaterialTheme.typography.labelLarge
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val allChoices = listOf("Uncategorized") + categories
                    items(allChoices) { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val acc = accounts.firstOrNull { it.id == selectedAccountId }
                        val amt = parseMoneyInput(amountText)
                        if (acc == null) {
                            sheetError = "Select a bank account."
                            return@Button
                        }
                        if (amt == null || amt <= 0.0) {
                            sheetError = "Enter a valid amount greater than ₹0."
                            return@Button
                        }
                        isProcessing = true
                        sheetError = null
                        onAddManual(
                            acc,
                            amt,
                            direction,
                            merchantText.trim(),
                            selectedCategory,
                            noteText.trim()
                        ) { ok, msg ->
                            isProcessing = false
                            if (ok) onDismiss() else sheetError = msg
                        }
                    },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (direction == TransactionDirection.DEBIT) {
                            TerracottaSpend
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("save_manual_tx_button")
                ) {
                    Text(if (isProcessing) "Saving..." else "Save Transaction")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
