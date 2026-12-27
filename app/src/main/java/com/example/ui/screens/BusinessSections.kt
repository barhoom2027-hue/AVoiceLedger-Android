package com.example.ui.screens

import android.Manifest
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CurrencyRateEntity
import com.example.data.SupplierEntity
import com.example.data.SupportedCurrencies
import com.example.ui.components.ContactPhonePickerButton

@Composable
fun SupplierManagementScreen(
    suppliers: List<SupplierEntity>,
    purchases: List<com.example.data.SupplierPurchaseEntity>,
    payments: List<com.example.data.SupplierPaymentEntity>,
    currency: String,
    onCreate: (String, String, String, String) -> Unit,
    onUpdate: (SupplierEntity, String, String, String, String) -> Unit,
    onDelete: (SupplierEntity) -> Unit,
    onCreatePurchase: (Long, String, String, String, String, String, String, Long) -> Unit,
    onDeletePurchase: (com.example.data.SupplierPurchaseEntity) -> Unit,
    onRecordPayment: (Long, String, String) -> Unit,
    onClose: () -> Unit,
) {
    var editing by remember { mutableStateOf<SupplierEntity?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("الكل") }
    var showEditor by remember { mutableStateOf(false) }
    var purchaseSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var itemName by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    var unitPrice by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("0") }
    var purchaseCurrency by remember { mutableStateOf("YER") }
    var purchaseNotes by remember { mutableStateOf("") }
    var paymentPurchase by remember { mutableStateOf<com.example.data.SupplierPurchaseEntity?>(null) }
    var paymentAmount by remember { mutableStateOf("") }
    var paymentNotes by remember { mutableStateOf("") }

    val visible = suppliers.filter { s ->
        (s.name.contains(query, true) || s.phone.contains(query, true)) &&
            when (filter) {
                "عليه رصيد" -> purchases.filter { it.supplierId == s.id }.sumOf { it.remainingAmount } > 0.005
                "متوازن" -> purchases.filter { it.supplierId == s.id }.sumOf { it.remainingAmount } <= 0.005
                else -> true
            }
    }
    val totalPurchases = purchases.sumOf { it.totalAmount }
    val totalPaid = purchases.sumOf { it.paidAmount }
    val totalRemaining = purchases.sumOf { it.remainingAmount }
    val deepGreen = androidx.compose.ui.graphics.Color(0xFF075B4B)
    val paleGreen = androidx.compose.ui.graphics.Color(0xFFE2F2EC)
    val debitRed = androidx.compose.ui.graphics.Color(0xFFB65C60)

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("الموردون", style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onClose) { Text("عودة") }
                }
                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp), color = deepGreen, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("إجمالي المتبقي للموردين", color = androidx.compose.ui.graphics.Color.White.copy(alpha = .8f))
                                Text("${com.example.voice.ArabicVoiceParser.formatDisplayAmount(totalRemaining)} $currency", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.headlineMedium)
                            }
                            TextButton(onClick = { editing = null; name = ""; phone = ""; address = ""; notes = ""; showEditor = true }) { Text("+ مورد", color = androidx.compose.ui.graphics.Color.White) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f).background(androidx.compose.ui.graphics.Color.White.copy(alpha = .12f), androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(10.dp)) {
                                Text("إجمالي التوريد", color = androidx.compose.ui.graphics.Color.White.copy(alpha = .8f))
                                Text(com.example.voice.ArabicVoiceParser.formatDisplayAmount(totalPurchases), color = androidx.compose.ui.graphics.Color.White)
                            }
                            Column(Modifier.weight(1f).background(androidx.compose.ui.graphics.Color.White.copy(alpha = .12f), androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(10.dp)) {
                                Text("المدفوع", color = androidx.compose.ui.graphics.Color.White.copy(alpha = .8f))
                                Text(com.example.voice.ArabicVoiceParser.formatDisplayAmount(totalPaid), color = androidx.compose.ui.graphics.Color(0xFF8DE1C9))
                            }
                        }
                        Text("${suppliers.size} مورد • ${purchases.size} فاتورة توريد", color = androidx.compose.ui.graphics.Color.White.copy(alpha = .9f))
                    }
                }
                OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true, label = { Text("ابحث باسم المورد أو رقم الهاتف") })
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("الكل", "عليه رصيد", "متوازن").forEach { option ->
                        FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option) })
                    }
                }
                Text("سجلات الموردين (${visible.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 6.dp))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 90.dp)) {
                    items(visible, key = { it.id }) { supplier ->
                        val rows = purchases.filter { it.supplierId == supplier.id }
                        val total = rows.sumOf { it.totalAmount }
                        val paidSum = rows.sumOf { it.paidAmount }
                        val remaining = rows.sumOf { it.remainingAmount }
                        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(supplier.name, style = MaterialTheme.typography.titleMedium)
                                        if (supplier.phone.isNotBlank()) Text(supplier.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("متبقي: ${com.example.voice.ArabicVoiceParser.formatDisplayAmount(remaining)}", color = if (remaining > .005) debitRed else deepGreen, style = MaterialTheme.typography.titleSmall)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("توريد: ${com.example.voice.ArabicVoiceParser.formatDisplayAmount(total)}", style = MaterialTheme.typography.bodySmall)
                                    Text("مدفوع: ${com.example.voice.ArabicVoiceParser.formatDisplayAmount(paidSum)}", style = MaterialTheme.typography.bodySmall, color = deepGreen)
                                }
                                if (rows.isNotEmpty()) {
                                    HorizontalDivider()
                                    rows.forEach { purchase ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(Modifier.weight(1f)) {
                                                Text("${purchase.itemName} • ${purchase.quantity}", style = MaterialTheme.typography.bodyMedium)
                                                Text("التاريخ: ${java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.getDefault()).format(java.util.Date(purchase.purchaseDate))}", style = MaterialTheme.typography.labelSmall)
                                                Text("الإجمالي ${purchase.totalAmount} • مدفوع ${purchase.paidAmount} • متبقي ${purchase.remainingAmount} ${purchase.currencyCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                payments.filter { it.supplierPurchaseId == purchase.id }.forEach { payment ->
                                                    Text("تسديد ${payment.amount} ${payment.currencyCode} بتاريخ ${java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.getDefault()).format(java.util.Date(payment.paymentDate))}", style = MaterialTheme.typography.labelSmall, color = deepGreen)
                                                }
                                            }
                                            Column {
                                                if (purchase.remainingAmount > 0.000001) TextButton(onClick = { paymentPurchase = purchase; paymentAmount = ""; paymentNotes = "" }) { Text("تسديد") }
                                                TextButton(onClick = { onDeletePurchase(purchase) }) { Text("حذف") }
                                            }
                                        }
                                    }
                                } else Text("لا توجد توريدات مسجلة", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    TextButton(onClick = { purchaseSupplier = supplier; itemName = ""; quantity = ""; unitPrice = ""; paid = "0"; purchaseCurrency = "YER"; purchaseNotes = "" }) { Text("+ بضاعة واردة") }
                                    TextButton(onClick = { editing = supplier; name = supplier.name; phone = supplier.phone; address = supplier.address; notes = supplier.notes; showEditor = true }) { Text("تعديل") }
                                    TextButton(onClick = { onDelete(supplier) }) { Text("حذف المورد", color = debitRed) }
                                }
                            }
                        }
                    }
                    if (visible.isEmpty()) item { Text("لا توجد نتائج مطابقة.") }
                }
            }
        }
    }
    if (showEditor) {
        PartyEditorDialog(
            title = if (editing == null) "إضافة مورد" else "تعديل المورد",
            initialName = name,
            initialPhone = phone,
            initialAddress = address,
            initialNotes = notes,
            showAddress = true,
            onDismiss = { showEditor = false },
            onConfirm = { newName, newPhone, newAddress, newNotes ->
                if (editing == null) onCreate(newName, newPhone, newAddress, newNotes)
                else onUpdate(editing!!, newName, newPhone, newAddress, newNotes)
                showEditor = false
            },
        )
    }
    paymentPurchase?.let { purchase ->
        AlertDialog(
            onDismissRequest = { paymentPurchase = null },
            title = { Text("تسجيل تسديد • ${purchase.itemName}") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("المتبقي: ${com.example.voice.ArabicVoiceParser.formatDisplayAmount(purchase.remainingAmount)} ${purchase.currencyCode}")
                VoiceOutlinedTextField(paymentAmount, { paymentAmount = it }, "مبلغ التسديد")
                VoiceOutlinedTextField(paymentNotes, { paymentNotes = it }, "ملاحظات")
            } },
            confirmButton = { TextButton(enabled = (paymentAmount.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0.0, onClick = { onRecordPayment(purchase.id, paymentAmount, paymentNotes); paymentPurchase = null }) { Text("حفظ التسديد") } },
            dismissButton = { TextButton(onClick = { paymentPurchase = null }) { Text("إلغاء") } },
        )
    }
    purchaseSupplier?.let { supplier ->
        SupplierPurchaseEntrySheet(
            suppliers = suppliers,
            initialSupplier = supplier,
            currency = purchaseCurrency,
            onDismiss = { purchaseSupplier = null },
            onSave = { selectedSupplier, description, amount, paidAmount, currencyCode, timestamp, notes ->
                onCreatePurchase(selectedSupplier.id, description, "1", amount, paidAmount, currencyCode, notes, timestamp)
                purchaseSupplier = null
            },
        )
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SupplierPurchaseEntrySheet(
    suppliers: List<SupplierEntity>,
    initialSupplier: SupplierEntity,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (SupplierEntity, String, String, String, String, Long, String) -> Unit,
) {
    var selectedSupplier by remember(initialSupplier) { mutableStateOf(initialSupplier) }
    var amount by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var cash by remember { mutableStateOf(true) }
    var phone by remember(initialSupplier) { mutableStateOf(initialSupplier.phone) }
    var notes by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showSupplierMenu by remember { mutableStateOf(false) }
    val amountValue = amount.trim().replace(',', '.').toDoubleOrNull()
    val dateLabel = java.text.SimpleDateFormat("yyyy/MM/dd", java.util.Locale.getDefault()).format(java.util.Date(selectedDate))
    val green = androidx.compose.ui.graphics.Color(0xFF075B4B)
    val paleGreen = androidx.compose.ui.graphics.Color(0xFFE9F5F0)
    val canSave = amountValue != null && amountValue > 0.0 && subject.isNotBlank()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .statusBarsPadding().navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("إضافة عملية توريد", style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onDismiss) { Text("عودة") }
                }
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("المبلغ ($currency) *") },
                    placeholder = { Text("0") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    textStyle = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.fillMaxWidth(),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                )
                Box {
                    OutlinedTextField(
                        value = selectedSupplier.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("اسم المورد *") },
                        trailingIcon = { TextButton(onClick = { showSupplierMenu = true }) { Text("اختيار") } },
                        modifier = Modifier.fillMaxWidth().clickable { showSupplierMenu = true },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                    )
                    DropdownMenu(expanded = showSupplierMenu, onDismissRequest = { showSupplierMenu = false }) {
                        suppliers.forEach { supplier ->
                            DropdownMenuItem(
                                text = { Text(supplier.name) },
                                onClick = { selectedSupplier = supplier; phone = supplier.phone; showSupplierMenu = false },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("العملية / الموضوع") },
                    placeholder = { Text("مثال: مواد خام، بضاعة، فاتورة توريد") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                )
                Text("طريقة الدفع (نقداً أو آجل)", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f).clickable { cash = true },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                        color = if (cash) androidx.compose.ui.graphics.Color(0xFFFFF1D5) else MaterialTheme.colorScheme.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(if (cash) 2.dp else 1.dp, if (cash) androidx.compose.ui.graphics.Color(0xFF9B741C) else MaterialTheme.colorScheme.outline),
                    ) {
                        Column(Modifier.padding(14.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            Text("نقداً", style = MaterialTheme.typography.titleMedium)
                            Text("دفع فوري / كاش", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f).clickable { cash = false },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                        color = if (!cash) paleGreen else MaterialTheme.colorScheme.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(if (!cash) 2.dp else 1.dp, if (!cash) green else MaterialTheme.colorScheme.outline),
                    ) {
                        Column(Modifier.padding(14.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            Text("آجل", style = MaterialTheme.typography.titleMedium)
                            Text("على الحساب / مؤجل", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f).height(62.dp)) {
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.Start) {
                            Text("التاريخ", style = MaterialTheme.typography.labelSmall)
                            Text(dateLabel)
                        }
                    }
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("هاتف المورد") },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone),
                        modifier = Modifier.weight(1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات إضافية (اختياري)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 3,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                )
                Row(
                    Modifier.fillMaxWidth().background(paleGreen, androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text("✓", color = green, style = MaterialTheme.typography.titleLarge)
                    Text("سيُحفظ سجل التوريد محلياً ضمن حساب المورد فقط.", color = green, style = MaterialTheme.typography.bodyMedium)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(58.dp)) { Text("إلغاء") }
                    Button(
                        onClick = { if (amountValue != null) onSave(selectedSupplier, subject.trim(), amountValue.toString(), if (cash) amountValue.toString() else "0", currency, selectedDate, notes.trim()) },
                        enabled = canSave,
                        modifier = Modifier.weight(1.5f).height(58.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = green),
                    ) { Text("موافقة وحفظ") }
                }
            }
        }
    }
    if (showDatePicker) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = selectedDate)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = { TextButton(onClick = { picker.selectedDateMillis?.let { selectedDate = it }; showDatePicker = false }) { Text("تأكيد") } },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") } },
        ) { DatePicker(state = picker) }
    }
}

