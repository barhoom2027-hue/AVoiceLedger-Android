package com.example.independent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndependentLedgerScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val database = remember(context) { IndependentLedgerDatabase.getInstance(context) }
    val dao = remember(database) { database.independentDao() }
    val parties by dao.observeParties().collectAsState(initial = emptyList())
    val entries by dao.observeEntries().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var selectedPartyId by remember { mutableStateOf<Long?>(null) }
    var showPartyDialog by remember { mutableStateOf(false) }
    var showEntryDialog by remember { mutableStateOf(false) }
    var partyName by remember { mutableStateOf("") }
    var partyPhone by remember { mutableStateOf("") }
    var partyNotes by remember { mutableStateOf("") }
    var entryDescription by remember { mutableStateOf("") }
    var entryAmount by remember { mutableStateOf("") }
    var entryType by remember { mutableStateOf("DEBIT") }
    var entryCurrency by remember { mutableStateOf("YER") }

    val selectedParty = parties.firstOrNull { it.id == selectedPartyId }
    val partyEntries = entries.filter { it.partyId == selectedPartyId }
    val debit = partyEntries.filter { it.type == "DEBIT" }.sumOf { it.amount }
    val credit = partyEntries.filter { it.type == "CREDIT" }.sumOf { it.amount }
    val balance = debit - credit

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selectedParty == null) "الدفتر المستقل" else selectedParty.name) },
                navigationIcon = { TextButton(onClick = { if (selectedParty != null) selectedPartyId = null else onClose() }) { Text(if (selectedParty != null) "رجوع" else "إغلاق") } }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                if (selectedParty == null) {
                    partyName = ""; partyPhone = ""; partyNotes = ""; showPartyDialog = true
                } else {
                    entryDescription = ""; entryAmount = ""; entryType = "DEBIT"; entryCurrency = "YER"; showEntryDialog = true
                }
            }) { Text(if (selectedParty == null) "عميل +" else "عملية +") }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("مساحة مستقلة تماماً", fontWeight = FontWeight.Bold)
                    Text("سجلات هذا الدفتر محفوظة في قاعدة بيانات منفصلة ولا تختلط بالدفتر الأساسي.")
                }
            }
            if (selectedParty == null) {
                Text("العملاء والسجلات المستقلة", style = MaterialTheme.typography.titleLarge)
                Text("عدد العملاء: ${parties.size}")
                if (parties.isEmpty()) {
                    Text("لا توجد سجلات بعد. أضف أول عميل من زر الإضافة.")
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(parties, key = { it.id }) { party ->
                            val rows = entries.filter { it.partyId == party.id }
                            val net = rows.filter { it.type == "DEBIT" }.sumOf { it.amount } - rows.filter { it.type == "CREDIT" }.sumOf { it.amount }
                            Card(Modifier.fillMaxWidth().clickable { selectedPartyId = party.id }) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(party.name, fontWeight = FontWeight.Bold)
                                        if (party.phone.isNotBlank()) Text(party.phone, style = MaterialTheme.typography.bodySmall)
                                        Text("عدد العمليات: ${rows.size}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Column {
                                        Text("الرصيد", style = MaterialTheme.typography.labelSmall)
                                        Text("${"%.2f".format(Locale.US, net)} ر.ي", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Text("ملخص الحساب", style = MaterialTheme.typography.titleLarge)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("عليه: ${"%.2f".format(Locale.US, debit)}")
                        Text("له: ${"%.2f".format(Locale.US, credit)}")
                        Text("الصافي: ${"%.2f".format(Locale.US, balance)} ر.ي", fontWeight = FontWeight.Bold)
                        if (selectedParty.phone.isNotBlank()) Text("الهاتف: ${selectedParty.phone}")
                        if (selectedParty.notes.isNotBlank()) Text("ملاحظات: ${selectedParty.notes}")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("العمليات", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { scope.launch { dao.deleteParty(selectedParty); selectedPartyId = null } }) { Text("حذف الحساب") }
                }
                if (partyEntries.isEmpty()) Text("لا توجد عمليات لهذا الحساب.")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(partyEntries, key = { it.id }) { entry ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.description, fontWeight = FontWeight.SemiBold)
                                    Text(SimpleDateFormat("yyyy/MM/dd - HH:mm", Locale.getDefault()).format(Date(entry.createdAt)), style = MaterialTheme.typography.bodySmall)
                                    Text(if (entry.type == "DEBIT") "عليه (مدين)" else "له (دائن)", style = MaterialTheme.typography.labelSmall)
                                }
                                Column {
                                    Text("${"%.2f".format(Locale.US, entry.amount)} ${entry.currencyCode}")
                                    TextButton(onClick = { scope.launch { dao.deleteEntry(entry) } }) { Text("حذف") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPartyDialog) {
        AlertDialog(
            onDismissRequest = { showPartyDialog = false },
            title = { Text("إضافة عميل إلى الدفتر المستقل") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(partyName, { partyName = it }, label = { Text("الاسم") }, singleLine = true)
                    OutlinedTextField(partyPhone, { partyPhone = it }, label = { Text("رقم الهاتف") }, singleLine = true)
                    OutlinedTextField(partyNotes, { partyNotes = it }, label = { Text("ملاحظات") })
                }
            },
            confirmButton = {
                TextButton(enabled = partyName.isNotBlank(), onClick = {
                    scope.launch { val id = dao.insertParty(IndependentPartyEntity(name = partyName.trim(), phone = partyPhone.trim(), notes = partyNotes.trim())); selectedPartyId = id }
                    showPartyDialog = false
                }) { Text("حفظ") }
            },
            dismissButton = { TextButton(onClick = { showPartyDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showEntryDialog && selectedParty != null) {
        AlertDialog(
            onDismissRequest = { showEntryDialog = false },
            title = { Text("إضافة عملية مستقلة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(entryDescription, { entryDescription = it }, label = { Text("البيان") }, singleLine = true)
                    OutlinedTextField(entryAmount, { entryAmount = it }, label = { Text("المبلغ") }, singleLine = true)
                    OutlinedTextField(entryCurrency, { entryCurrency = it.uppercase(Locale.ROOT) }, label = { Text("رمز العملة") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { entryType = "DEBIT" }) { Text(if (entryType == "DEBIT") "✓ عليه" else "عليه") }
                        OutlinedButton(onClick = { entryType = "CREDIT" }) { Text(if (entryType == "CREDIT") "✓ له" else "له") }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = entryDescription.isNotBlank() && entryAmount.replace(',', '.').toDoubleOrNull()?.let { it > 0 } == true, onClick = {
                    val amount = entryAmount.replace(',', '.').toDoubleOrNull() ?: return@TextButton
                    scope.launch { dao.insertEntry(IndependentEntryEntity(partyId = selectedParty.id, description = entryDescription.trim(), amount = amount, type = entryType, currencyCode = entryCurrency.ifBlank { "YER" })) }
                    showEntryDialog = false
                }) { Text("حفظ العملية") }
            },
            dismissButton = { TextButton(onClick = { showEntryDialog = false }) { Text("إلغاء") } }
        )
    }
}
