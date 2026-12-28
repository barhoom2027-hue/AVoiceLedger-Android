package com.example.voice

import com.example.data.CustomerEntity
import com.example.data.PaymentMethod
import com.example.data.TransactionType
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

data class ParsedVoiceRecord(
    val customerName: String = "",
    val subject: String = "",
    val amountText: String = "",
    val type: TransactionType = TransactionType.DEBIT,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val rawTranscript: String = "",
    val matchedCustomerId: Long? = null,
    val hasExplicitAmount: Boolean = false,
    val hasExplicitType: Boolean = false,
    val hasExplicitPayment: Boolean = false,
)

object ArabicVoiceParser {

    private val currencyWords = setOf(
        "ريال", "ريالات", "جنيه", "جنيهات", "درهم", "دراهم", "دينار", "دنانير",
        "دولار", "دولارات", "يورو", "ليرة", "ليره", "شيكل", "قرش", "فلس", "هللة", "هلله",
        "الف", "ألف",
    )

    private val creditKeywords = listOf(
        "له", "دائن", "دفع", "دفعة", "دفعه", "سدد", "تسديد", "استلمت", "استلمنا",
        "قبض", "قبضت", "وصل", "وصلني", "رجع", "أعطاني", "اعطاني", "أودع", "اودع",
        "تحويل من", "خصم", "لصالحه", "لصالح", "عليه له" /* ignored later */, "مدفوع",
    )

    private val debitKeywords = listOf(
        "عليه", "مدين", "أخذ", "اخذ", "اشترى", "مشتريات", "سحب", "بضاعة", "بضاعه",
        "فاتورة", "فاتوره", "أعطيته", "اعطيته", "سلفته", "سلفة", "سلفه", "طلب",
        "مطلوب", "حسابه", "باقي عليه", "قسط", "شراء", "بيع",
    )

    private val deferredKeywords = listOf(
        "آجل", "اجل", "أجل", "بالآجل", "بالاجل", "مؤجل", "دين", "بالدين",
        "على الحساب", "للحساب", "لاحقاً", "لاحقا", "ذمة", "ذمه", "شيك مؤجل",
        "بعدين", "أقساط", "اقساط",
    )

    private val cashKeywords = listOf(
        "نقداً", "نقدا", "نقد", "نبدأ", "نبدا", "كاش", "فوري", "حاضر",
        "مباشر", "تحويل", "شبكة", "شبكه", "مدى", "بطاقة", "بطاقه", "يد بيد", "فورا", "فوراً",
    )

    private val introNoiseWords = listOf(
        "سجل", "أضف", "اضف", "ضيف", "اكتب", "احفظ", "العميل", "الزبون", "حساب", "عملية",
        "مبلغ", "قيمه", "قيمة", "بمبلغ", "وقدره", "بقدرة", "بقيمة", "الاخ", "الأخ", "السيد",
        "موضوع", "بعنوان", "عن", "من", "الى", "إلى", "في",
    )

