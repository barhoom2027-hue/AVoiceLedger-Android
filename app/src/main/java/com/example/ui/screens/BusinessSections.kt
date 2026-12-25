package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CurrencyRateEntity
import com.example.data.SupplierEntity
import com.example.data.SupportedCurrencies

@Composable
fun SupplierManagementScreen(
    suppliers: List<SupplierEntity>,
    onCreate: (String, String, String, String) -> Unit,
    onUpdate: (SupplierEntity, String, String, String, String) -> Unit,
    onDelete: (SupplierEntity) -> Unit,
    onClose: () -> Unit,
) {
    var editing by remember { mutableStateOf<SupplierEntity?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("إدارة الموردين", style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onClose) { Text("عودة") }
                }
                Button(onClick = {
                    editing = null; name = ""; phone = ""; address = ""; notes = ""; showEditor = true
                }, modifier = Modifier.fillMaxWidth()) { Text("إضافة مورد") }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suppliers, key = { it.id }) { supplier ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(supplier.name, style = MaterialTheme.typography.titleMedium)
                                if (supplier.phone.isNotBlank()) Text("الهاتف: ${supplier.phone}")
                                if (supplier.address.isNotBlank()) Text("العنوان: ${supplier.address}")
                                if (supplier.notes.isNotBlank()) Text(supplier.notes)
                                Row {
                                    TextButton(onClick = {
                                        editing = supplier; name = supplier.name; phone = supplier.phone
                                        address = supplier.address; notes = supplier.notes; showEditor = true
                                    }) { Text("تعديل") }
                                    TextButton(onClick = { onDelete(supplier) }) { Text("حذف") }
                                }
                            }
                        }
                    }
                    if (suppliers.isEmpty()) item { Text("لا توجد سجلات موردين بعد.") }
                }
            }
        }
    }
    if (showEditor) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text(if (editing == null) "مورد جديد" else "تعديل المورد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("اسم المورد") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text("رقم الهاتف") }, singleLine = true)
                    OutlinedTextField(address, { address = it }, label = { Text("العنوان") }, singleLine = true)
                    OutlinedTextField(notes, { notes = it }, label = { Text("ملاحظات") })
                }
            },
            confirmButton = { TextButton(onClick = {
                if (editing == null) onCreate(name, phone, address, notes)
                else onUpdate(editing!!, name, phone, address, notes)
                showEditor = false
            }) { Text("حفظ") } },
            dismissButton = { TextButton(onClick = { showEditor = false }) { Text("إلغاء") } },
        )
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
