package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountKind
import com.example.data.model.formatInr
import com.example.ui.components.categoryIcon
import com.example.ui.theme.CurrencyCardStyle
import com.example.ui.theme.CurrencyRowStyle
import com.example.ui.theme.JadeHighlight
import com.example.ui.theme.TerracottaSpend
import com.example.ui.theme.WarmAmberAlert
import com.example.viewmodel.MoneyUiState
import kotlin.math.roundToInt

@Composable
fun SavingsScreen(
    state: MoneyUiState.Ready,
    onUpdateTargets: (monthlyIncomeInr: Double, monthlySavingsGoalInr: Double) -> Unit,
    onAskCoachToMaximizeSavings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showEditTargetsDialog by remember { mutableStateOf(false) }

    val savingsGoal = state.settings.monthlySavingsGoalInr
    val estimatedSavings = state.estimatedMonthlySavingsInr
    val progressRatio = savingsGoal.takeIf { it > 0 }?.let { (estimatedSavings / it).toFloat().coerceIn(0f, 1f) }
    val creditCards = state.accounts.filter { it.kind() == AccountKind.CREDIT_CARD }
    val hasAllLimits = creditCards.isNotEmpty() && creditCards.all { it.creditLimitInr > 0.0 }
    val ccUtil = state.creditCardLimitInr.takeIf { hasAllLimits && it > 0 }
        ?.let { (state.creditCardDueInr / it).toFloat().coerceIn(0f, 1f) }
    val totalMonthSpend = state.currentMonthSpendInr.coerceAtLeast(1.0)

    if (showEditTargetsDialog) {
        EditSavingsTargetDialog(
            currentIncome = state.settings.monthlyIncomeInr,
            currentGoal = state.settings.monthlySavingsGoalInr,
            onDismiss = { showEditTargetsDialog = false },
            onSave = { income, goal ->
                onUpdateTargets(income, goal)
                showEditTargetsDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "savings_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Savings & Insights",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Kitna kaha gya aur kitna bach raha hai",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = { showEditTargetsDialog = true },
                    modifier = Modifier.testTag("edit_savings_goal_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit savings goal",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit Goal")
                }
            }
        }

        // Monthly Savings Progress Ring Card
        item(key = "savings_ring") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    val activeColor = MaterialTheme.colorScheme.primary
                    Box(
                        modifier = Modifier.size(104.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(104.dp)) {
                            val strokeWidth = 11.dp.toPx()
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = activeColor,
                                startAngle = -90f,
                                sweepAngle = 360f * (progressRatio ?: 0f),
                                useCenter = false,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = progressRatio?.let { "${(it * 100).roundToInt()}%" } ?: "—",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (progressRatio != null) "of goal" else "No goal",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Estimated Monthly Savings",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatInr(estimatedSavings),
                            style = CurrencyCardStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Goal: ${formatInr(state.settings.monthlySavingsGoalInr)} • Income: ${formatInr(state.settings.monthlyIncomeInr)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Spent this month: ${formatInr(state.currentMonthSpendInr)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TerracottaSpend
                        )
                    }
                }
            }
        }

        // Credit card utilization
        item(key = "cc_utilization") {
            val barColor = when {
                ccUtil == null -> MaterialTheme.colorScheme.onSurfaceVariant
                ccUtil >= 0.5f -> TerracottaSpend
                ccUtil >= 0.3f -> WarmAmberAlert
                else -> JadeHighlight
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CreditCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Credit card utilization",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(
                            text = ccUtil?.let { "${(it * 100).roundToInt()}%" } ?: "—",
                            style = CurrencyRowStyle,
                            color = barColor
                        )
                    }

                    if (ccUtil != null) {
                        LinearProgressIndicator(
                            progress = { ccUtil },
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Unbilled Due: ${formatInr(state.creditCardDueInr)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = when {
                                creditCards.isEmpty() -> "No cards added"
                                !hasAllLimits -> "Set card limits"
                                else -> "Limit: ${formatInr(state.creditCardLimitInr)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Category Spend Breakdown ("Kitna Kaha Gya")
        item(key = "breakdown_header") {
            Text(
                text = "Kitna Kaha Gya (This Month)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (state.categoryBreakdown.isEmpty()) {
            item(key = "empty_breakdown") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Log a transaction to see your spending by category.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(state.categoryBreakdown, key = { it.first }) { (category, amount) ->
                val share = (amount / totalMonthSpend).toFloat().coerceIn(0f, 1f)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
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
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = categoryIcon(category),
                                    contentDescription = category,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = category,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = "${formatInr(amount)} (${(share * 100).roundToInt()}%)",
                                style = CurrencyRowStyle,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        LinearProgressIndicator(
                            progress = { share },
                            color = if (category.equals("Uncategorized", ignoreCase = true)) {
                                WarmAmberAlert
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
        }

        // Coach CTA to maximize savings
        item(key = "maximize_cta") {
            Button(
                onClick = onAskCoachToMaximizeSavings,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("maximize_savings_coach_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Ask Coach to maximize savings",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ask Coach: Savings Kaise Badhau?")
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun EditSavingsTargetDialog(
    currentIncome: Double,
    currentGoal: Double,
    onDismiss: () -> Unit,
    onSave: (income: Double, goal: Double) -> Unit
) {
    var incomeText by remember { mutableStateOf(currentIncome.toLong().toString()) }
    var goalText by remember { mutableStateOf(currentGoal.toLong().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Monthly Income & Savings Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = incomeText,
                    onValueChange = { incomeText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Estimated Monthly Income (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = goalText,
                    onValueChange = { goalText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Monthly Savings Goal (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val inc = incomeText.toDoubleOrNull() ?: currentIncome
                    val goal = goalText.toDoubleOrNull() ?: currentGoal
                    onSave(inc, goal)
                }
            ) {
                Text("Save Targets")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
