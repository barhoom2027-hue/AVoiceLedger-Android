package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.CustomerEntity
import com.example.data.CustomerSummary
import com.example.data.SupplierEntity
import com.example.data.SupplierPurchaseEntity
import com.example.data.CurrencyRateEntity
import com.example.data.SupportedCurrencies
import com.example.data.DashboardStats
import com.example.data.ExportFormat
import com.example.data.ExportHistoryEntity
import com.example.data.LedgerRepository
import com.example.data.PaymentMethod
import com.example.data.PreferencesStore
import com.example.data.TransactionEntity
import com.example.data.TransactionType
import com.example.export.ExportManager
import com.example.export.ExportReportBuilder
import com.example.voice.ArabicSpeechController
import com.example.voice.ArabicVoiceParser
import com.example.voice.SpeechUiState
import com.example.voice.VoiceLedgerAiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class AnalysisSource(val label: String) {
    GEMINI("تم التحليل بواسطة Gemini AI"),
    LOCAL("تم التحليل محلياً دون اتصال بالذكاء الاصطناعي"),
    NOT_APPLICABLE("إدخال يدوي")
}

enum class CustomerFilter(val label: String) {
    ALL("الكل"),
    DEBIT_ONLY("عليه رصيد"),
    CREDIT_ONLY("له رصيد"),
    SETTLED("متوازن"),
}

enum class TransactionFilter(val label: String) {
    ALL("الكل"),
    DEBIT("عليه"),
    CREDIT("له"),
    CASH("نقداً"),
    DEFERRED("آجل"),
}

data class RecordEditorDraft(
    val editingTransactionId: Long? = null,
    val customerIdHint: Long? = null,
    val customerName: String = "",
    val customerPhone: String = "",
    val subject: String = "",
    val amountText: String = "",
    val type: TransactionType = TransactionType.DEBIT,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val notes: String = "",
    val isVoiceEntry: Boolean = false,
    val rawTranscript: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val lockCustomer: Boolean = false,
    val showConfidenceHint: Boolean = false,
    val analysisSource: AnalysisSource = AnalysisSource.NOT_APPLICABLE,
    val aiModel: String? = null,
    val analysisError: String? = null,
)

data class ExportResultReady(
    val file: File,
    val format: ExportFormat,
    val scopeLabel: String,
    val saveToDeviceAfter: Boolean = false,
)

enum class AudioTranscriptionStatus(val label: String) {
    READY("جاهز للتحويل"),
    PROCESSING("قيد المعالجة"),
    COMPLETED("اكتمل التحويل"),
    FAILED("فشل التحويل"),
}