    fun parse(
        transcript: String,
        existingCustomers: List<CustomerEntity> = emptyList(),
        fixedCustomer: CustomerEntity? = null,
    ): ParsedVoiceRecord {
        val raw = transcript.trim()
        if (raw.isEmpty()) {
            return ParsedVoiceRecord(
                customerName = fixedCustomer?.name.orEmpty(),
                matchedCustomerId = fixedCustomer?.id,
            )
        }

        val normalized = normalizeDigits(raw)
            .replace('أ', 'أ')
            .replace("،", " ")
            // Preserve a thousands separator in values such as 4,000 or 12,500.
            .replace(Regex("(?<=\\d),(?=\\d{3}(?:\\D|$))"), "")
            .replace(",", " ")
            .replace(".", ".")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Phone numbers are contact data, never transaction amounts.
        // Exclude phone-like sequences from financial parsing while preserving rawTranscript.
        val phonePattern = Regex("""(?<!\\d)(?:\\+?\\d[\\d\\s().-]{7,18}\\d)(?!\\d)""")
        val phoneMatch = phonePattern.find(normalized)?.takeIf { match ->
            match.value.count { it.isDigit() } in 9..15
        }
        val transactionText = if (phoneMatch != null) {
            normalized.replaceRange(phoneMatch.range, " ")
                .replace(Regex("\\s+"), " ").trim()
        } else normalized

        // 1. Detect transaction type (له vs عليه)
        val (type, explicitType) = detectType(transactionText)

        // 2. Detect payment method (نقداً vs آجل)
        val (paymentMethod, explicitPayment) = detectPaymentMethod(transactionText)

        // 3. Extract amount only from the transaction text, not the phone number.
        val (amountValue, amountTokenMatched) = extractAmount(transactionText)
        val amountText = if (amountValue != null && amountValue > 0.0) {
            formatCleanNumber(amountValue)
        } else ""

        // 4. Remove amount token & known keywords to isolate customer name & subject
        var residual = transactionText
        if (amountTokenMatched.isNotEmpty()) {
            residual = residual.replaceFirst(amountTokenMatched, " ")
        }

        // Remove multi-word phrases first
        val phrasesToStrip = (deferredKeywords + cashKeywords + listOf(
            "على الحساب", "تحويل من", "باقي عليه", "يد بيد", "شيك مؤجل",
        )).sortedByDescending { it.length }

        for (phrase in phrasesToStrip) {
            residual = residual.replace(Regex("(^|\\s)${Regex.escape(phrase)}(\\s|$)"), " ")
        }

        val tokens = residual
            .split(Regex("\\s+"))
            .map { it.trim(':', '-', '؛', '؟', '!', '.', '"', '\'') }
            .filter { it.isNotEmpty() }

        val typeWordSet = (creditKeywords + debitKeywords).flatMap { it.split(" ") }.toSet()
        val noiseWordSet = (introNoiseWords + currencyWords).toSet()

        // 5. Resolve customer
        var matchedCustomer: CustomerEntity? = fixedCustomer
        var customerName = fixedCustomer?.name.orEmpty()
        var workingTokens = tokens.toMutableList()

        if (matchedCustomer == null && existingCustomers.isNotEmpty()) {
            val found = existingCustomers
                .sortedByDescending { it.name.length }
                .firstOrNull { cust ->
                    cust.name.isNotBlank() && normalized.contains(cust.name.trim())
                }
            if (found != null) {
                matchedCustomer = found
                customerName = found.name
                val nameParts = found.name.trim().split(Regex("\\s+")).toSet()
                workingTokens.removeAll { it in nameParts }
            }
        }

        // Remove type/noise tokens to find remaining subject (and customer name if unmatched)
        val cleanedTokens = workingTokens.filterNot { token ->
            val lower = token.lowercase(Locale.getDefault())
            lower in typeWordSet || lower in noiseWordSet || isPureCurrencyOrConnector(lower)
        }.toMutableList()

        if (customerName.isEmpty() && cleanedTokens.isNotEmpty()) {
            // Heuristic: text before the first type keyword or amount is very often the customer name
            val markerIdx = findFirstMarkerIndex(transactionText)
            val prefixText = if (markerIdx > 0) transactionText.substring(0, markerIdx).trim() else ""
            val prefixWords = prefixText
                .split(Regex("\\s+"))
                .map { it.trim(':', '-', '؛', '؟', '!') }
                .filter { it.isNotEmpty() && it !in noiseWordSet && it !in typeWordSet }

            if (prefixWords.isNotEmpty() && prefixWords.size <= 3) {
                customerName = prefixWords.joinToString(" ")
                val usedSet = prefixWords.toMutableList()
                cleanedTokens.removeAll { tok ->
                    val idx = usedSet.indexOf(tok)
                    if (idx >= 0) {
                        usedSet.removeAt(idx)
                        true
                    } else false
                }
            } else if (cleanedTokens.size >= 2) {
                customerName = cleanedTokens.take(2).joinToString(" ")
                cleanedTokens.removeAt(0)
                cleanedTokens.removeAt(0)
            } else {
                customerName = cleanedTokens.removeAt(0)
            }
        }

        val subject = cleanedTokens
            .joinToString(" ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty {
                when {
                    transactionText.contains("دفعة") || transactionText.contains("دفعه") -> "دفعة حساب"
                    transactionText.contains("تسديد") || transactionText.contains("سدد") -> "تسديد حساب"
                    transactionText.contains("بضاعة") || transactionText.contains("بضاعه") -> "بضاعة"
                    transactionText.contains("فاتورة") || transactionText.contains("فاتوره") -> "فاتورة"
                    transactionText.contains("سلفة") || transactionText.contains("سلفه") -> "سلفة"
                    transactionText.contains("مشتريات") || transactionText.contains("اشترى") -> "مشتريات"
                    type == TransactionType.CREDIT -> "دفعة / له"
                    else -> "عملية / عليه"
                }
            }

        return ParsedVoiceRecord(
            customerName = customerName.trim(),
            subject = subject,
            amountText = amountText,
            type = type,
            paymentMethod = paymentMethod,
            rawTranscript = raw,
            matchedCustomerId = matchedCustomer?.id,
            hasExplicitAmount = amountText.isNotEmpty(),
            hasExplicitType = explicitType,
            hasExplicitPayment = explicitPayment,
        )
    }

