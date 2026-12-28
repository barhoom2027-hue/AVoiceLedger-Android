package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import kotlinx.coroutines.launch

@Composable
fun SupplierLedgerScreen(dao: LedgerDao, currency: String, onBackToCustomers: () -> Unit) {
    val suppliers by dao.observeAllSuppliers().collectAsState(initial = emptyList())
    val transactions by dao.observeAllSupplierTransactions().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var showSupplierDialog by remember { mutableStateOf(false) }
    var selectedSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.DEBIT) }
    var payment by remember { mutableStateOf(PaymentMethod.DEFERRED) }
    var showTransactionDialog by remember { mutableStateOf(false) }

    val credit = transactions.filter { it.transactionType == TransactionType.CREDIT }.sumOf { it.amount }
    val debit = transactions.filter { it.transactionType == TransactionType.DEBIT }.sumOf { it.amount }
    val cash = transactions.filter { it.payment == PaymentMethod.CASH }.sumOf { it.amount }
    val deferred = transactions.filter { it.payment == PaymentMethod.DEFERRED }.sumOf { it.amount }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("دفتر الموردين", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            TextButton(onClick = onBackToCustomers) { Text("العملاء") }
        }
        Surface(shape = RoundedCornerShape(24.dp), color = Color(0xFF0F5B4C), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ملخص حسابات الموردين", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column { Text("لنا عند الموردين", color = androidx.compose.ui.graphics.Color.White); Text("$credit $currency", color = androidx.compose.ui.graphics.Color(0xFF7AF0D2), fontWeight = FontWeight.Bold) }
                    Column { Text("مستحق علينا", color = androidx.compose.ui.graphics.Color.White); Text("$debit $currency", color = androidx.compose.ui.graphics.Color(0xFFFFB2AB), fontWeight = FontWeight.Bold) }
                }
                Text("نقداً: $cash $currency     آجل: $deferred $currency     الموردون: ${suppliers.size}", color = androidx.compose.ui.graphics.Color.White)
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { name = ""; phone = ""; showSupplierDialog = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { Text("إضافة مورد") }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            items(suppliers, key = { it.id }) { supplier ->
                val items = transactions.filter { it.supplierId == supplier.id }
                val balance = items.sumOf { if (it.transactionType == TransactionType.CREDIT) it.amount else -it.amount }
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth().clickable { selectedSupplier = supplier; showTransactionDialog = true }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(supplier.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (supplier.phone.isNotBlank()) Text(supplier.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text((if (balance >= 0) "لنا عنده: " else "مستحق علينا: ") + "${kotlin.math.abs(balance)} $currency", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        Text("عدد الحركات: ${items.size} • اضغط لإضافة حركة", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (showSupplierDialog) AlertDialog(onDismissRequest = { showSupplierDialog = false }, title = { Text("إضافة مورد") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("اسم المورد / الشركة") }, singleLine = true)
            OutlinedTextField(phone, { phone = it }, label = { Text("الهاتف") }, singleLine = true)
        }
    }, confirmButton = { TextButton(onClick = { if (name.isNotBlank()) scope.launch { dao.insertSupplier(SupplierEntity(name = name.trim(), phone = phone.trim())); showSupplierDialog = false } }) { Text("حفظ") } }, dismissButton = { TextButton(onClick = { showSupplierDialog = false }) { Text("إلغاء") } })
    if (showTransactionDialog && selectedSupplier != null) AlertDialog(onDismissRequest = { showTransactionDialog = false }, title = { Text("حركة للمورد: ${selectedSupplier!!.name}") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(subject, { subject = it }, label = { Text("العملية / البضاعة") }, singleLine = true)
            OutlinedTextField(amount, { amount = it }, label = { Text("المبلغ") }, singleLine = true)
            Text("الاتجاه المالي")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = type == TransactionType.CREDIT, onClick = { type = TransactionType.CREDIT }, label = { Text("لنا عنده") })
                FilterChip(selected = type == TransactionType.DEBIT, onClick = { type = TransactionType.DEBIT }, label = { Text("علينا له") })
            }
            Text("طريقة الدفع")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = payment == PaymentMethod.CASH, onClick = { payment = PaymentMethod.CASH }, label = { Text("نقداً / تحويل فوري") })
                FilterChip(selected = payment == PaymentMethod.DEFERRED, onClick = { payment = PaymentMethod.DEFERRED }, label = { Text("آجل") })
            }
        }
    }, confirmButton = { TextButton(onClick = { val value = amount.toDoubleOrNull(); val supplier = selectedSupplier; if (value != null && value > 0 && supplier != null) scope.launch { dao.insertSupplierTransaction(SupplierTransactionEntity(supplierId = supplier.id, subject = subject.ifBlank { "عملية" }, amount = value, type = type.code, paymentMethod = payment.code)); dao.updateSupplier(supplier.copy(updatedAt = System.currentTimeMillis())); showTransactionDialog = false; subject = ""; amount = "" } }) { Text("حفظ الحركة") } }, dismissButton = { TextButton(onClick = { showTransactionDialog = false }) { Text("إلغاء") } })
}