data class AudioTranscriptionTask(
    val id: String,
    val fileName: String,
    val status: AudioTranscriptionStatus,
    val progress: Int = 0,
    val transcript: String? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

sealed interface UiEvent {
    data class ShowMessage(val text: String) : UiEvent
    data class ShowUndoDelete(val transaction: TransactionEntity) : UiEvent
    data class TriggerShareFile(val file: File, val format: ExportFormat, val subject: String) : UiEvent
    data class TriggerSaveFile(val file: File, val format: ExportFormat) : UiEvent
    data class TriggerShareText(val text: String, val subject: String) : UiEvent
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val repository = LedgerRepository(db.ledgerDao())
    val preferences = PreferencesStore(application)
    val speechController = ArabicSpeechController(application)

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    private val _transcriptionTasks = MutableStateFlow<List<AudioTranscriptionTask>>(emptyList())
    val transcriptionTasks: StateFlow<List<AudioTranscriptionTask>> = _transcriptionTasks.asStateFlow()
    private val transcriptionFiles = ConcurrentHashMap<String, File>()
    private val transcriptionSemaphore = Semaphore(10)
    val events = _events.asSharedFlow()

    val currency: StateFlow<String> = preferences.currency
    val businessName: StateFlow<String> = preferences.businessName
    val speechLocale: StateFlow<String> = preferences.speechLocale
    val statementSchedule: StateFlow<String> = preferences.statementSchedule
    val backupFolderUri: StateFlow<String> = preferences.backupFolderUri
    val automaticBackupEnabled: StateFlow<Boolean> = preferences.automaticBackupEnabled
    val speechState: StateFlow<SpeechUiState> = speechController.state

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _customerFilter = MutableStateFlow(CustomerFilter.ALL)
    val customerFilter: StateFlow<CustomerFilter> = _customerFilter.asStateFlow()

    private val _transactionFilter = MutableStateFlow(TransactionFilter.ALL)
    val transactionFilter: StateFlow<TransactionFilter> = _transactionFilter.asStateFlow()

    private val _selectedCustomerId = MutableStateFlow<Long?>(null)
    val selectedCustomerId: StateFlow<Long?> = _selectedCustomerId.asStateFlow()

    // Sheet & Dialog states
    private val _showVoiceSheet = MutableStateFlow(false)
    val showVoiceSheet: StateFlow<Boolean> = _showVoiceSheet.asStateFlow()
    private val _voiceTargetCustomer = MutableStateFlow<CustomerEntity?>(null)
    val voiceTargetCustomer: StateFlow<CustomerEntity?> = _voiceTargetCustomer.asStateFlow()

    private val _activeDraft = MutableStateFlow<RecordEditorDraft?>(null)
    val activeDraft: StateFlow<RecordEditorDraft?> = _activeDraft.asStateFlow()

    private val _exportScopeCustomerId = MutableStateFlow<Long?>(null)
    val exportScopeCustomerId: StateFlow<Long?> = _exportScopeCustomerId.asStateFlow()
    private val _showExportSheet = MutableStateFlow(false)
    val showExportSheet: StateFlow<Boolean> = _showExportSheet.asStateFlow()
    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()
    private val _lastExported = MutableStateFlow<ExportResultReady?>(null)
    val lastExported: StateFlow<ExportResultReady?> = _lastExported.asStateFlow()

    private val _showSettingsSheet = MutableStateFlow(false)
    val showSettingsSheet: StateFlow<Boolean> = _showSettingsSheet.asStateFlow()

    init {
        // Restore unfinished recordings after process/app restart.
        val queueDir = File(application.filesDir, "voice_transcription_queue")
        queueDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("m4a", ignoreCase = true) }
            ?.sortedBy { it.lastModified() }
            ?.forEach { file ->
                val id = file.name.removePrefix("voice-").removeSuffix(".m4a")
                transcriptionFiles[id] = file
                _transcriptionTasks.update { tasks ->
                    if (tasks.any { it.id == id }) tasks else tasks + AudioTranscriptionTask(
                        id = id,
                        fileName = file.name,
                        status = AudioTranscriptionStatus.READY,
                    )
                }
            }

        if (!preferences.configured.value) {
            _showSettingsSheet.value = true
        } else {
            com.example.export.PeriodicStatementScheduler.configure(
                application,
                if (preferences.automaticBackupEnabled.value && preferences.backupFolderUri.value.isNotBlank()) preferences.statementSchedule.value else "OFF",
            )
        }
    }

    private val _editingCustomerDialog = MutableStateFlow<CustomerEntity?>(null)
    val editingCustomerDialog: StateFlow<CustomerEntity?> = _editingCustomerDialog.asStateFlow()
    private val _showNewCustomerDialog = MutableStateFlow(false)
    val showNewCustomerDialog: StateFlow<Boolean> = _showNewCustomerDialog.asStateFlow()

    val allCustomers: StateFlow<List<CustomerEntity>> = repository.allCustomers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardStats: StateFlow<DashboardStats> = repository.dashboardStats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardStats())

    val exportHistory: StateFlow<List<ExportHistoryEntity>> = repository.exportHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSuppliers: StateFlow<List<SupplierEntity>> = repository.allSuppliers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val currencyRates: StateFlow<List<CurrencyRateEntity>> = repository.currencyRates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val supplierPurchases: StateFlow<List<SupplierPurchaseEntity>> = repository.supplierPurchases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val supplierPayments: StateFlow<List<com.example.data.SupplierPaymentEntity>> = repository.supplierPayments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun recordSupplierPayment(purchaseId: Long, amountText: String, notes: String = "") {
        val amount = amountText.trim().replace(',', '.').toDoubleOrNull()
        if (amount == null || amount <= 0.0) {
            _events.tryEmit(UiEvent.ShowMessage("أدخل مبلغ تسديد صحيحاً"))
            return
        }
        viewModelScope.launch {
            runCatching { repository.recordSupplierPayment(purchaseId, amount, notes) }
                .onSuccess { _events.tryEmit(UiEvent.ShowMessage("تم تسجيل دفعة التسديد")) }
                .onFailure { _events.tryEmit(UiEvent.ShowMessage(it.message ?: "تعذر تسجيل التسديد")) }
        }
    }

    fun createSupplierPurchase(supplierId: Long, itemName: String, quantityText: String, unitPriceText: String, paidText: String, currencyCode: String, notes: String, timestamp: Long = System.currentTimeMillis()) {
        val quantity = quantityText.trim().replace(',', '.').toDoubleOrNull()
        val unitPrice = unitPriceText.trim().replace(',', '.').toDoubleOrNull()
        val paid = paidText.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
        if (quantity == null || unitPrice == null) { _events.tryEmit(UiEvent.ShowMessage("أدخل كمية وسعر وحدة صحيحين")); return }
        viewModelScope.launch {
            runCatching { repository.createSupplierPurchase(supplierId, itemName, quantity, unitPrice, paid, currencyCode, notes, timestamp) }
                .onSuccess { _events.tryEmit(UiEvent.ShowMessage("تم حفظ فاتورة التوريد")) }
                .onFailure { _events.tryEmit(UiEvent.ShowMessage(it.message ?: "تعذر حفظ فاتورة التوريد")) }
        }
    }

    fun deleteSupplierPurchase(purchase: SupplierPurchaseEntity) {
        viewModelScope.launch { runCatching { repository.deleteSupplierPurchase(purchase) }
            .onSuccess { _events.tryEmit(UiEvent.ShowMessage("تم حذف فاتورة التوريد")) }
            .onFailure { _events.tryEmit(UiEvent.ShowMessage(it.message ?: "تعذر حذف الفاتورة")) } }
    }

    fun createSupplier(name: String, phone: String, address: String, notes: String) {
        viewModelScope.launch {
            runCatching { repository.createSupplier(name, phone, address, notes) }
                .onSuccess { _events.tryEmit(UiEvent.ShowMessage("تم حفظ المورد")) }
                .onFailure { _events.tryEmit(UiEvent.ShowMessage(it.message ?: "تعذر حفظ المورد")) }
        }
    }

    fun updateSupplier(supplier: SupplierEntity, name: String, phone: String, address: String, notes: String) {
        viewModelScope.launch {
            runCatching { repository.updateSupplier(supplier, name, phone, address, notes) }
                .onSuccess { _events.tryEmit(UiEvent.ShowMessage("تم تحديث بيانات المورد")) }
                .onFailure { _events.tryEmit(UiEvent.ShowMessage(it.message ?: "تعذر تحديث المورد")) }
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            runCatching { repository.deleteSupplier(supplier) }
                .onSuccess { _events.tryEmit(UiEvent.ShowMessage("تم حذف المورد")) }
                .onFailure { _events.tryEmit(UiEvent.ShowMessage(it.message ?: "تعذر حذف المورد")) }
        }
    }

    fun saveCurrencyRate(from: String, to: String, rateText: String) {
        val rate = rateText.trim().replace(',', '.').toDoubleOrNull()
        if (rate == null) {
            _events.tryEmit(UiEvent.ShowMessage("أدخل سعر صرف رقمي صحيح"))
            return
        }
        viewModelScope.launch {
            runCatching { repository.saveCurrencyRate(from, to, rate) }
                .onSuccess { _events.tryEmit(UiEvent.ShowMessage("تم حفظ سعر الصرف")) }
                .onFailure { _events.tryEmit(UiEvent.ShowMessage(it.message ?: "تعذر حفظ سعر الصرف")) }
        }
    }

    val filteredCustomerSummaries: StateFlow<List<CustomerSummary>> = combine(
        repository.customerSummaries,
        _searchQuery,
        _customerFilter,
    ) { summaries, query, filter ->
        val q = query.trim().lowercase()
        summaries.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.customer.name.lowercase().contains(q) ||
                item.customer.phone.lowercase().contains(q) ||
                (item.lastTransaction?.subject?.lowercase()?.contains(q) == true)
            val matchesFilter = when (filter) {
                CustomerFilter.ALL -> true
                CustomerFilter.DEBIT_ONLY -> item.netBalance < -0.005
                CustomerFilter.CREDIT_ONLY -> item.netBalance > 0.005
                CustomerFilter.SETTLED -> kotlin.math.abs(item.netBalance) <= 0.005
            }
            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedCustomer: StateFlow<CustomerEntity?> = _selectedCustomerId
        .flatMapLatest { id ->
            if (id == null) flowOf(null) else repository.observeCustomer(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedCustomerTransactions: StateFlow<List<TransactionEntity>> = _selectedCustomerId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeTransactionsForCustomer(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredCustomerTransactions: StateFlow<List<TransactionEntity>> = combine(
        selectedCustomerTransactions,
        _transactionFilter,
    ) { txs, filter ->
        when (filter) {
            TransactionFilter.ALL -> txs
            TransactionFilter.DEBIT -> txs.filter { it.transactionType == TransactionType.DEBIT }
            TransactionFilter.CREDIT -> txs.filter { it.transactionType == TransactionType.CREDIT }
            TransactionFilter.CASH -> txs.filter { it.payment == PaymentMethod.CASH }
            TransactionFilter.DEFERRED -> txs.filter { it.payment == PaymentMethod.DEFERRED }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateSearchQuery(value: String) {
        _searchQuery.value = value
    }

    fun updateCustomerFilter(filter: CustomerFilter) {
        _customerFilter.value = filter
    }

    fun updateTransactionFilter(filter: TransactionFilter) {
        _transactionFilter.value = filter
    }

    fun openCustomer(customerId: Long) {
        _transactionFilter.value = TransactionFilter.ALL
        _selectedCustomerId.value = customerId
    }

    fun closeCustomer() {
        _selectedCustomerId.value = null
    }

    // ---- Voice Capture Flow ----
    fun openVoiceCapture(targetCustomer: CustomerEntity? = null) {
        _voiceTargetCustomer.value = targetCustomer
        speechController.reset()
        _showVoiceSheet.value = true
    }

    fun dismissVoiceCapture() {
        speechController.stop()
        speechController.reset()
        _showVoiceSheet.value = false
    }

    fun startSpeechListening() {
        speechController.startListening(speechLocale.value)
    }

    fun stopSpeechListening() {
        val recordedFile = speechController.stopRecording() ?: return
        val activeCount = transcriptionFiles.size
        if (activeCount >= 10) {
            recordedFile.delete()
            speechController.publishError("وصلت إلى الحد الأقصى: 10 تسجيلات قيد الانتظار أو المعالجة. انتظر اكتمال أحدها ثم أضف تسجيلاً جديداً.")
            return
        }

        val queueDir = File(getApplication<Application>().filesDir, "voice_transcription_queue")
        queueDir.mkdirs()
        val id = UUID.randomUUID().toString()
        val storedFile = File(queueDir, "voice-$id.m4a")
        val moved = recordedFile.renameTo(storedFile)
        if (!moved) recordedFile.copyTo(storedFile, overwrite = true).also { recordedFile.delete() }
        transcriptionFiles[id] = storedFile
        _transcriptionTasks.update { (it + AudioTranscriptionTask(
            id = id,
            fileName = storedFile.name,
            status = AudioTranscriptionStatus.READY,
        )).takeLast(30) }
        speechController.publishAudioReady()
    }

    fun getTranscriptionAudioPath(taskId: String): String? {
        val file = transcriptionFiles[taskId] ?: return null
        return file.takeIf { it.exists() && it.isFile }?.absolutePath
    }

    fun deleteTranscriptionTask(taskId: String) {
        val task = _transcriptionTasks.value.firstOrNull { it.id == taskId } ?: return
        if (task.status == AudioTranscriptionStatus.PROCESSING) {
            _events.tryEmit(UiEvent.ShowMessage("لا يمكن حذف تسجيل أثناء معالجته. انتظر انتهاء التحويل."))
            return
        }
        transcriptionFiles.remove(taskId)?.delete()
        _transcriptionTasks.update { tasks -> tasks.filterNot { it.id == taskId } }
        _events.tryEmit(UiEvent.ShowMessage("تم حذف التسجيل وبياناته"))
    }

    fun startAudioTranscription(taskId: String? = null) {
        val candidates = _transcriptionTasks.value.filter { task ->
            taskId?.let { task.id == it && task.status == AudioTranscriptionStatus.FAILED }
                ?: (task.status == AudioTranscriptionStatus.READY)
        }
        if (candidates.isEmpty()) return

        candidates.forEach { task ->
            _transcriptionTasks.update { tasks ->
                tasks.map { if (it.id == task.id) it.copy(status = AudioTranscriptionStatus.PROCESSING, progress = 0, error = null) else it }
            }
        }

        viewModelScope.launch {
            coroutineScope {
                candidates.forEach { task ->
                    launch {
                        transcriptionSemaphore.withPermit {
                            val audioFile = transcriptionFiles[task.id]
                            if (audioFile == null || !audioFile.exists()) {
                                updateTranscriptionTask(task.id) {
                                    it.copy(status = AudioTranscriptionStatus.FAILED, error = "ملف التسجيل غير موجود. أعد التسجيل.")
                                }
                                return@withPermit
                            }
                            try {
                                val result = withContext(Dispatchers.IO) {
                                    VoiceLedgerAiClient.transcribeAudio(audioFile, allCustomers.value.map { it.name }) { percent ->
                                        updateTranscriptionTask(task.id) { it.copy(progress = percent.coerceIn(0, 100)) }
                                    }
                                }
                                if (result.transcript.isBlank()) {
                                    updateTranscriptionTask(task.id) {
                                        it.copy(status = AudioTranscriptionStatus.FAILED, error = "لم يتم استخراج نص من التسجيل. أعد المحاولة أو سجّل بوضوح.")
                                    }
                                } else {
                                    updateTranscriptionTask(task.id) {
                                        it.copy(status = AudioTranscriptionStatus.COMPLETED, progress = 100, transcript = result.transcript, error = null)
                                    }
                                    audioFile.delete()
                                    transcriptionFiles.remove(task.id)
                                }
                            } catch (error: Exception) {
                                updateTranscriptionTask(task.id) {
                                    it.copy(
                                        status = AudioTranscriptionStatus.FAILED,
                                        error = (error.localizedMessage ?: error.javaClass.simpleName).take(180),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun updateTranscriptionTask(id: String, transform: (AudioTranscriptionTask) -> AudioTranscriptionTask) {
        _transcriptionTasks.update { tasks -> tasks.map { if (it.id == id) transform(it) else it } }
    }

    fun processTranscriptForApproval(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("يرجى نطق أو كتابة العملية أولاً"))
            return
        }
        val fixed = _voiceTargetCustomer.value
        speechController.reset()
        _showVoiceSheet.value = false

        viewModelScope.launch {
            val fallback = ArabicVoiceParser.parse(clean, allCustomers.value, fixed)
            try {
                val ai = withContext(Dispatchers.IO) { VoiceLedgerAiClient.analyze(clean, allCustomers.value.map { it.name }) }
                val matched = fixed ?: allCustomers.value.firstOrNull {
                    ai.customerName?.trim()?.equals(it.name.trim(), ignoreCase = true) == true
                }
                val type = when (ai.direction) {
                    "له" -> TransactionType.CREDIT
                    "عليه" -> TransactionType.DEBIT
                    else -> fallback.type
                }
                val payment = when (ai.paymentType) {
                    "آجل" -> PaymentMethod.DEFERRED
                    "نقداً" -> PaymentMethod.CASH
                    else -> fallback.paymentMethod
                }
                _activeDraft.value = RecordEditorDraft(
                    customerIdHint = matched?.id ?: fallback.matchedCustomerId,
                    customerName = matched?.name ?: ai.customerName.orEmpty().ifBlank { fallback.customerName },
                    subject = ai.description.orEmpty().ifBlank { fallback.subject },
                    amountText = ai.amount?.let { ArabicVoiceParser.formatCleanNumber(it) } ?: fallback.amountText,
                    type = type, paymentMethod = payment, isVoiceEntry = true,
                    rawTranscript = ai.transcript.ifBlank { clean },
                    timestamp = System.currentTimeMillis(), lockCustomer = fixed != null,
                    showConfidenceHint = ai.confidence != "high" || ai.needsConfirmation.isNotEmpty(),
                    analysisSource = AnalysisSource.GEMINI,
                    aiModel = ai.model,
                )
            } catch (error: Exception) {
                _activeDraft.value = RecordEditorDraft(
                    customerIdHint = fallback.matchedCustomerId, customerName = fallback.customerName,
                    subject = fallback.subject, amountText = fallback.amountText,
                    type = fallback.type, paymentMethod = fallback.paymentMethod,
                    isVoiceEntry = true, rawTranscript = clean, timestamp = System.currentTimeMillis(),
                    lockCustomer = fixed != null, showConfidenceHint = true,
                    analysisSource = AnalysisSource.LOCAL,
                    aiModel = null,
                    analysisError = (error.localizedMessage ?: error.javaClass.simpleName).take(240),
                )
                _events.tryEmit(UiEvent.ShowMessage("تعذر تحليل العملية بالذكاء الاصطناعي: ${(error.localizedMessage ?: error.javaClass.simpleName).take(160)}"))
            }
        }
    }

    // ---- Manual Add & Edit Flow ----
    fun openManualEntry(targetCustomer: CustomerEntity? = null) {
        _activeDraft.value = RecordEditorDraft(
            editingTransactionId = null,
            customerIdHint = targetCustomer?.id,
            customerName = targetCustomer?.name.orEmpty(),
            customerPhone = targetCustomer?.phone.orEmpty(),
            subject = "",
            amountText = "",
            type = TransactionType.DEBIT,
            paymentMethod = PaymentMethod.CASH,
            isVoiceEntry = false,
            rawTranscript = "",
            timestamp = System.currentTimeMillis(),
            lockCustomer = targetCustomer != null,
        )
    }

    fun openEditTransaction(tx: TransactionEntity, customer: CustomerEntity) {
        _activeDraft.value = RecordEditorDraft(
            editingTransactionId = tx.id,
            customerIdHint = customer.id,
            customerName = customer.name,
            customerPhone = customer.phone,
            subject = tx.subject,
            amountText = ArabicVoiceParser.formatCleanNumber(tx.amount),
            type = tx.transactionType,
            paymentMethod = tx.payment,
            notes = tx.notes,
            isVoiceEntry = tx.isVoiceEntry,
            rawTranscript = tx.rawTranscript,
            timestamp = tx.timestamp,
            lockCustomer = false,
        )
    }

    fun dismissDraft() {
        _activeDraft.value = null
    }

    fun reRecordFromDraft() {
        val current = _activeDraft.value ?: return
        val target = if (current.customerIdHint != null) {
            allCustomers.value.firstOrNull { it.id == current.customerIdHint }
        } else null
        _activeDraft.value = null
        openVoiceCapture(target)
    }

    fun approveAndSaveDraft(draft: RecordEditorDraft) {
        val name = draft.customerName.trim()
        if (name.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("يرجى إدخال اسم العميل"))
            return
        }
        val normalizedAmount = ArabicVoiceParser.normalizeDigits(draft.amountText)
            .replace(",", "")
            .replace(" ", "")
            .toDoubleOrNull()
        if (normalizedAmount == null || normalizedAmount <= 0.0) {
            _events.tryEmit(UiEvent.ShowMessage("يرجى إدخال مبلغ صحيح أكبر من صفر"))
            return
        }

        viewModelScope.launch {
            val customerId = repository.saveApprovedTransaction(
                editingTransactionId = draft.editingTransactionId,
                customerIdHint = draft.customerIdHint,
                customerName = name,
                customerPhone = draft.customerPhone,
                subject = draft.subject,
                amount = normalizedAmount,
                type = draft.type,
                paymentMethod = draft.paymentMethod,
                notes = draft.notes,
                isVoiceEntry = draft.isVoiceEntry,
                rawTranscript = draft.rawTranscript,
                timestamp = draft.timestamp,
                currencyCode = com.example.data.currencyCodeForSymbol(currency.value),
            )
            _activeDraft.value = null
            val actionMsg = if (draft.editingTransactionId != null) {
                "تم تحديث السجل بنجاح"
            } else {
                "تمت الموافقة وحفظ العملية محلياً لـ «$name»"
            }
            _events.tryEmit(UiEvent.ShowMessage(actionMsg))
            if (_selectedCustomerId.value != null && _selectedCustomerId.value != customerId && draft.editingTransactionId == null) {
                // Stay on current unless user wanted otherwise
            }
        }
    }

    fun deleteTransaction(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.deleteTransaction(tx)
            _events.tryEmit(UiEvent.ShowUndoDelete(tx))
        }
    }

    fun undoDelete(tx: TransactionEntity) {
        viewModelScope.launch {
            repository.restoreTransaction(tx)
            _events.tryEmit(UiEvent.ShowMessage("تم استعادة العملية"))
        }
    }

    // ---- Customer CRUD ----
    fun openNewCustomerDialog() {
        _showNewCustomerDialog.value = true
    }

    fun dismissNewCustomerDialog() {
        _showNewCustomerDialog.value = false
    }

    fun createCustomer(name: String, phone: String, notes: String) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("يرجى إدخال اسم العميل"))
            return
        }
        viewModelScope.launch {
            val id = repository.createCustomer(clean, phone, notes)
            _showNewCustomerDialog.value = false
            _selectedCustomerId.value = id
            _events.tryEmit(UiEvent.ShowMessage("تم إنشاء سجل العميل «$clean»"))
        }
    }

    fun openEditCustomerDialog(customer: CustomerEntity) {
        _editingCustomerDialog.value = customer
    }

    fun dismissEditCustomerDialog() {
        _editingCustomerDialog.value = null
    }

    fun updateCustomer(customer: CustomerEntity, name: String, phone: String, notes: String) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("لا يمكن ترك اسم العميل فارغاً"))
            return
        }
        viewModelScope.launch {
            repository.updateCustomer(customer.copy(name = clean, phone = phone.trim(), notes = notes.trim()))
            _editingCustomerDialog.value = null
            _events.tryEmit(UiEvent.ShowMessage("تم تحديث بيانات العميل"))
        }
    }

    fun deleteCustomer(customer: CustomerEntity) {
        viewModelScope.launch {
            repository.deleteCustomer(customer)
            if (_selectedCustomerId.value == customer.id) {
                _selectedCustomerId.value = null
            }
            _events.tryEmit(UiEvent.ShowMessage("تم حذف سجل «${customer.name}»"))
        }
    }

    // ---- Export & Share ----
    fun openExportSheet(customerId: Long? = null) {
        _exportScopeCustomerId.value = customerId
        _lastExported.value = null
        _showExportSheet.value = true
    }

    fun dismissExportSheet() {
        _showExportSheet.value = false
    }

    fun exportReport(format: ExportFormat, saveToDevice: Boolean, shareImmediately: Boolean) {
        if (_isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val scopeId = _exportScopeCustomerId.value
                val report = if (scopeId != null) {
                    val customer = repository.getCustomerOnce(scopeId)
                        ?: run {
                            _events.tryEmit(UiEvent.ShowMessage("لم يتم العثور على العميل"))
                            return@launch
                        }
                    val txs = repository.getTransactionsForCustomerOnce(scopeId)
                    ExportReportBuilder.buildForCustomer(businessName.value, currency.value, customer, txs)
                } else {
                    val customers = repository.getAllCustomersOnce()
                    val txs = repository.getAllTransactionsOnce()
                    ExportReportBuilder.buildForAll(businessName.value, currency.value, customers, txs)
                }

                val hint = if (scopeId != null) "كشف_${report.scopeLabel}" else "تقرير_دفتر_الصوت"
                val file = ExportManager.generateFile(getApplication(), report, format, hint)
                repository.recordExport(file, format, report.scopeLabel)

                _lastExported.value = ExportResultReady(
                    file = file,
                    format = format,
                    scopeLabel = report.scopeLabel,
                    saveToDeviceAfter = saveToDevice,
                )

                when {
                    saveToDevice -> _events.tryEmit(UiEvent.TriggerSaveFile(file, format))
                    shareImmediately -> _events.tryEmit(
                        UiEvent.TriggerShareFile(file, format, "${report.title} - ${report.scopeLabel}")
                    )
                    else -> _events.tryEmit(UiEvent.ShowMessage("تم إنشاء ${format.arabicName} بنجاح"))
                }
            } catch (e: Exception) {
                _events.tryEmit(UiEvent.ShowMessage("تعذر إنشاء الملف: ${e.localizedMessage ?: "خطأ"}"))
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun shareTextReport(customerId: Long? = null) {
        viewModelScope.launch {
            val report = if (customerId != null) {
                val customer = repository.getCustomerOnce(customerId) ?: return@launch
                val txs = repository.getTransactionsForCustomerOnce(customerId)
                ExportReportBuilder.buildForCustomer(businessName.value, currency.value, customer, txs)
            } else {
                val customers = repository.getAllCustomersOnce()
                val txs = repository.getAllTransactionsOnce()
                ExportReportBuilder.buildForAll(businessName.value, currency.value, customers, txs)
            }
            val text = ExportReportBuilder.buildTextStatement(report)
            _events.tryEmit(UiEvent.TriggerShareText(text, "${report.title} - ${report.scopeLabel}"))
        }
    }

    fun handleSaveToUriResult(sourceFile: File, destinationUri: Uri?) {
        if (destinationUri == null) return
        viewModelScope.launch {
            val ok = ExportManager.copyFileToUri(getApplication(), sourceFile, destinationUri)
            if (ok) {
                _events.tryEmit(UiEvent.ShowMessage("تم حفظ الملف في الهاتف بنجاح"))
            } else {
                _events.tryEmit(UiEvent.ShowMessage("تعذر حفظ الملف في الموقع المحدد"))
            }
        }
    }

    fun shareHistoryEntry(entry: ExportHistoryEntity) {
        val file = File(entry.filePath)
        if (!file.exists()) {
            _events.tryEmit(UiEvent.ShowMessage("الملف غير موجود، أعد التصدير"))
            return
        }
        _events.tryEmit(UiEvent.TriggerShareFile(file, entry.exportFormat, entry.scopeLabel))
    }

    fun deleteHistoryEntry(entry: ExportHistoryEntity) {
        viewModelScope.launch {
            repository.deleteExportEntry(entry)
        }
    }

    // ---- Settings ----
    fun openSettings() {
        _showSettingsSheet.value = true
    }

    fun dismissSettings() {
        _showSettingsSheet.value = false
    }

    fun saveBackupFolder(uri: Uri?) {
        if (uri == null) return
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        preferences.setBackupFolderUri(uri.toString())
        _events.tryEmit(UiEvent.ShowMessage("تم اختيار مجلد النسخ الاحتياطي"))
    }

    fun setAutomaticBackup(enabled: Boolean) {
        if (enabled && preferences.backupFolderUri.value.isBlank()) {
            _events.tryEmit(UiEvent.ShowMessage("اختر مجلد الحفظ أولاً"))
            return
        }
        preferences.setAutomaticBackupEnabled(enabled)
        com.example.export.PeriodicStatementScheduler.configure(
            getApplication(), if (enabled) preferences.statementSchedule.value else "OFF"
        )
    }

    fun saveSettings(currency: String, businessName: String, speechLocale: String, statementSchedule: String) {
        if (currency.isBlank() || businessName.isBlank()) {
            _events.tryEmit(UiEvent.ShowMessage("يرجى اختيار العملة وكتابة اسم المتجر"))
            return
        }
        viewModelScope.launch {
            val currentCode = com.example.data.currencyCodeForSymbol(preferences.currency.value)
            val newCode = com.example.data.currencyCodeForSymbol(currency)
            val hasTransactions = repository.getAllTransactionsOnce().isNotEmpty()
            if (hasTransactions && currentCode != newCode) {
                _events.tryEmit(UiEvent.ShowMessage("لا يمكن تغيير العملة الأساسية بعد تسجيل عمليات؛ لتجنب خلط أرصدة عملات مختلفة. يلزم تنفيذ تحويل أرصدة أولاً."))
                return@launch
            }
            preferences.setCurrency(currency)
            preferences.setBusinessName(businessName.trim())
            preferences.setSpeechLocale(speechLocale)
            preferences.setStatementSchedule(statementSchedule)
            com.example.export.PeriodicStatementScheduler.configure(getApplication(), if (preferences.automaticBackupEnabled.value && preferences.backupFolderUri.value.isNotBlank()) statementSchedule else "OFF")
            preferences.setConfigured(true)
            _showSettingsSheet.value = false
            _events.tryEmit(UiEvent.ShowMessage("تم حفظ إعدادات المتجر والعملة والنسخ الدوري"))
        }
    }

    override fun onCleared() {
        speechController.stop()
        super.onCleared()
    }
}