    private fun findFirstMarkerIndex(text: String): Int {
        val markers = listOf(" عليه", " له", " دفع", " سدد", " أخذ", " اخذ", " اشترى", " مدين", " دائن", " بـ", " بمبلغ", " مبلغ")
        var best = -1
        for (m in markers) {
            val idx = text.indexOf(m)
            if (idx > 0 && (best == -1 || idx < best)) best = idx
        }
        val digitMatch = Regex("\\s\\d").find(text)
        if (digitMatch != null && (best == -1 || digitMatch.range.first < best)) {
            best = digitMatch.range.first
        }
        return best
    }

    private fun detectType(text: String): Pair<TransactionType, Boolean> {
        val words = text.split(Regex("\\s+")).toSet()
        // Check exact directional markers first ("له" vs "عليه")
        val hasLah = words.contains("له") || text.contains("دائن") || text.contains("لصالحه")
        val hasAlayh = words.contains("عليه") || text.contains("مدين")

        if (hasLah && !hasAlayh) return TransactionType.CREDIT to true
        if (hasAlayh && !hasLah) return TransactionType.DEBIT to true

        if (hasLah && hasAlayh) {
            return if (text.indexOf("له") > text.indexOf("عليه")) {
                TransactionType.CREDIT to true
            } else {
                TransactionType.DEBIT to true
            }
        }

        val creditHit = creditKeywords.any { it != "عليه له" && containsWholeWordOrPhrase(text, it) }
        val debitHit = debitKeywords.any { containsWholeWordOrPhrase(text, it) }

        return when {
            creditHit && !debitHit -> TransactionType.CREDIT to true
            debitHit && !creditHit -> TransactionType.DEBIT to true
            else -> TransactionType.DEBIT to false
        }
    }

    private fun detectPaymentMethod(text: String): Pair<PaymentMethod, Boolean> {
        val hasDeferred = deferredKeywords.any { containsWholeWordOrPhrase(text, it) }
        val hasCash = cashKeywords.any { containsWholeWordOrPhrase(text, it) }

        return when {
            hasDeferred && !hasCash -> PaymentMethod.DEFERRED to true
            hasCash && !hasDeferred -> PaymentMethod.CASH to true
            hasDeferred && hasCash -> {
                if (text.lastIndexOf("آجل") > text.lastIndexOf("نقد") || text.lastIndexOf("اجل") > text.lastIndexOf("نقد")) {
                    PaymentMethod.DEFERRED to true
                } else {
                    PaymentMethod.CASH to true
                }
            }
            else -> PaymentMethod.CASH to false
        }
    }

    private fun containsWholeWordOrPhrase(text: String, word: String): Boolean {
        val regex = Regex("(^|\\s)${Regex.escape(word)}(\\s|$)")
        return regex.containsMatchIn(text)
    }

    private fun isPureCurrencyOrConnector(token: String): Boolean {
        return token in setOf("و", "ب", "بـ", "من", "الى", "إلى", "في", "على", "مع", "هو", "هي", "فقط")
    }

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0' + (ch - '٠')))
                in '۰'..'۹' -> sb.append(('0' + (ch - '۰')))
                '٫' -> sb.append('.')
                '٬' -> {} // Arabic thousands separator
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun extractAmount(text: String): Pair<Double?, String> {
        // Handle "2.5 الف" / "3 آلاف" etc.
        val scaledRegex = Regex("(\\d+(?:\\.\\d+)?)\\s*(ألف|الف|آلاف|الاف|مليون)")
        val scaledMatch = scaledRegex.find(text)
        if (scaledMatch != null) {
            val base = scaledMatch.groupValues[1].toDoubleOrNull()
            val mult = if (scaledMatch.groupValues[2].contains("مليون")) 1_000_000.0 else 1_000.0
            if (base != null) return (base * mult) to scaledMatch.value
        }

        // Handle spaced thousands like "1 500"
        val plainDigitRegex = Regex("\\b(\\d+(?:\\.\\d{1,3})?)\\b")
        val match = plainDigitRegex.find(text)
        if (match != null) {
            val value = match.groupValues[1].toDoubleOrNull()
            if (value != null && value > 0) return value to match.value
        }

        // Fallback: Arabic number words
        return parseArabicNumberWords(text)
    }

