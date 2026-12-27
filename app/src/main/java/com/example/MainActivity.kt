package com.example

import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.EmailAuthGate
import com.example.data.ExportFormat
import com.example.export.ExportManager
import com.example.ui.LedgerViewModel
import com.example.ui.UiEvent
import com.example.ui.screens.PartyEditorDialog
import com.example.ui.components.ExportSheet
import com.example.ui.components.RecordApprovalSheet
import com.example.ui.components.SettingsSheet
import com.example.ui.components.VoiceCaptureSheet
import com.example.ui.screens.CustomerDetailScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SupplierManagementScreen
import com.example.ui.screens.CurrencyManagementScreen
import com.example.ui.theme.VoiceLedgerTheme
import java.io.File
import com.google.firebase.auth.FirebaseAuth
import android.content.Context

class MainActivity : ComponentActivity() {
    private val viewModel: LedgerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2041)
        }
        setContent {
            val prefs = getSharedPreferences("voiceledger_ui", Context.MODE_PRIVATE)
            var darkMode by mutableStateOf(prefs.getBoolean("dark_mode", false))
            VoiceLedgerTheme(darkTheme = darkMode) {
                EmailAuthGate {
                    VoiceLedgerApp(viewModel = viewModel, darkMode = darkMode, onDarkModeChange = { enabled -> darkMode = enabled; prefs.edit().putBoolean("dark_mode", enabled).apply() })
                }
            }
        }
    }
}