@Composable
fun CurrencyManagementScreen(
    rates: List<CurrencyRateEntity>,
    onSaveRate: (String, String, String) -> Unit,
    onClose: () -> Unit,
) {
    var from by remember { mutableStateOf("USD") }
    var to by remember { mutableStateOf("YER") }
    var rateText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("1") }
    val rate = rates.firstOrNull { it.fromCurrency == from && it.toCurrency == to }?.rate
    val amount = amountText.replace(',', '.').toDoubleOrNull()
    val converted = if (rate != null && amount != null) amount * rate else null
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("تحويل العملات", style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onClose) { Text("عودة") }
                }
                Text("تحديد سعر الصرف يدوياً", style = MaterialTheme.typography.titleMedium)
                CurrencyPicker("من العملة", from) { from = it; rateText = "" }
                CurrencyPicker("إلى العملة", to) { to = it; rateText = "" }
                OutlinedTextField(rateText, { rateText = it }, label = { Text("قيمة العملة الأولى بالعملة الثانية") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(onClick = { onSaveRate(from, to, rateText) }, modifier = Modifier.fillMaxWidth(), enabled = from != to && rateText.replace(',', '.').toDoubleOrNull()?.let { it > 0.0 } == true) { Text("حفظ سعر الصرف") }
                HorizontalDivider()
                Text("حاسبة التحويل", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(amountText, { amountText = it }, label = { Text("المبلغ") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text(if (converted != null) "النتيجة: ${"%.4f".format(converted)} ${to}" else "أدخل سعر الصرف أولاً لحساب التحويل.")
                Text("سعر الصرف الحالي: ${rate?.toString() ?: "غير محدد"}")
                HorizontalDivider()
                Text("أسعار الصرف المحفوظة", style = MaterialTheme.typography.titleMedium)
                LazyColumn {
                    items(rates, key = { it.fromCurrency + it.toCurrency }) {
                        Text("1 ${it.fromCurrency} = ${it.rate} ${it.toCurrency}", modifier = Modifier.padding(vertical = 5.dp))
                    }
                    if (rates.isEmpty()) item { Text("لا توجد أسعار صرف محفوظة.") }
                }
            }
        }
    }
}

@Composable
private fun CurrencyPicker(label: String, selected: String, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(SupportedCurrencies.firstOrNull { it.code == selected }?.let { "${it.name} (${it.code})" } ?: selected)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                SupportedCurrencies.forEach { option ->
                    DropdownMenuItem(text = { Text("${option.name} (${option.code})") }, onClick = {
                        onSelected(option.code); expanded = false
                    })
                }
            }
        }
    }
}

