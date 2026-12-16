package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountKind

@Composable
fun AccountCreationDialog(
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        bank: String,
        kind: AccountKind,
        balance: Double,
        limit: Double?,
        onDone: (Boolean, String) -> Unit
    ) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var bank by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(AccountKind.BANK) }
    var balanceText by rememberSaveable { mutableStateOf("0") }
    var limitText by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val isCard = kind == AccountKind.CREDIT_CARD
    val isCash = kind == AccountKind.CASH

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Add account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Account type", style = MaterialTheme.typography.labelLarge)
                AccountKind.entries.forEach { choice ->
                    FilterChip(
                        selected = kind == choice,
                        onClick = { kind = choice; error = null },
                        label = { Text(choice.label) },
                        enabled = !saving
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80); error = null },
                    label = { Text("Account name") },
                    placeholder = { Text("e.g. Everyday spending") },
                    singleLine = true,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().testTag("new_account_name")
                )
                if (!isCash) {
                    OutlinedTextField(
                        value = bank,
                        onValueChange = { bank = it.take(60); error = null },
                        label = { Text("Bank or provider") },
                        singleLine = true,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth().testTag("new_account_bank")
                    )
                }
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = it; error = null },
                    label = { Text(if (isCard) "Amount owed (₹)" else "Starting balance (₹)") },
                    singleLine = true,
                    enabled = !saving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("new_account_balance")
                )
                if (isCard) {
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it; error = null },
                        label = { Text("Credit limit (optional)") },
                        singleLine = true,
                        enabled = !saving,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("new_account_limit")
                    )
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !saving,
                modifier = Modifier.testTag("save_new_account"),
                onClick = {
                    val startingBalance = parseMoneyInput(balanceText, allowNegative = !isCard)
                    val limit = if (isCard && limitText.isNotBlank()) parseMoneyInput(limitText) else null
                    when {
                        name.isBlank() -> error = "Enter an account name."
                        !isCash && bank.isBlank() -> error = "Enter a bank or provider name."
                        startingBalance == null || startingBalance !in -10_000_000.0..100_000_000.0 ->
                            error = "Enter a valid starting balance."
                        isCard && limitText.isNotBlank() && (limit == null || limit > 100_000_000.0) ->
                            error = "Enter a valid credit limit or leave it blank."
                        else -> {
                            saving = true
                            error = null
                            onSave(name.trim(), if (isCash) "" else bank.trim(), kind, startingBalance, limit) { ok, message ->
                                saving = false
                                if (ok) onDismiss() else error = message
                            }
                        }
                    }
                }
            ) { Text(if (saving) "Saving…" else "Add account") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
        }
    )
}
