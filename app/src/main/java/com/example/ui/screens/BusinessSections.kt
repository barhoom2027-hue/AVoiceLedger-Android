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
import com.example.data.SupportedCurrencies
import com.example.ui.components.ContactPhonePickerButton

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
            val file = File(context.cacheDir, "voice-entry-${System.currentTimeMillis()}.m4a")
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
 * Shared editor used by customer records to keep the same layout, spacing,
 * voice-entry controls and contact-picker behaviour.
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
