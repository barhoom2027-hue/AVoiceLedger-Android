package com.example.subscription

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubscriptionScreen(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val user = FirebaseAuth.getInstance().currentUser
    val adminCandidate = user?.isEmailVerified == true &&
        user.email.equals("barhoom2027@gmail.com", ignoreCase = true)

    var snapshot by remember { mutableStateOf<SubscriptionSnapshot?>(null) }
    var requests by remember { mutableStateOf<List<AdminPaymentRequest>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("الكريمي") }
    var currency by remember { mutableStateOf("YER") }
    var amount by remember { mutableStateOf("") }
    var reference by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var showAdmin by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            loading = true
            try {
                snapshot = withContext(Dispatchers.IO) { SubscriptionApi.status() }
                if (adminCandidate && showAdmin) {
                    requests = withContext(Dispatchers.IO) { SubscriptionApi.adminRequests() }
                }
                message = ""
            } catch (error: Exception) {
                message = error.localizedMessage ?: "تعذر تحميل حالة الاشتراك"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    fun refreshAdmin() {
        scope.launch {
            busy = true
            try {
                requests = withContext(Dispatchers.IO) { SubscriptionApi.adminRequests() }
                message = ""
            } catch (error: Exception) {
                message = error.localizedMessage ?: "تعذر تحميل طلبات الدفع"
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("الاشتراك والتحويل الصوتي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = onClose) { Text("إغلاق") }
        }
        Text("التسجيل اليدوي وإدارة العملاء والديون والمدفوعات تبقى مجانية. الاشتراك خاص بالتحويل الصوتي فقط.")
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("حالة الاشتراك", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (loading && snapshot == null) {
                    CircularProgressIndicator()
                } else {
                    val state = snapshot
                    Text(
                        when (state?.status) {
                            "trial_available" -> "التجربة المجانية متاحة. تبدأ عند أول تحويل صوتي."
                            "trialing" -> "أنت في الفترة المجانية حتى ${formatDate(state.trialEndsAt)}."
                            "active" -> "اشتراكك نشط حتى ${formatDate(state.expiresAt)}."
                            "pending_payment" -> "طلب الدفع قيد المراجعة. لا ترسل طلباً آخر قبل انتهاء المراجعة."
                            "expired" -> "انتهت الفترة المجانية أو الاشتراك. أرسل طلب الدفع لتفعيل التحويل الصوتي."
                            else -> "تعذر تحديد حالة الاشتراك."
                        }
                    )
                    if (state?.status == "pending_payment") {
                        state.pendingPayment?.let {
                            Text("وسيلة الدفع: ${it.method} | المبلغ: ${it.amount} ${it.currency}")
                            Text("رقم العملية: ${it.transactionRef}")
                        }
                    }
                }
                OutlinedButton(onClick = { refresh() }, enabled = !loading && !busy) { Text("تحديث الحالة") }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("قيمة الاشتراك", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("2 دولار أمريكي لمدة 30 يوماً، أو ما يعادلها بعملة الدفع. يتم اعتماد سعر التحويل عند مراجعة المشرف.")
                Text("وسائل الدفع: الكريمي، كاش، ون كاش.")
                Text("رقم الاستقبال: 774184774", fontWeight = FontWeight.SemiBold)
            }
        }

        if (snapshot?.status == "expired" || snapshot?.status == "trial_available") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إرسال طلب اشتراك", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("اختر وسيلة الدفع:")
                    listOf("الكريمي", "كاش", "ون كاش").forEach { option ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = method == option, onClick = { method = option }, enabled = !busy)
                            Text(option)
                        }
                    }
                    Text("عملة المبلغ المدفوع:")
                    listOf("YER" to "ريال يمني", "USD" to "دولار", "SAR" to "ريال سعودي").forEach { (code, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = currency == code, onClick = { currency = code }, enabled = !busy)
                            Text(label)
                        }
                    }
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter { ch -> ch.isDigit() || ch == '.' }.take(14) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("المبلغ الذي حولته") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        enabled = !busy,
                    )
                    OutlinedTextField(
                        value = reference,
                        onValueChange = { reference = it.take(120) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("رقم / مرجع عملية الدفع") },
                        singleLine = true,
                        enabled = !busy,
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("ملاحظة اختيارية") },
                        enabled = !busy,
                    )
                    Button(
                        onClick = {
                            val parsedAmount = amount.toDoubleOrNull()
                            if (parsedAmount == null || parsedAmount <= 0.0 || reference.trim().length < 4) {
                                message = "أدخل المبلغ الصحيح ورقم عملية الدفع."
                            } else {
                                scope.launch {
                                    busy = true
                                    try {
                                        withContext(Dispatchers.IO) {
                                            SubscriptionApi.submitPayment(method, parsedAmount, currency, reference.trim(), note.trim())
                                        }
                                        message = "تم إرسال طلب الدفع للمراجعة. لن يتفعل الاشتراك قبل موافقة الإدارة."
                                        amount = ""
                                        reference = ""
                                        note = ""
                                        snapshot = withContext(Dispatchers.IO) { SubscriptionApi.status() }
                                    } catch (error: Exception) {
                                        message = error.localizedMessage ?: "تعذر إرسال طلب الدفع"
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                    ) {
                        if (busy) CircularProgressIndicator()
                        else Text("إرسال طلب الاشتراك")
                    }
                }
            }
        }

        if (adminCandidate) {
            Spacer(
                modifier = Modifier.fillMaxWidth().height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
            OutlinedButton(
                onClick = {
                    showAdmin = !showAdmin
                    if (showAdmin) refreshAdmin()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
            ) { Text(if (showAdmin) "إخفاء لوحة الإدارة" else "لوحة إدارة الاشتراكات") }
            if (showAdmin) {
                Text("طلبات الدفع المعلقة: ${requests.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { refreshAdmin() }, enabled = !busy) { Text("تحديث الطلبات") }
                if (requests.isEmpty()) Text("لا توجد طلبات دفع معلقة.")
                requests.forEach { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("الحساب: ${item.uid}", style = MaterialTheme.typography.bodySmall)
                            Text("الوسيلة: ${item.method}")
                            Text("المبلغ: ${item.amount} ${item.currency}")
                            Text("رقم العملية: ${item.transactionRef}", fontWeight = FontWeight.SemiBold)
                            if (item.note.isNotBlank()) Text("ملاحظة: ${item.note}")
                            Text("تاريخ الطلب: ${formatDate(item.createdAt)}")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            try {
                                                withContext(Dispatchers.IO) { SubscriptionApi.approve(item.id) }
                                                message = "تمت الموافقة وتفعيل الاشتراك لمدة 30 يوماً."
                                                requests = withContext(Dispatchers.IO) { SubscriptionApi.adminRequests() }
                                                snapshot = withContext(Dispatchers.IO) { SubscriptionApi.status() }
                                            } catch (error: Exception) {
                                                message = error.localizedMessage ?: "تعذرت الموافقة"
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f),
                                ) { Text("موافقة") }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            try {
                                                withContext(Dispatchers.IO) { SubscriptionApi.reject(item.id, "لم يتم تأكيد وصول الدفعة") }
                                                message = "تم رفض طلب الدفع."
                                                requests = withContext(Dispatchers.IO) { SubscriptionApi.adminRequests() }
                                            } catch (error: Exception) {
                                                message = error.localizedMessage ?: "تعذر رفض الطلب"
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f),
                                ) { Text("رفض") }
                            }
                        }
                    }
                }
            }
        }

        if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
    }
}

private fun formatDate(seconds: Long?): String {
    if (seconds == null || seconds <= 0L) return "غير محدد"
    return SimpleDateFormat("yyyy/MM/dd", Locale("ar")).format(Date(seconds * 1000L))
}
