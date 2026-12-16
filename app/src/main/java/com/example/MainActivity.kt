package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.authStateFlow
import com.example.auth.findActivity
import com.example.auth.signOutUser
import com.example.data.ai.MoneyAiRepository
import com.example.data.gmail.GmailSyncRepository
import com.example.data.repository.MoneyRepository
import com.example.firebase.configureAppCheck
import com.example.ui.components.AccountCreationDialog
import com.example.ui.components.QuickAddAndPasteSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CoachScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.SavingsScreen
import com.example.ui.theme.MoneyTheme
import com.example.viewmodel.MoneyUiState
import com.example.viewmodel.MoneyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MoneyTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTagName: String
) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    COACH("coach", R.string.nav_coach, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_coach"),
    LEDGER("ledger", R.string.nav_ledger, Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_ledger"),
    SAVINGS("savings", R.string.nav_savings, Icons.Rounded.Savings, Icons.Outlined.Savings, "nav_savings")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (MANDATORY): Configure Firebase App Check with launch intent before UI / ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MoneyTheme {
                MoneyAppRoot()
            }
        }
    }
}

@Composable
private fun MoneyAppRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener drives navigation reactively */ })
    } else {
        key(user.uid) {
            AuthenticatedMoneyShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedMoneyShell(
    currentUserId: String,
    userDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MoneyViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MoneyViewModel(
                    repository = MoneyRepository(db),
                    gmailRepository = GmailSyncRepository(),
                    aiRepository = MoneyAiRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val coachSending by viewModel.coachSending.collectAsStateWithLifecycle()
    val coachError by viewModel.coachError.collectAsStateWithLifecycle()
    val focusedTx by viewModel.focusedTxForCoach.collectAsStateWithLifecycle()
    val selectedAccountFilterId by viewModel.selectedAccountFilterId.collectAsStateWithLifecycle()
    val pendingConsentIntent by viewModel.pendingConsentIntent.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MoneyTab.HOME) }
    var showQuickAddSheet by remember { mutableStateOf(false) }
    var showAddAccount by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Return to Home on system Back from secondary tabs
    BackHandler(enabled = currentTab != MoneyTab.HOME) {
        currentTab = MoneyTab.HOME
    }

    // Gmail read-only OAuth consent resolution launcher (foreground-only)
    val gmailConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val activity = context.findActivity() ?: return@rememberLauncherForActivityResult
        viewModel.onGmailConsentResolutionResult(activity, result.resultCode, result.data)
    }

    LaunchedEffect(pendingConsentIntent) {
        val intentReq = pendingConsentIntent ?: return@LaunchedEffect
        viewModel.consumeConsentIntent()
        gmailConsentLauncher.launch(intentReq)
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    val readyState = uiState as? MoneyUiState.Ready
    val pendingCount = readyState?.pendingClarifications?.size ?: 0

    if (showAddAccount && readyState != null) {
        AccountCreationDialog(
            onDismiss = { showAddAccount = false },
            onSave = { accountName, bankName, kind, balance, limit, onDone ->
                viewModel.addAccount(accountName, bankName, kind, balance, limit, onDone)
            }
        )
    }

    if (showQuickAddSheet && readyState != null) {
        QuickAddAndPasteSheet(
            accounts = readyState.accounts,
            categories = readyState.settings.categories,
            onDismiss = { showQuickAddSheet = false },
            onParsePastedEmail = { raw, onDone ->
                viewModel.parseAndSavePastedEmail(raw, onDone)
            },
            onAddManual = { acc, amt, dir, merch, cat, note, onDone ->
                viewModel.addManualTransaction(acc, amt, dir, merch, cat, note, onDone)
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        MoneyTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        pendingCount = pendingCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTagName)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        MoneyTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        pendingCount = pendingCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTagName)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                    ) {
                        when (val s = uiState) {
                            is MoneyUiState.Loading -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Loading your accounts...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            is MoneyUiState.Error -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "Could not load your Money data",
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = s.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = {
                                            signOutUser(credentialManager, scope)
                                        }
                                    ) {
                                        Text("Sign Out & Retry")
                                    }
                                }
                            }

                            is MoneyUiState.Ready -> {
                                val openEntry: () -> Unit = {
                                    if (s.accounts.isEmpty()) showAddAccount = true
                                    else showQuickAddSheet = true
                                }
                                when (currentTab) {
                                    MoneyTab.HOME -> HomeScreen(
                                        state = s,
                                        syncState = syncState,
                                        userDisplayName = userDisplayName,
                                        onSyncGmailClick = {
                                            val activity = context.findActivity()
                                            if (activity != null) {
                                                viewModel.triggerForegroundGmailSync(activity)
                                            }
                                        },
                                        onOpenQuickAdd = openEntry,
                                        onAddAccount = { showAddAccount = true },
                                        onAskCoachPrompt = { prompt ->
                                            currentTab = MoneyTab.COACH
                                            viewModel.sendCoachMessage(prompt)
                                        },
                                        onTellCoachAboutTx = { tx ->
                                            viewModel.focusTransactionInCoach(tx)
                                            currentTab = MoneyTab.COACH
                                        },
                                        onQuickCategorize = { txId, cat, note, isCustom ->
                                            viewModel.categorizeTransaction(txId, cat, note, isCustom)
                                        },
                                        onUpdateAccountBalance = { accId, bal, limit ->
                                            viewModel.updateAccountBalance(accId, bal, limit)
                                        },
                                        onOpenAccountInLedger = { accId ->
                                            viewModel.setAccountFilter(accId)
                                            currentTab = MoneyTab.LEDGER
                                        },
                                        onSeeAllLedger = {
                                            viewModel.setAccountFilter(null)
                                            currentTab = MoneyTab.LEDGER
                                        },
                                        onSignOutClick = {
                                            signOutUser(credentialManager, scope)
                                        }
                                    )

                                    MoneyTab.COACH -> CoachScreen(
                                        state = s,
                                        isSending = coachSending,
                                        coachError = coachError,
                                        focusedTransaction = focusedTx,
                                        onClearFocusedTransaction = {
                                            viewModel.focusTransactionInCoach(null)
                                        },
                                        onSendMessage = { msg ->
                                            viewModel.sendCoachMessage(msg)
                                        }
                                    )

                                    MoneyTab.LEDGER -> LedgerScreen(
                                        state = s,
                                        selectedAccountId = selectedAccountFilterId,
                                        onSelectAccountFilter = { id ->
                                            viewModel.setAccountFilter(id)
                                        },
                                        onOpenQuickAdd = openEntry,
                                        onCategorizeTransaction = { txId, cat, note, isCustom ->
                                            viewModel.categorizeTransaction(txId, cat, note, isCustom)
                                        },
                                        onTellCoachAboutTx = { tx ->
                                            viewModel.focusTransactionInCoach(tx)
                                            currentTab = MoneyTab.COACH
                                        },
                                        onDeleteTransaction = { txId ->
                                            viewModel.deleteTransaction(txId)
                                        },
                                        onUpdateAccountBalance = { accId, bal, limit ->
                                            viewModel.updateAccountBalance(accId, bal, limit)
                                        }
                                    )

                                    MoneyTab.SAVINGS -> SavingsScreen(
                                        state = s,
                                        onUpdateTargets = { inc, goal ->
                                            viewModel.updateSavingsTargets(inc, goal)
                                        },
                                        onAskCoachToMaximizeSavings = {
                                            currentTab = MoneyTab.COACH
                                            viewModel.sendCoachMessage(
                                                "Mera is mahine ka kharcha dekh kar batao ki main apni savings kaise maximize kar sakta hoon?"
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: MoneyTab,
    selected: Boolean,
    pendingCount: Int
) {
    val iconVector = if (selected) tab.selectedIcon else tab.unselectedIcon
    val label = stringResource(tab.labelRes)
    if (tab == MoneyTab.COACH && pendingCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(pendingCount.coerceAtMost(99).toString())
                }
            }
        ) {
            Icon(imageVector = iconVector, contentDescription = label)
        }
    } else {
        Icon(imageVector = iconVector, contentDescription = label)
    }
}