@Composable
private fun VoiceLedgerApp(viewModel: LedgerViewModel, darkMode: Boolean, onDarkModeChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var showExitDialog by remember { mutableStateOf(false) }
    var showSuppliersScreen by remember { mutableStateOf(false) }
    var showCurrencyScreen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val businessName by viewModel.businessName.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val speechLocale by viewModel.speechLocale.collectAsStateWithLifecycle()
    val statementSchedule by viewModel.statementSchedule.collectAsStateWithLifecycle()
    val backupFolderUri by viewModel.backupFolderUri.collectAsStateWithLifecycle()
    val automaticBackupEnabled by viewModel.automaticBackupEnabled.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsStateWithLifecycle()
    val transcriptionTasks by viewModel.transcriptionTasks.collectAsStateWithLifecycle()
    val stats by viewModel.dashboardStats.collectAsStateWithLifecycle()
    val customers by viewModel.filteredCustomerSummaries.collectAsStateWithLifecycle()
    val allCustomers by viewModel.allCustomers.collectAsStateWithLifecycle()
    val allSuppliers by viewModel.allSuppliers.collectAsStateWithLifecycle()
    val supplierPurchases by viewModel.supplierPurchases.collectAsStateWithLifecycle()
    val supplierPayments by viewModel.supplierPayments.collectAsStateWithLifecycle()
    val currencyRates by viewModel.currencyRates.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val customerFilter by viewModel.customerFilter.collectAsStateWithLifecycle()
    val transactionFilter by viewModel.transactionFilter.collectAsStateWithLifecycle()
    val selectedCustomerId by viewModel.selectedCustomerId.collectAsStateWithLifecycle()
    val selectedCustomer by viewModel.selectedCustomer.collectAsStateWithLifecycle()
    val selectedCustomerTxs by viewModel.selectedCustomerTransactions.collectAsStateWithLifecycle()
    val filteredCustomerTxs by viewModel.filteredCustomerTransactions.collectAsStateWithLifecycle()

    val showVoiceSheet by viewModel.showVoiceSheet.collectAsStateWithLifecycle()
    val voiceTargetCustomer by viewModel.voiceTargetCustomer.collectAsStateWithLifecycle()
    val activeDraft by viewModel.activeDraft.collectAsStateWithLifecycle()

    val showExportSheet by viewModel.showExportSheet.collectAsStateWithLifecycle()
    val exportScopeCustomerId by viewModel.exportScopeCustomerId.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val exportHistory by viewModel.exportHistory.collectAsStateWithLifecycle()

    val showSettingsSheet by viewModel.showSettingsSheet.collectAsStateWithLifecycle()
    val showNewCustomerDialog by viewModel.showNewCustomerDialog.collectAsStateWithLifecycle()
    val editingCustomer by viewModel.editingCustomerDialog.collectAsStateWithLifecycle()

    // SAF Save-to-device launchers (PDF, Excel, Word)
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.PDF.mimeType),
    ) { uri ->
        pendingSaveFile?.let { viewModel.handleSaveToUriResult(it, uri) }
        pendingSaveFile = null
    }
    val createExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.EXCEL.mimeType),
    ) { uri ->
        pendingSaveFile?.let { viewModel.handleSaveToUriResult(it, uri) }
        pendingSaveFile = null
    }
    val backupFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> viewModel.saveBackupFolder(uri) }

    val createWordLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExportFormat.WORD.mimeType),
    ) { uri ->
        pendingSaveFile?.let { viewModel.handleSaveToUriResult(it, uri) }
        pendingSaveFile = null
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.text, duration = SnackbarDuration.Short)
                }
                is UiEvent.ShowUndoDelete -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "تم حذف «${event.transaction.subject}»",
                        actionLabel = "تراجع",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoDelete(event.transaction)
                    }
                }
                is UiEvent.TriggerShareFile -> {
                    ExportManager.shareFile(context, event.file, event.format, event.subject)
                }
                is UiEvent.TriggerShareText -> {
                    ExportManager.shareText(context, event.text, event.subject)
                }
                is UiEvent.TriggerSaveFile -> {
                    pendingSaveFile = event.file
                    when (event.format) {
                        ExportFormat.PDF -> createPdfLauncher.launch(event.file.name)
                        ExportFormat.EXCEL -> createExcelLauncher.launch(event.file.name)
                        ExportFormat.WORD -> createWordLauncher.launch(event.file.name)
                    }
                }
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            showSuppliersScreen -> showSuppliersScreen = false
            showCurrencyScreen -> showCurrencyScreen = false
            showVoiceSheet -> viewModel.dismissVoiceCapture()
            activeDraft != null -> viewModel.dismissDraft()
            showExportSheet -> viewModel.dismissExportSheet()
            showSettingsSheet -> viewModel.dismissSettings()
            showNewCustomerDialog -> viewModel.dismissNewCustomerDialog()
            editingCustomer != null -> viewModel.dismissEditCustomerDialog()
            selectedCustomer != null -> viewModel.closeCustomer()
            else -> showExitDialog = true
        }
    }
    if (showExitDialog) AlertDialog(onDismissRequest = { showExitDialog = false }, title = { Text("تأكيد الخروج") }, text = { Text("هل تريد الخروج من تطبيق الدفتر الصوتي؟") }, confirmButton = { TextButton(onClick = { (context as? ComponentActivity)?.finish() }) { Text("خروج") } }, dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("إلغاء") } })

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { _ ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp
            if (isExpanded) {
                // Canonical List-Detail Layout for Tablets / Foldables
                Row(modifier = Modifier.fillMaxSize()) {
                    HomeScreen(
                        businessName = businessName,
                        currency = currency,
                        stats = stats,
                        customers = customers,
                        selectedCustomerId = selectedCustomerId,
                        searchQuery = searchQuery,
                        activeFilter = customerFilter,
                        onSearchChange = viewModel::updateSearchQuery,
                        onFilterChange = viewModel::updateCustomerFilter,
                        onOpenCustomer = viewModel::openCustomer,
                        onOpenVoiceEntry = { viewModel.openVoiceCapture(null) },
                        onOpenManualEntry = { viewModel.openManualEntry(null) },
                        onOpenNewCustomer = viewModel::openNewCustomerDialog,
                        onOpenExportAll = { viewModel.openExportSheet(null) },
                        onOpenSettings = viewModel::openSettings,
                        onOpenSuppliers = { showSuppliersScreen = true },
                        onOpenCurrency = { showCurrencyScreen = true },
                        modifier = Modifier
                            .weight(0.45f)
                            .fillMaxHeight(),
                    )
                    VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Box(
                        modifier = Modifier
                            .weight(0.55f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center,
                    ) {
                        val activeCust = selectedCustomer
                        if (activeCust != null) {
                            CustomerDetailScreen(
                                customer = activeCust,
                                allTransactions = selectedCustomerTxs,
                                filteredTransactions = filteredCustomerTxs,
                                activeFilter = transactionFilter,
                                currency = currency,
                                showBackButton = false,
                                onBack = viewModel::closeCustomer,
                                onFilterChange = viewModel::updateTransactionFilter,
                                onVoiceEntry = { viewModel.openVoiceCapture(activeCust) },
                                onManualEntry = { viewModel.openManualEntry(activeCust) },
                                onEditCustomer = { viewModel.openEditCustomerDialog(activeCust) },
                                onDeleteCustomer = { viewModel.deleteCustomer(activeCust) },
                                onExportCustomer = { viewModel.openExportSheet(activeCust.id) },
                                onShareCustomerText = { viewModel.shareTextReport(activeCust.id) },
                                onEditTransaction = { tx -> viewModel.openEditTransaction(tx, activeCust) },
                                onDeleteTransaction = viewModel::deleteTransaction,
                            )
                        } else {
                            Text(
                                text = "اختر عميلاً لعرض سجله التفصيلي",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                // Handheld Compact Layout
                val activeCust = selectedCustomer
                if (activeCust != null) {
                    CustomerDetailScreen(
                        customer = activeCust,
                        allTransactions = selectedCustomerTxs,
                        filteredTransactions = filteredCustomerTxs,
                        activeFilter = transactionFilter,
                        currency = currency,
                        showBackButton = true,
                        onBack = viewModel::closeCustomer,
                        onFilterChange = viewModel::updateTransactionFilter,
                        onVoiceEntry = { viewModel.openVoiceCapture(activeCust) },
                        onManualEntry = { viewModel.openManualEntry(activeCust) },
                        onEditCustomer = { viewModel.openEditCustomerDialog(activeCust) },
                        onDeleteCustomer = { viewModel.deleteCustomer(activeCust) },
                        onExportCustomer = { viewModel.openExportSheet(activeCust.id) },
                        onShareCustomerText = { viewModel.shareTextReport(activeCust.id) },
                        onEditTransaction = { tx -> viewModel.openEditTransaction(tx, activeCust) },
                        onDeleteTransaction = viewModel::deleteTransaction,
                    )
                } else {
                    HomeScreen(
                        businessName = businessName,
                        currency = currency,
                        stats = stats,
                        customers = customers,
                        selectedCustomerId = selectedCustomerId,
                        searchQuery = searchQuery,
                        activeFilter = customerFilter,
                        onSearchChange = viewModel::updateSearchQuery,
                        onFilterChange = viewModel::updateCustomerFilter,
                        onOpenCustomer = viewModel::openCustomer,
                        onOpenVoiceEntry = { viewModel.openVoiceCapture(null) },
                        onOpenManualEntry = { viewModel.openManualEntry(null) },
                        onOpenNewCustomer = viewModel::openNewCustomerDialog,
                        onOpenExportAll = { viewModel.openExportSheet(null) },
                        onOpenSettings = viewModel::openSettings,
                        onOpenSuppliers = { showSuppliersScreen = true },
                        onOpenCurrency = { showCurrencyScreen = true },
                    )
                }
            }
        }
    }

    if (showSuppliersScreen) {
        SupplierManagementScreen(
            suppliers = allSuppliers,
            purchases = supplierPurchases,
            payments = supplierPayments,
            currency = currency,
            onCreate = viewModel::createSupplier,
            onUpdate = viewModel::updateSupplier,
            onDelete = viewModel::deleteSupplier,
            onCreatePurchase = viewModel::createSupplierPurchase,
            onDeletePurchase = viewModel::deleteSupplierPurchase,
            onRecordPayment = viewModel::recordSupplierPayment,
            onClose = { showSuppliersScreen = false },
        )
    }

    if (showCurrencyScreen) {
        CurrencyManagementScreen(
            rates = currencyRates,
            onSaveRate = viewModel::saveCurrencyRate,
            onClose = { showCurrencyScreen = false },
        )
    }

    // ---- Modal Sheets & Dialogs ----
    if (showVoiceSheet) {
        VoiceCaptureSheet(
            targetCustomer = voiceTargetCustomer,
            speechState = speechState,
            transcriptionTasks = transcriptionTasks,
            onStartListening = viewModel::startSpeechListening,
            onStopListening = viewModel::stopSpeechListening,
            onStartTranscription = viewModel::startAudioTranscription,
            onGetAudioPath = viewModel::getTranscriptionAudioPath,
            onDeleteTranscription = viewModel::deleteTranscriptionTask,
            onSubmitTranscript = viewModel::processTranscriptForApproval,
            onDismiss = viewModel::dismissVoiceCapture,
        )
    }

    activeDraft?.let { draft ->
        RecordApprovalSheet(
            initialDraft = draft,
            existingCustomers = allCustomers,
            currency = currency,
            onApproveSave = viewModel::approveAndSaveDraft,
            onReRecordVoice = viewModel::reRecordFromDraft,
            onDismiss = viewModel::dismissDraft,
        )
    }

    if (showExportSheet) {
        val scopeLabel = if (exportScopeCustomerId != null) {
            val cust = allCustomers.firstOrNull { it.id == exportScopeCustomerId }
            cust?.name ?: "سجل العميل"
        } else {
            "جميع العملاء والسجلات (${allCustomers.size})"
        }
        ExportSheet(
            scopeLabel = scopeLabel,
            isExporting = isExporting,
            history = exportHistory,
            onExport = viewModel::exportReport,
            onShareText = { viewModel.shareTextReport(exportScopeCustomerId) },
            onShareHistory = viewModel::shareHistoryEntry,
            onDeleteHistory = viewModel::deleteHistoryEntry,
            onDismiss = viewModel::dismissExportSheet,
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            currentCurrency = currency,
            currentBusinessName = businessName,
            currentLocale = speechLocale,
            currentSchedule = statementSchedule,
            currentBackupFolder = backupFolderUri,
            automaticBackupEnabled = automaticBackupEnabled,
            onChooseBackupFolder = { backupFolderLauncher.launch(null) },
            onAutomaticBackupChange = viewModel::setAutomaticBackup,
            onSave = viewModel::saveSettings,
            darkMode = darkMode,
            onDarkModeChange = onDarkModeChange,
            onSignOut = { FirebaseAuth.getInstance().signOut() },
            onResetPassword = { FirebaseAuth.getInstance().currentUser?.email?.let { FirebaseAuth.getInstance().sendPasswordResetEmail(it) } },
            onDismiss = viewModel::dismissSettings,
        )
    }

    if (showNewCustomerDialog) {
        PartyEditorDialog(
            title = "إضافة عميل",
            showAddress = false,
            onConfirm = { name, phone, _, notes -> viewModel.createCustomer(name, phone, notes) },
            onDismiss = viewModel::dismissNewCustomerDialog,
        )
    }

    editingCustomer?.let { customer ->
        PartyEditorDialog(
            title = "تعديل بيانات العميل",
            initialName = customer.name,
            initialPhone = customer.phone,
            initialNotes = customer.notes,
            showAddress = false,
            onConfirm = { name, phone, _, notes -> viewModel.updateCustomer(customer, name, phone, notes) },
            onDismiss = viewModel::dismissEditCustomerDialog,
        )
    }
}
