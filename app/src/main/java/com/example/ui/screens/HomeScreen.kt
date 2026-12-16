package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AccountKind
import com.example.data.model.BankAccount
import com.example.data.model.BankTransaction
import com.example.data.model.formatInr
import com.example.data.model.formatRelativeSyncTime
import com.example.ui.components.AccountBalanceEditDialog
import com.example.ui.components.CategorizeTransactionDialog
import com.example.ui.components.PreSpendAskDialog
import com.example.ui.components.TransactionRowCard
import com.example.ui.components.accountIcon
import com.example.ui.theme.CurrencyCardStyle
import com.example.ui.theme.CurrencyHeroStyle
import com.example.ui.theme.ForestEmerald
import com.example.ui.theme.TealEmerald
import com.example.viewmodel.MoneyUiState
import com.example.viewmodel.SyncBannerState

@Composable
fun HomeScreen(
    state: MoneyUiState.Ready,
    syncState: SyncBannerState,
    userDisplayName: String?,
    onSyncGmailClick: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    onAddAccount: () -> Unit,
    onAskCoachPrompt: (String) -> Unit,
    onTellCoachAboutTx: (BankTransaction) -> Unit,
    onQuickCategorize: (transactionId: String, category: String, note: String?, isCustom: Boolean) -> Unit,
    onUpdateAccountBalance: (accountId: String, balanceInr: Double, creditLimitInr: Double?) -> Unit,
    onOpenAccountInLedger: (accountId: String) -> Unit,
    onSeeAllLedger: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editingAccount by remember { mutableStateOf<BankAccount?>(null) }
    var categorizingTx by remember { mutableStateOf<BankTransaction?>(null) }
    var showPreSpendDialog by remember { mutableStateOf(false) }

    editingAccount?.let { account ->
        AccountBalanceEditDialog(
            account = account,
            onDismiss = { editingAccount = null },
            onSave = { bal, limit -> onUpdateAccountBalance(account.id, bal, limit) },
            onViewLedger = { onOpenAccountInLedger(account.id) }
        )
    }

    categorizingTx?.let { tx ->
        CategorizeTransactionDialog(
            transaction = tx,
            categories = state.settings.categories,
            onDismiss = { categorizingTx = null },
            onSaveCategory = { cat, note, isCustom ->
                onQuickCategorize(tx.id, cat, note, isCustom)
            },
            onAskCoach = { onTellCoachAboutTx(tx) }
        )
    }

    if (showPreSpendDialog) {
        PreSpendAskDialog(
            totalLiquidInr = state.totalLiquidBalanceInr,
            onDismiss = { showPreSpendDialog = false },
            onAskCoach = onAskCoachPrompt
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Editorial Header + Foreground Gmail Sync Pill
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (!userDisplayName.isNullOrBlank()) {
                            "Hi, ${userDisplayName.substringBefore(" ")}"
                        } else {
                            stringResource(R.string.app_name)
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = when {
                            state.hasLegacyGmailAccounts && state.settings.gmailConnected ->
                                formatRelativeSyncTime(state.settings.lastGmailSyncAt)
                            state.hasLegacyGmailAccounts -> "Optional bank-alert import"
                            else -> "Manual tracking works without Gmail"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.hasLegacyGmailAccounts) {
                        FilledTonalButton(
                            onClick = onSyncGmailClick,
                            enabled = !syncState.syncing,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("sync_gmail_button")
                        ) {
                            if (syncState.syncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Sync,
                                    contentDescription = "Sync Gmail",
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.settings.gmailConnected) {
                                    stringResource(R.string.sync_gmail_now)
                                } else {
                                    stringResource(R.string.connect_gmail)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    IconButton(
                        onClick = onSignOutClick,
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign out",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2. Sync Status / Error Banner
        item(key = "sync_banner") {
            AnimatedVisibility(visible = syncState.syncing || syncState.statusMessage != null || syncState.errorMessage != null) {
                val isError = syncState.errorMessage != null
                Surface(
                    color = if (isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MarkEmailRead,
                            contentDescription = "Gmail Sync Status",
                            tint = if (isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = syncState.errorMessage ?: syncState.statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. Hero Wealth Card (Total Liquid Balance + Pre-Spend Action)
        item(key = "hero_wealth") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(ForestEmerald, TealEmerald)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.total_liquid_balance),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.82f)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = formatInr(state.totalLiquidBalanceInr),
                                    style = CurrencyHeroStyle,
                                    color = Color.White
                                )
                            }

                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "Month Spend",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = formatInr(state.currentMonthSpendInr),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HeroStatPill(
                                label = "Card Due",
                                value = formatInr(state.creditCardDueInr),
                                modifier = Modifier.weight(1f)
                            )
                            HeroStatPill(
                                label = "Est. Savings",
                                value = formatInr(state.estimatedMonthlySavingsInr),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showPreSpendDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFAF8F3),
                                    contentColor = ForestEmerald
                                ),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .testTag("ask_before_spending_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = "Ask before spending",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.ask_before_spending),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = onOpenQuickAdd,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .testTag("home_quick_add_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (state.accounts.isEmpty()) "Add account" else "Add entry",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Accounts
        item(key = "accounts_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your accounts",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (state.accounts.isEmpty()) {
                            "Add a bank account, card, or cash wallet to get started."
                        } else {
                            "Tap an account to edit its balance or view its ledger."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "add_account") {
            val description = if (state.accounts.isEmpty()) "Add your first account" else "Add another account"
            FilledTonalButton(
                onClick = onAddAccount,
                modifier = Modifier.fillMaxWidth().testTag("add_account_button")
            ) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(description)
            }
        }

        item(key = "accounts_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val pairs = state.accounts.chunked(2)
                pairs.forEach { rowAccounts ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowAccounts.forEach { account ->
                            BankAccountBalanceCard(
                                account = account,
                                onClick = { editingAccount = account },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 5. "Ye Kaha Gya?" Interactive Categorization Queue
        if (state.pendingClarifications.isNotEmpty()) {
            item(key = "clarify_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${stringResource(R.string.needs_your_input)} (${state.pendingClarifications.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tap chip to sort",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            items(
                items = state.pendingClarifications.take(4),
                key = { "clarify_${it.id}" }
            ) { tx ->
                ClarificationNudgeCard(
                    transaction = tx,
                    quickCategories = state.settings.categories.take(6),
                    onSelectCategory = { cat -> onQuickCategorize(tx.id, cat, null, false) },
                    onMoreCategories = { categorizingTx = tx },
                    onTellCoach = { onTellCoachAboutTx(tx) }
                )
            }
        }

        // 6. Recent Activity Section
        item(key = "recent_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Transactions",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (state.transactions.isNotEmpty()) {
                    TextButton(onClick = onSeeAllLedger) {
                        Text("See all")
                    }
                }
            }
        }

        if (state.transactions.isEmpty()) {
            item(key = "empty_recent") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MarkEmailRead,
                            contentDescription = "No transactions yet",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "No bank alerts synced yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state.accounts.isEmpty()) {
                                "Add your first account to start logging income or spending."
                            } else {
                                "Add an entry manually, or use optional email import for supported alerts."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(
                items = state.transactions.take(5),
                key = { "recent_${it.id}" }
            ) { tx ->
                TransactionRowCard(
                    transaction = tx,
                    onClick = { categorizingTx = tx }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun HeroStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.13f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun BankAccountBalanceCard(
    account: BankAccount,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val isCc = account.kind() == AccountKind.CREDIT_CARD

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("account_card_${account.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = accountIcon(account.kind()),
                            contentDescription = account.accountName,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = account.accountName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit ${account.accountName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(14.dp)
                )
            }

            Column {
                Text(
                    text = formatInr(account.balanceInr),
                    style = CurrencyCardStyle,
                    color = if (isCc && account.balanceInr > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isCc) {
                        if (account.creditLimitInr > 0) "Due • Limit ${formatInr(account.creditLimitInr)}" else "Due • No limit set"
                    } else {
                        account.bankName.takeIf { it.isNotBlank() && account.kind() != AccountKind.CASH }
                            ?.let { "${account.kind().label} • $it" } ?: account.kind().label
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ClarificationNudgeCard(
    transaction: BankTransaction,
    quickCategories: List<String>,
    onSelectCategory: (String) -> Unit,
    onMoreCategories: () -> Unit,
    onTellCoach: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("clarify_card_${transaction.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = transaction.clarificationPrompt.ifBlank {
                            "Ye ${formatInr(transaction.amountInr)} ka kharcha kaha gya?"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${transaction.merchant} • ${transaction.accountName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatInr(transaction.amountInr),
                    style = CurrencyCardStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(quickCategories) { cat ->
                    SuggestionChip(
                        onClick = { onSelectCategory(cat) },
                        label = { Text(cat, style = MaterialTheme.typography.labelMedium) }
                    )
                }
                item {
                    SuggestionChip(
                        onClick = onMoreCategories,
                        label = { Text("+ Custom", style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onTellCoach,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QuestionAnswer,
                        contentDescription = "Tell Coach",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tell Coach in Hinglish")
                }
            }
        }
    }
}