/** Records Arabic speech and sends the audio to the VoiceLedger AI transcription service. */
@Composable
private fun VoiceOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    singleLine: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isTranscribing by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    fun startRecording() {
        try {
            val file = File(context.cacheDir, "supplier-voice-${System.currentTimeMillis()}.m4a")
            val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            active.setAudioSource(MediaRecorder.AudioSource.MIC)
            active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            active.setAudioEncodingBitRate(128000)
            active.setAudioSamplingRate(44100)
            active.setMaxDuration(60000)
            active.setOutputFile(file.absolutePath)
            active.prepare()
            active.start()
            recorder = active
            recordingFile = file
            isRecording = true
            status = "جارٍ التسجيل... اضغط لإيقاف التسجيل"
        } catch (error: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            recordingFile?.delete()
            recordingFile = null
            isRecording = false
            status = "تعذر بدء التسجيل: ${error.localizedMessage ?: "تحقق من الميكروفون"}"
        }
    }

    fun stopAndTranscribe() {
        val active = recorder ?: return
        val file = recordingFile
        recorder = null
        recordingFile = null
        isRecording = false
        try {
            active.stop()
        } catch (_: Exception) {
            file?.delete()
            runCatching { active.release() }
            status = "التسجيل قصير أو لم يتم التقاط صوت. أعد المحاولة."
            return
        }
        runCatching { active.reset() }
        runCatching { active.release() }
        if (file == null || !file.exists() || file.length() <= 1000L) {
            file?.delete()
            status = "التسجيل قصير جداً. أعد المحاولة."
            return
        }
        isTranscribing = true
        status = "جارٍ تحويل الصوت إلى نص بالذكاء الاصطناعي..."
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    com.example.voice.VoiceLedgerAiClient.transcribeAudio(file, emptyList())
                }
                val transcript = result.transcript.trim()
                if (transcript.isNotBlank()) {
                    onValueChange(if (value.isBlank()) transcript else value.trimEnd() + " " + transcript)
                    status = "تم تحويل الصوت إلى نص"
                } else {
                    status = "لم يتم استخراج نص واضح من التسجيل."
                }
            } catch (error: Exception) {
                status = "تعذر التحويل بالذكاء الاصطناعي: ${error.localizedMessage ?: "تحقق من الاتصال"}"
            } finally {
                file.delete()
                isTranscribing = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startRecording() else status = "يلزم السماح باستخدام الميكروفون."
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recordingFile?.delete()
            recorder = null
            recordingFile = null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = singleLine,
            trailingIcon = {
                IconButton(
                    enabled = !isTranscribing,
                    onClick = {
                        if (isRecording) stopAndTranscribe()
                        else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ) {
                    Icon(
                        if (isRecording) Icons.Rounded.Mic else Icons.Rounded.Mic,
                        contentDescription = if (isRecording) "إيقاف التسجيل" else "تسجيل صوتي بالذكاء الاصطناعي",
                        tint = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            },
        )
        if (status.isNotBlank()) {
            Text(status, style = MaterialTheme.typography.labelSmall, color = if (status.startsWith("تعذر") || status.startsWith("يلزم")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
        if (isRecording) {
            TextButton(onClick = { stopAndTranscribe() }) { Text("إيقاف التسجيل وتحويله إلى نص") }
        }
    }
}


/**
 * Shared editor used by customer and supplier records so both forms keep the
 * same layout, spacing, voice-entry controls and contact-picker behaviour.
 * Persistence remains in the caller, keeping customer and supplier records separate.
 */
@Composable
fun PartyEditorDialog(
    title: String,
    initialName: String = "",
    initialPhone: String = "",
    initialAddress: String = "",
    initialNotes: String = "",
    showAddress: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, address: String, notes: String) -> Unit,
) {
    var name by remember(title, initialName, initialPhone, initialAddress, initialNotes) { mutableStateOf(initialName) }
    var phone by remember(title, initialName, initialPhone, initialAddress, initialNotes) { mutableStateOf(initialPhone) }
    var address by remember(title, initialName, initialPhone, initialAddress, initialNotes) { mutableStateOf(initialAddress) }
    var notes by remember(title, initialName, initialPhone, initialAddress, initialNotes) { mutableStateOf(initialNotes) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f),
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 680.dp)
                   .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp))
                VoiceOutlinedTextField(name, { name = it }, "الاسم")
                ContactPhonePickerButton { pickedName, pickedPhone ->
                    if (name.isBlank()) name = pickedName
                    if (pickedPhone.isNotBlank()) phone = pickedPhone
                }
                VoiceOutlinedTextField(phone, { phone = it }, "رقم الهاتف")
                if (showAddress) VoiceOutlinedTextField(address, { address = it }, "العنوان")
                VoiceOutlinedTextField(notes, { notes = it }, "ملاحظات", singleLine = false)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp, androidx.compose.ui.Alignment.End),
                ) {
                    TextButton(onClick = onDismiss) { Text("إلغاء") }
                    TextButton(
                        enabled = name.isNotBlank(),
                        onClick = { onConfirm(name.trim(), phone.trim(), address.trim(), notes.trim()) },
                    ) { Text("حفظ") }
                }
            }
        }
    }
}
