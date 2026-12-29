package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.provider.ContactsContract
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.example.data.CustomerEntity
import com.example.data.PaymentMethod
import com.example.data.TransactionType
import com.example.ui.RecordEditorDraft
import com.example.ui.theme.LedgerTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordApprovalSheet(
    initialDraft: RecordEditorDraft,
    existingCustomers: List<CustomerEntity>,
    currency: String,
    onApproveSave: (RecordEditorDraft) -> Unit,
    onReRecordVoice: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    var draft by remember(initialDraft) { mutableStateOf(initialDraft) }
    val contactPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            result.data?.data?.let { contactUri ->
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                )
                context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val phoneIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                        val selectedName = if (nameIndex >= 0) cursor.getString(nameIndex).orEmpty() else ""
                        val selectedPhone = if (phoneIndex >= 0) cursor.getString(phoneIndex).orEmpty() else ""
                        draft = draft.copy(
                            customerName = selectedName.ifBlank { draft.customerName },
                            customerPhone = selectedPhone,
                            customerIdHint = existingCustomers.firstOrNull { it.name.equals(selectedName, ignoreCase = true) }?.id
                                ?: draft.customerIdHint,
                        )
                    }
                }
            }
        }
    }
    var showDatePicker by remember { mutableStateOf(false) }
    val financial = LedgerTheme.financial

    val isEditing = draft.editingTransactionId != null

    val matchingCustomers = remember(draft.customerName, existingCustomers) {
        val q = draft.customerName.trim().lowercase()
        if (q.isEmpty()) existingCustomers.take(6)
        else existingCustomers.filter { it.name.lowercase().contains(q) }.take(6)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isEditing -> "تعديل العملية"
                            draft.isVoiceEntry -> "تأكيد وموافقة القيمة الصوتية"
                            else -> "إضافة عملية جديدة"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "يمكنك تعديل أي قيمة قبل الضغط على «موافقة وحفظ»",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_approval_sheet_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "إغلاق")
                }
            }

            // Raw Voice Transcript Preview Card
            if (draft.isVoiceEntry && draft.rawTranscript.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = financial.goldContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, financial.goldAccent.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = financial.onGoldContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "النص الصوتي الملتقط:",
                                style = MaterialTheme.typography.labelSmall,
                                color = financial.onGoldContainer.copy(alpha = 0.8f),
                            )
                            Text(
                                text = "«${draft.rawTranscript}»",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = financial.onGoldContainer,
                            )
                        }
                        if (!isEditing) {
                            IconButton(
                                onClick = onReRecordVoice,
                                modifier = Modifier.testTag("re_record_voice_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Mic,
                                    contentDescription = "إعادة التسجيل الصوتي",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            if (draft.isVoiceEntry) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (draft.analysisSource == com.example.ui.AnalysisSource.GEMINI)
                        MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth().testTag("analysis_source_indicator"),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = draft.analysisSource.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (draft.analysisSource == com.example.ui.AnalysisSource.GEMINI)
                                MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        draft.aiModel?.let { model ->
                            Text(
                                text = "المحرك: $model",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        draft.analysisError?.let { reason ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "سبب تعذر الاتصال: $reason",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (draft.operations.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                val debitTotal = draft.operations.filter { it.type == TransactionType.DEBIT }
                    .sumOf { it.amountText.replace(",", "").toDoubleOrNull() ?: 0.0 }
                val creditTotal = draft.operations.filter { it.type == TransactionType.CREDIT }
                    .sumOf { it.amountText.replace(",", "").toDoubleOrNull() ?: 0.0 }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth().testTag("voice_operations_review"),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("مراجعة العمليات المستخرجة (${draft.operations.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("عليه: ${"%.2f".format(debitTotal)} $currency | له: ${"%.2f".format(creditTotal)} $currency | الصافي: ${"%.2f".format(debitTotal-creditTotal)} $currency",
                            style = MaterialTheme.typography.bodySmall)
                        draft.operations.forEachIndexed { index, operation ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("العملية ${index + 1}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                OutlinedTextField(
                                    value = operation.subject,
                                    onValueChange = { value -> draft = draft.copy(operations = draft.operations.toMutableList().also { it[index] = operation.copy(subject = value) }) },
                                    label = { Text("وصف العملية") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = operation.amountText,
                                    onValueChange = { value -> draft = draft.copy(operations = draft.operations.toMutableList().also { it[index] = operation.copy(amountText = value) }) },
                                    label = { Text("المبلغ ($currency)") }, singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SegmentedChoiceCard("عليه", "مدين", Icons.Rounded.ArrowUpward,
                                        operation.type == TransactionType.DEBIT, financial.debit, financial.debitBg,
                                        { draft = draft.copy(operations = draft.operations.toMutableList().also { it[index] = operation.copy(type = TransactionType.DEBIT) }) },
                                        Modifier.weight(1f))
                                    SegmentedChoiceCard("له", "دائن", Icons.Rounded.ArrowDownward,
                                        operation.type == TransactionType.CREDIT, financial.credit, financial.creditBg,
                                        { draft = draft.copy(operations = draft.operations.toMutableList().also { it[index] = operation.copy(type = TransactionType.CREDIT) }) },
                                        Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SegmentedChoiceCard("نقداً", "مدفوع", Icons.Rounded.Payments,
                                        operation.paymentMethod == PaymentMethod.CASH, financial.goldAccent, financial.goldContainer,
                                        { draft = draft.copy(operations = draft.operations.toMutableList().also { it[index] = operation.copy(paymentMethod = PaymentMethod.CASH) }) },
                                        Modifier.weight(1f))
                                    SegmentedChoiceCard("آجل", "مؤجل", Icons.Rounded.Schedule,
                                        operation.paymentMethod == PaymentMethod.DEFERRED, financial.deferred, financial.deferredBg,
                                        { draft = draft.copy(operations = draft.operations.toMutableList().also { it[index] = operation.copy(paymentMethod = PaymentMethod.DEFERRED) }) },
                                        Modifier.weight(1f))
                                }
                            }
                            if (index != draft.operations.lastIndex) androidx.compose.material3.HorizontalDivider()
                        }
                    }
                }
            }

            // Type Selector: عليه vs له
            Text(
                text = "نوع العملية (له أو عليه)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SegmentedChoiceCard(
                    label = "عليه (مدين)",
                    subtitle = "مبلغ على العميل",
                    icon = Icons.Rounded.ArrowUpward,
                    selected = draft.type == TransactionType.DEBIT,
                    activeColor = financial.debit,
                    activeBg = financial.debitBg,
                    onClick = { draft = draft.copy(type = TransactionType.DEBIT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("select_type_debit"),
                )
                SegmentedChoiceCard(
                    label = "له (دائن)",
                    subtitle = "مبلغ للعميل / دفعة",
                    icon = Icons.Rounded.ArrowDownward,
                    selected = draft.type == TransactionType.CREDIT,
                    activeColor = financial.credit,
                    activeBg = financial.creditBg,
                    onClick = { draft = draft.copy(type = TransactionType.CREDIT) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("select_type_credit"),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Amount Input (Prominent & Crisp)
            OutlinedTextField(
                value = draft.amountText,
                onValueChange = { draft = draft.copy(amountText = it) },
                label = { Text(if (draft.items.isNotEmpty()) "إجمالي المعاملة ($currency) *" else "المبلغ ($currency) *") },
                placeholder = { Text("0") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (draft.type == TransactionType.CREDIT) financial.credit else financial.debit,
                ),
                suffix = {
                    Text(
                        text = currency,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("amount_input"),
            )

            if (draft.items.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().testTag("voice_multi_item_preview"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Text(
                            text = "تفاصيل المعاملة الصوتية — ${draft.items.size} بند",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        draft.items.forEachIndexed { index, item ->
                            val quantity = item.quantity?.toString() ?: "غير محددة"
                            val unitPrice = item.unitPrice?.toString() ?: "غير محدد"
                            val total = item.total?.toString() ?: "يحتاج مراجعة"
                            Text(
                                text = "${index + 1}. ${item.name} | كمية: $quantity | سعر الوحدة: $unitPrice | الإجمالي: $total",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        val complete = draft.items.all { it.total != null }
                        Text(
                            text = if (complete) "تم احتساب مجموع البنود في حقل المبلغ أعلاه."
                                   else "تنبيه: توجد أسعار أو كميات غير مكتملة. راجع البنود وأدخل الإجمالي الصحيح قبل الحفظ.",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Customer Name Input
            OutlinedTextField(
                value = draft.customerName,
                onValueChange = { newName ->
                    val exact = existingCustomers.firstOrNull { it.name.trim() == newName.trim() }
                    draft = draft.copy(
                        customerName = newName,
                        customerIdHint = exact?.id ?: if (draft.lockCustomer) draft.customerIdHint else null,
                    )
                },
                label = { Text("اسم العميل *") },
                placeholder = { Text("مثال: محمد أحمد") },
                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                singleLine = true,
                enabled = !draft.lockCustomer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_name_input"),
            )

            // Existing customer suggestion chips
            if (!draft.lockCustomer && matchingCustomers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    matchingCustomers.forEach { customer ->
                        val isSelected = draft.customerIdHint == customer.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    draft = draft.copy(
                                        customerIdHint = customer.id,
                                        customerName = customer.name,
                                        customerPhone = customer.phone,
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = customer.name,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Subject / Operation Description
            OutlinedTextField(
                value = draft.subject,
                onValueChange = { draft = draft.copy(subject = it) },
                label = { Text("العملية / الموضوع") },
                placeholder = { Text("مثال: بضاعة، دفعة حساب، فاتورة...") },
                minLines = 1,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subject_input"),
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Payment Method Selector: نقداً vs آجل
            Text(
                text = "طريقة الدفع (نقداً أو آجل)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SegmentedChoiceCard(
                    label = "نقداً",
                    subtitle = "دفع فوري / كاش",
                    icon = Icons.Rounded.Payments,
                    selected = draft.paymentMethod == PaymentMethod.CASH,
                    activeColor = financial.cash,
                    activeBg = financial.cashBg,
                    onClick = { draft = draft.copy(paymentMethod = PaymentMethod.CASH) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("select_payment_cash"),
                )
                SegmentedChoiceCard(
                    label = "آجل",
                    subtitle = "على الحساب / مؤجل",
                    icon = Icons.Rounded.Schedule,
                    selected = draft.paymentMethod == PaymentMethod.DEFERRED,
                    activeColor = financial.deferred,
                    activeBg = financial.deferredBg,
                    onClick = { draft = draft.copy(paymentMethod = PaymentMethod.DEFERRED) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("select_payment_deferred"),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Date & Optional Phone Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        .clickable { showDatePicker = true }
                        .testTag("pick_date_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = "تاريخ العملية",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "التاريخ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${formatDateOnly(draft.timestamp)}  ${formatTimeOnly(draft.timestamp)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = draft.customerPhone,
                    onValueChange = { draft = draft.copy(customerPhone = it) },
                    label = { Text("هاتف العميل") },
                    leadingIcon = { Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
                                contactPicker.launch(intent)
                            },
                            modifier = Modifier.testTag("pick_customer_phone_contact"),
                        ) {
                            Icon(Icons.Rounded.Contacts, contentDescription = "اختيار رقم من جهات الاتصال")
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("customer_phone_input"),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Notes
            OutlinedTextField(
                value = draft.notes,
                onValueChange = { draft = draft.copy(notes = it) },
                label = { Text("ملاحظات إضافية (اختياري)") },
                shape = RoundedCornerShape(14.dp),
                minLines = 1,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notes_input"),
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Explicit Verification Hint
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "يُحفظ السجل محلياً على هاتفك فقط دون حاجة لتسجيل الدخول",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action Buttons: موافقة وحفظ | إلغاء
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { onApproveSave(draft) },
                    modifier = Modifier
                        .weight(1.7f)
                        .height(54.dp)
                        .testTag("approve_save_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                    ),
                ) {
                    Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isEditing) "حفظ التعديلات" else "موافقة وحفظ",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .testTag("cancel_draft_button"),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("إلغاء", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = draft.timestamp)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            val current = Calendar.getInstance().apply { timeInMillis = draft.timestamp }
                            val selected = Calendar.getInstance().apply {
                                timeInMillis = picked
                                set(Calendar.HOUR_OF_DAY, current.get(Calendar.HOUR_OF_DAY))
                                set(Calendar.MINUTE, current.get(Calendar.MINUTE))
                                set(Calendar.SECOND, current.get(Calendar.SECOND))
                                set(Calendar.MILLISECOND, current.get(Calendar.MILLISECOND))
                            }
                            draft = draft.copy(timestamp = selected.timeInMillis)
                        }
                        showDatePicker = false
                    }
                ) { Text("تأكيد") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("إلغاء") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}


private fun formatTimeOnly(timestamp: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))

@Composable
private fun SegmentedChoiceCard(
    label: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeColor: Color,
    activeBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) activeBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val borderColor = if (selected) activeColor else MaterialTheme.colorScheme.outline
    val contentColor = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier
            .border(if (selected) 1.8.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) activeColor.copy(alpha = 0.14f) else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) activeColor else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
