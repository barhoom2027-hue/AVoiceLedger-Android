package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.CustomerEntity
import com.example.ui.theme.LedgerTheme
import com.example.ui.AudioTranscriptionTask
import com.example.ui.AudioTranscriptionStatus
import com.example.voice.SpeechUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCaptureSheet(
    targetCustomer: CustomerEntity?,
    speechState: SpeechUiState,
    transcriptionTasks: List<AudioTranscriptionTask>,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onStartTranscription: (String?) -> Unit,
    onGetAudioPath: (String) -> String?,
    onDeleteTranscription: (String) -> Unit,
    onSubmitTranscript: (String, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var typedTranscript by remember { mutableStateOf("") }
    var permissionDenied by remember { mutableStateOf(false) }
    var playingTaskId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTaskId by remember { mutableStateOf<String?>(null) }
    val previewPlayer = remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            previewPlayer.value?.release()
            previewPlayer.value = null
        }
    }

    val hasMicPermission = remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission.value = granted
        permissionDenied = !granted
        if (granted) {
            onStartListening()
        }
    }

    // Automatically route successful voice capture straight into the Approval & Edit confirmation sheet!
    LaunchedEffect(speechState) {
        if (speechState is SpeechUiState.Success) {
            onSubmitTranscript(speechState.finalText, null)
        }
    }

    val isListening = speechState is SpeechUiState.Listening || speechState is SpeechUiState.Starting
    val livePartial = (speechState as? SpeechUiState.Listening)?.partialText.orEmpty()
    val rmsDb = (speechState as? SpeechUiState.Listening)?.rmsDb ?: 0f

    val quickExamples = remember(targetCustomer) {
        if (targetCustomer != null) {
            listOf(
                "عليه 500 بضاعة آجل",
                "له 250 دفعة نقداً",
                "عليه 1200 فاتورة نقداً",
            )
        } else {
            listOf(
                "أحمد علي عليه 500 بضاعة آجل",
                "سالم دفع 250 نقداً له",
                "خالد له 1500 فاتورة كهرباء نقداً",
            )
        }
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
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (targetCustomer != null) "إدخال صوتي لـ ${targetCustomer.name}" else "إدخال عملية بالصوت",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "لن يُحفظ أي سجل قبل مراجعتك والضغط على «موافقة وحفظ»",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_voice_sheet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق",
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Animated Pulsing Mic Visualizer
            val infiniteTransition = rememberInfiniteTransition(label = "micPulse")
            val pulseScale by infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = if (isListening) 1.24f else 1.04f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = if (isListening) 700 else 1400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "pulseScale",
            )
            val rmsBoost = if (isListening) (rmsDb / 24f).coerceIn(0f, 0.28f) else 0f

            Box(
                modifier = Modifier.size(148.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isListening) {
                    Box(
                        modifier = Modifier
                            .size(138.dp)
                            .scale(pulseScale + rmsBoost)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    )
                    Box(
                        modifier = Modifier
                            .size(108.dp)
                            .scale(1f + (pulseScale - 1f) * 0.6f + rmsBoost * 0.5f)
                            .clip(CircleShape)
                            .background(LedgerTheme.financial.goldAccent.copy(alpha = 0.22f)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(CircleShape)
                        .background(
                            if (isListening) {
                                Brush.linearGradient(
                                    listOf(LedgerTheme.financial.debit, Color(0xFFD64B41))
                                )
                            } else {
                                Brush.linearGradient(
                                    listOf(MaterialTheme.colorScheme.primary, Color(0xFF1A7D68))
                                )
                            }
                        )
                        .clickable {
                            if (isListening) {
                                onStopListening()
                            } else if (hasMicPermission.value) {
                                onStartListening()
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        .testTag("mic_toggle_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isListening) "إيقاف التسجيل" else "بدء الإدخال الصوتي",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedContent(targetState = speechState, label = "speechStatus") { state ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    when (state) {
                        SpeechUiState.Idle -> {
                            Text(
                                text = "اضغط على الميكروفون وتحدث بالعربية",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "مثال: «اسم العميل، عليه أو له، المبلغ، نقداً أو آجل، السبب»",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        SpeechUiState.Starting -> {
                            Text(
                                text = "جارٍ تشغيل الميكروفون...",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        is SpeechUiState.Listening -> {
                            Text(
                                text = "أستمع إليك الآن... تحدث بوضوح",
                                style = MaterialTheme.typography.titleMedium,
                                color = LedgerTheme.financial.debit,
                            )
                            if (livePartial.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = livePartial,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(14.dp),
                                    )
                                }
                            }
                        }
                        is SpeechUiState.Error -> {
                            Surface(
                                color = LedgerTheme.financial.debitBg,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = LedgerTheme.financial.debit,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LedgerTheme.financial.debit,
                                    )
                                }
                            }
                        }
                        SpeechUiState.AudioReady -> {
                            Text("تم حفظ التسجيل مؤقتاً. ابدأ التحويل عندما تكون جاهزاً.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                        }
                        is SpeechUiState.Success -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "يرجى الانتظار يتم تحليل البيانات الصوتية",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }


            if (transcriptionTasks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                val readyCount = transcriptionTasks.count { it.status == AudioTranscriptionStatus.READY }
                val processingCount = transcriptionTasks.count { it.status == AudioTranscriptionStatus.PROCESSING }
                val completedCount = transcriptionTasks.count { it.status == AudioTranscriptionStatus.COMPLETED }
                val failedCount = transcriptionTasks.count { it.status == AudioTranscriptionStatus.FAILED }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("قائمة تحويل التسجيلات", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "جاهز: $readyCount  •  قيد المعالجة: $processingCount  •  مكتمل: $completedCount  •  فشل: $failedCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (readyCount > 0) {
                            Button(
                                onClick = { onStartTranscription(null) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Icon(imageVector = Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("بدء تحويل كل الملفات الجاهزة ($readyCount)")
                            }
                        }
                        transcriptionTasks.asReversed().forEach { task ->
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(task.fileName.take(24), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            task.status.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when (task.status) {
                                                AudioTranscriptionStatus.COMPLETED -> LedgerTheme.financial.credit
                                                AudioTranscriptionStatus.FAILED -> LedgerTheme.financial.debit
                                                AudioTranscriptionStatus.PROCESSING -> MaterialTheme.colorScheme.primary
                                                AudioTranscriptionStatus.READY -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                    val audioPath = if (
                                        task.status == AudioTranscriptionStatus.READY ||
                                        task.status == AudioTranscriptionStatus.FAILED ||
                                        task.status == AudioTranscriptionStatus.COMPLETED
                                    ) onGetAudioPath(task.id) else null
                                    if (audioPath != null || task.status != AudioTranscriptionStatus.PROCESSING) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            if (audioPath != null) {
                                                OutlinedButton(
                                                    onClick = {
                                                        if (playingTaskId == task.id) {
                                                            previewPlayer.value?.release()
                                                            previewPlayer.value = null
                                                            playingTaskId = null
                                                        } else {
                                                            previewPlayer.value?.release()
                                                            previewPlayer.value = null
                                                            try {
                                                                val player = MediaPlayer()
                                                                player.setDataSource(audioPath)
                                                                player.setOnCompletionListener {
                                                                    it.release()
                                                                    previewPlayer.value = null
                                                                    playingTaskId = null
                                                                }
                                                                player.prepare()
                                                                player.start()
                                                                previewPlayer.value = player
                                                                playingTaskId = task.id
                                                            } catch (_: Exception) {
                                                                previewPlayer.value?.release()
                                                                previewPlayer.value = null
                                                                playingTaskId = null
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.weight(1f),
                                                ) {
                                                    Text(if (playingTaskId == task.id) "إيقاف الاستماع" else "استماع قبل التحويل")
                                                }
                                            }
                                            Text(
                                                "يمكنك حذف التسجيل غير المرغوب",
                                                modifier = Modifier.weight(1f),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                            )
                                            IconButton(
                                                onClick = {
                                                    if (playingTaskId == task.id) {
                                                        previewPlayer.value?.release()
                                                        previewPlayer.value = null
                                                        playingTaskId = null
                                                    }
                                                    pendingDeleteTaskId = task.id
                                                },
                                                enabled = task.status != AudioTranscriptionStatus.PROCESSING,
                                                modifier = Modifier.testTag("delete_transcription_${task.id}"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "حذف التسجيل",
                                                    tint = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                        }
                                    }
                                    if (task.status == AudioTranscriptionStatus.PROCESSING) {
                                        LinearProgressIndicator(
                                            progress = { task.progress / 100f },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Text(
                                            if (task.progress >= 90) "اكتمل الرفع، جارٍ تحليل التسجيل بالذكاء الاصطناعي"
                                            else "رفع التسجيل: ${task.progress}%",
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                    if (task.status == AudioTranscriptionStatus.FAILED) {
                                        Text(task.error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = LedgerTheme.financial.debit)
                                        OutlinedButton(
                                            onClick = { onStartTranscription(task.id) },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) { Text("إعادة محاولة هذا التسجيل") }
                                    }
                                    val completedTranscript = task.transcript
                                    if (task.status == AudioTranscriptionStatus.COMPLETED && !completedTranscript.isNullOrBlank()) {
                                        Text(
                                            "اكتمل استخراج النص. التسجيل الأصلي محفوظ ولن يُحذف قبل تأكيد العملية.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            completedTranscript,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Button(
                                            onClick = { onSubmitTranscript(completedTranscript, task.id) },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) { Text("مراجعة النص وإدخاله في السجل") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (permissionDenied) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    modifier = Modifier.testTag("grant_mic_permission_button"),
                ) {
                    Text("منح إذن الميكروفون")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(16.dp))

            // Text Dictation / Paste Fallback for seamless accessibility & testing
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = LedgerTheme.financial.goldAccent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "أو اكتب / الصق الجملة لتحليلها تلقائياً:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = typedTranscript,
                onValueChange = { typedTranscript = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_text_fallback_input"),
                placeholder = {
                    Text(
                        if (targetCustomer != null) "مثال: عليه 500 بضاعة آجل"
                        else "مثال: محمد أحمد عليه 500 بضاعة آجل",
                    )
                },
                shape = RoundedCornerShape(14.dp),
                minLines = 2,
                maxLines = 3,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Quick example chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickExamples.forEach { sample ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .clickable { typedTranscript = sample }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = sample,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = { onSubmitTranscript(typedTranscript, null) },
                enabled = typedTranscript.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("analyze_voice_text_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                Icon(imageVector = Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("تحليل والانتقال للموافقة", style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    val pendingDeleteTask = transcriptionTasks.firstOrNull { it.id == pendingDeleteTaskId }
    if (pendingDeleteTask != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteTaskId = null },
            title = { Text("تأكيد حذف التسجيل") },
            text = { Text("هل تريد حذف هذا التسجيل نهائياً؟ لن يؤثر ذلك على أي عملية حسابية محفوظة.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTranscription(pendingDeleteTask.id)
                        pendingDeleteTaskId = null
                    },
                ) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTaskId = null }) { Text("إلغاء") }
            },
        )
    }
}
