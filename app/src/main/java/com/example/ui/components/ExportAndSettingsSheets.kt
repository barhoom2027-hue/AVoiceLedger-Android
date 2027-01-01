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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.provider.ContactsContract
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import com.example.data.CustomerEntity
import com.example.data.ExportFormat
import com.example.data.ExportHistoryEntity
import com.example.data.SupportedCurrencies
import com.example.export.ExportManager
import com.example.ui.theme.LedgerTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    scopeLabel: String,
    isExporting: Boolean,
    history: List<ExportHistoryEntity>,
    onExport: (format: ExportFormat, saveToDevice: Boolean, shareImmediately: Boolean) -> Unit,
    onShareText: () -> Unit,
    onShareHistory: (ExportHistoryEntity) -> Unit,
    onDeleteHistory: (ExportHistoryEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val financial = LedgerTheme.financial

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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "تصدير ومشاركة السجلات",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "النطاق: $scopeLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "إغلاق")
                }
            }

            if (isExporting) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("جارٍ تجهيز الملف...", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // PDF Card
            ExportFormatCard(
                title = "تصدير PDF (.pdf)",
                subtitle = "تقرير عربي منسّق جاهز للطباعة والمشاركة",
                icon = Icons.Rounded.PictureAsPdf,
                accentColor = financial.debit,
                accentBg = financial.debitBg,
                enabled = !isExporting,
                onSave = { onExport(ExportFormat.PDF, true, false) },
                onShare = { onExport(ExportFormat.PDF, false, true) },
                testTagPrefix = "export_pdf",
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Excel Card
            ExportFormatCard(
                title = "تصدير Excel (.xlsx)",
                subtitle = "جدول بيانات من اليمين لليسار مع معادلات الجمع",
                icon = Icons.Rounded.TableChart,
                accentColor = financial.credit,
                accentBg = financial.creditBg,
                enabled = !isExporting,
                onSave = { onExport(ExportFormat.EXCEL, true, false) },
                onShare = { onExport(ExportFormat.EXCEL, false, true) },
                testTagPrefix = "export_excel",
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Word Card
            ExportFormatCard(
                title = "تصدير Word (.docx)",
                subtitle = "مستند وورد عربي قابل للتعديل والطباعة",
                icon = Icons.Rounded.Description,
                accentColor = financial.deferred,
                accentBg = financial.deferredBg,
                enabled = !isExporting,
                onSave = { onExport(ExportFormat.WORD, true, false) },
                onShare = { onExport(ExportFormat.WORD, false, true) },
                testTagPrefix = "export_word",
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Quick Text Statement Share
            OutlinedButton(
                onClick = onShareText,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("share_text_statement_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.TextSnippet, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("مشاركة كشف الحساب كنص (واتساب / رسائل)", style = MaterialTheme.typography.labelLarge)
            }

            if (history.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "الملفات المصدّرة مؤخراً",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                history.take(6).forEach { entry ->
                    val (icon, color) = when (entry.exportFormat) {
                        ExportFormat.PDF -> Icons.Rounded.PictureAsPdf to financial.debit
                        ExportFormat.EXCEL -> Icons.Rounded.TableChart to financial.credit
                        ExportFormat.WORD -> Icons.Rounded.Description to financial.deferred
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.scopeLabel,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                                Text(
                                    text = "${entry.exportFormat.arabicName} • ${ExportManager.formatFileSize(entry.sizeBytes)} • ${formatRelativeArabicDate(entry.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onShareHistory(entry) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "مشاركة الملف", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onDeleteHistory(entry) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الملف", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportFormatCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    accentBg: Color,
    enabled: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    testTagPrefix: String,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(24.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onShare,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${testTagPrefix}_share_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مشاركة", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onSave,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${testTagPrefix}_save_button"),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("حفظ في الهاتف", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    currentCurrency: String,
    currentBusinessName: String,
    currentLocale: String,
    currentSchedule: String,
    currentBackupFolder: String,
    automaticBackupEnabled: Boolean,
    onChooseBackupFolder: () -> Unit,
    onAutomaticBackupChange: (Boolean) -> Unit,
    onSave: (currency: String, businessName: String, locale: String, schedule: String) -> Unit,
    darkMode: Boolean = false,
    onDarkModeChange: (Boolean) -> Unit = {},
    onSignOut: () -> Unit = {},
    onResetPassword: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAboutDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val appVersion = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "غير متاح" }.getOrDefault("غير متاح") }
    var currency by remember(currentCurrency) { mutableStateOf(currentCurrency) }
    var businessName by remember(currentBusinessName) { mutableStateOf(currentBusinessName) }
    var locale by remember(currentLocale) { mutableStateOf(currentLocale) }
    var schedule by remember(currentSchedule) { mutableStateOf(currentSchedule) }

    val localeOptions = remember {
        listOf(
            "ar" to "العربية (عام - توافق أوسع)",
            "ar-YE" to "العربية (اليمن)",
            "ar-SA" to "العربية (السعودية)",
            "ar-EG" to "العربية (مصر)",
            "ar-AE" to "العربية (الإمارات)",
            "ar-JO" to "العربية (الأردن)",
            "ar-KW" to "العربية (الكويت)",
            "ar-IQ" to "العربية (العراق)",
            "ar-MA" to "العربية (المغرب)",
        )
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("إعدادات الدفتر", style = MaterialTheme.typography.headlineSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { onSave(currency, businessName, locale, schedule) },
                        modifier = Modifier.padding(end = 6.dp),
                    ) { Text("حفظ") }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "إغلاق")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("المظهر", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !darkMode, onClick = { onDarkModeChange(false) }, label = { Text("الوضع النهاري") })
                FilterChip(selected = darkMode, onClick = { onDarkModeChange(true) }, label = { Text("الوضع الليلي") })
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text("الحساب", style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = onOpenSubscription, modifier = Modifier.fillMaxWidth()) { Text("الاشتراك والتحويل الصوتي") }
            OutlinedButton(onClick = onResetPassword, modifier = Modifier.fillMaxWidth()) { Text("تغيير / استعادة كلمة المرور عبر البريد") }
            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("تسجيل الخروج") }
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = businessName,
                onValueChange = { businessName = it },
                label = { Text("اسم المتجر أو الدفتر (يظهر في التقارير)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text("العملة الافتراضية", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SupportedCurrencies.forEach { option ->
                    val selected = currency == option.symbol || currency == option.code
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable { currency = option.symbol }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = "${option.symbol} (${option.name})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text("لهجة الإدخال الصوتي", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                localeOptions.forEach { (code, label) ->
                    val selected = locale == code
                    Surface(
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(12.dp),
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { locale = code },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text("مجلد النسخ الاحتياطي", style = MaterialTheme.typography.labelLarge)
            Text(if (currentBackupFolder.isBlank()) "لم يتم اختيار مجلد" else "تم اختيار مجلد للحفظ", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onChooseBackupFolder, modifier = Modifier.fillMaxWidth()) { Text("اختيار مجلد الحفظ") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Switch(checked = automaticBackupEnabled, onCheckedChange = onAutomaticBackupChange)
                Text(if (automaticBackupEnabled) "النسخ التلقائي مفعّل" else "النسخ التلقائي متوقف")
            }
            Text("لن يبدأ النسخ التلقائي قبل اختيار المجلد وتفعيل الخيار.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("النسخ الدوري لكشف الحساب", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            listOf("OFF" to "إيقاف", "DAILY" to "يومياً", "WEEKLY" to "أسبوعياً", "MONTHLY" to "شهرياً").forEach { (value, label) ->
                Surface(
                    color = if (schedule == value) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { schedule = value },
                ) {
                    Text(label, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showAboutDialog = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("حول التطبيق والدعم الفني") }

            if (showAboutDialog) {
                AlertDialog(
                    onDismissRequest = { showAboutDialog = false },
                    title = { Text("حول VoiceLedger") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("VoiceLedger – دفتر الحسابات الصوتي", fontWeight = FontWeight.Bold)
                            Text("تطبيق لتسجيل وإدارة حسابات العملاء والديون والمدفوعات صوتياً ويدوياً، مع مراجعة العمليات وتصدير التقارير.")
                            Text("المطوّر: إبراهيم الصوفي")
                            Text("الإصدار: $appVersion")
                            HorizontalDivider()
                            Text("الدعم الفني", fontWeight = FontWeight.SemiBold)
                            Text("الهاتف: 774184774")
                            OutlinedButton(
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:774184774"))) }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("الاتصال بالدعم الفني") }
                            Text("البريد: barhoom2027@gmail.com")
                            OutlinedButton(
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:barhoom2027@gmail.com?subject=دعم%20VoiceLedger"))) }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("إرسال بريد إلكتروني") }
                            Text(
                                "للاستفسارات أو الإبلاغ عن مشكلة، استخدم بيانات التواصل أعلاه.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showAboutDialog = false }) { Text("إغلاق") }
                    },
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            Button(
                onClick = { onSave(currency, businessName, locale, schedule) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("حفظ الإعدادات", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun CustomerEditorDialog(
    existing: CustomerEntity?,
    onConfirm: (name: String, phone: String, notes: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember(existing) { mutableStateOf(existing?.phone.orEmpty()) }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }
    val context = LocalContext.current
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) runCatching {
            val contactUri = ContactsContract.Contacts.lookupContact(context.contentResolver, uri) ?: uri
            context.contentResolver.query(contactUri, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID))
                    val pickedName = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)).orEmpty()
                    var pickedPhone = ""
                    context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?", arrayOf(id.toString()), null)?.use { phones ->
                        if (phones.moveToFirst()) pickedPhone = phones.getString(0).orEmpty()
                    }
                    if (name.isBlank()) name = pickedName
                    if (pickedPhone.isNotBlank()) phone = pickedPhone
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) "إضافة عميل جديد" else "تعديل بيانات العميل",
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم العميل *") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                androidx.compose.material3.OutlinedButton(onClick = { contactPicker.launch(null) }, modifier = Modifier.fillMaxWidth()) { Text("اختيار العميل من جهات الاتصال") }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("رقم الهاتف (اختياري)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("ملاحظات (اختياري)") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, phone, notes) },
                enabled = name.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(if (existing == null) "إنشاء السجل" else "حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}