    private fun parseArabicNumberWords(text: String): Pair<Double?, String> {
        val tokens = text.split(Regex("\\s+"))
        val matched = mutableListOf<String>()
        var total = 0.0
        var current = 0.0
        var foundAny = false

        fun wordValue(rawToken: String): Pair<Double, Boolean>? {
            val w = rawToken.removePrefix("و").trim()
            return when (w) {
                "صفر" -> 0.0 to false
                "نصف", "نص" -> 0.5 to false
                "ربع" -> 0.25 to false
                "واحد", "واحدة" -> 1.0 to false
                "اثنين", "اثنان", "اتنين", "إثنين" -> 2.0 to false
                "ثلاثة", "ثلاثه", "تلاتة", "ثلاث" -> 3.0 to false
                "أربعة", "اربعة", "اربعه", "أربعه", "أربع", "اربع" -> 4.0 to false
                "خمسة", "خمسه", "خمس" -> 5.0 to false
                "ستة", "سته", "ست" -> 6.0 to false
                "سبعة", "سبعه", "سبع" -> 7.0 to false
                "ثمانية", "ثمانيه", "تمانية", "ثمان" -> 8.0 to false
                "تسعة", "تسعه", "تسع" -> 9.0 to false
                "عشرة", "عشره", "عشر" -> 10.0 to false
                "أحد عشر", "احد عشر", "احدى عشر", "حدعش" -> 11.0 to false
                "اثنا عشر", "اثني عشر", "اتناشر" -> 12.0 to false
                "عشرين", "عشرون" -> 20.0 to false
                "ثلاثين", "ثلاثون", "تلاتين" -> 30.0 to false
                "أربعين", "اربعين", "أربعون", "اربعون" -> 40.0 to false
                "خمسين", "خمسون" -> 50.0 to false
                "ستين", "ستون" -> 60.0 to false
                "سبعين", "سبعون" -> 70.0 to false
                "ثمانين", "ثمانون", "تمانين" -> 80.0 to false
                "تسعين", "تسعون" -> 90.0 to false
                "مئة", "مائة", "مية", "ميه" -> 100.0 to false
                "مئتين", "مئتان", "مائتين", "ميتين" -> 200.0 to false
                "ثلاثمئة", "ثلاثمائة", "تلتمية", "ثلاثمية" -> 300.0 to false
                "أربعمئة", "اربعمائة", "أربعمائة", "ربعمية" -> 400.0 to false
                "خمسمئة", "خمسمائة", "خمسمية" -> 500.0 to false
                "ستمئة", "ستمائة", "ستمية" -> 600.0 to false
                "سبعمئة", "سبعمائة", "سبعمية" -> 700.0 to false
                "ثمانمئة", "ثمانمائة", "تمانمية", "ثمانمية" -> 800.0 to false
                "تسعمئة", "تسعمائة", "تسعمية" -> 900.0 to false
                "ألف", "الف" -> 1000.0 to true
                "ألفين", "الفين", "ألفان" -> 2000.0 to true
                "آلاف", "الاف" -> 1000.0 to true
                "مليون" -> 1_000_000.0 to true
                "مليونين" -> 2_000_000.0 to true
                else -> null
            }
        }

        for (token in tokens) {
            val res = wordValue(token)
            if (res != null) {
                foundAny = true
                matched.add(token)
                val (v, isMult) = res
                if (isMult) {
                    if (v == 1000.0 && (token.removePrefix("و") == "آلاف" || token.removePrefix("و") == "الاف")) {
                        val base = if (current == 0.0) 1.0 else current
                        total += base * 1000.0
                        current = 0.0
                    } else if (v >= 1000.0 && current > 0.0 && current < 1000.0 && token.removePrefix("و") in listOf("ألف", "الف", "مليون")) {
                        total += current * v
                        current = 0.0
                    } else {
                        total += v
                    }
                } else {
                    current += v
                }
            } else if (foundAny && token != "و") {
                break
            }
        }

        val finalTotal = total + current
        return if (foundAny && finalTotal > 0.0) {
            finalTotal to matched.joinToString(" ")
        } else {
            null to ""
        }
    }

    fun formatCleanNumber(value: Double): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = if (value % 1.0 == 0.0) {
            DecimalFormat("0", symbols)
        } else {
            DecimalFormat("0.##", symbols)
        }
        return df.format(value)
    }

    fun formatDisplayAmount(value: Double): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = if (value % 1.0 == 0.0) {
            DecimalFormat("#,##0", symbols)
        } else {
            DecimalFormat("#,##0.00", symbols)
        }
        return df.format(value)
    }
}
