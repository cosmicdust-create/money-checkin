package com.example.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object FormatUtils {
    private val viSymbols = DecimalFormatSymbols(Locale("vi", "VN")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    fun formatCurrency(amount: Double?): String {
        if (amount == null || amount.isNaN()) return "0 ₫"
        val sign = if (amount < 0) "-" else ""
        val absVal = abs(amount)
        val rounded = (absVal * 100.0).roundToLong() / 100.0
        val whole = rounded.toLong()
        val frac = ((rounded - whole) * 100.0).roundToLong().toInt()
        val df = DecimalFormat("#,##0", viSymbols)
        val intPart = df.format(whole)
        return if (frac == 0) {
            "$sign$intPart ₫"
        } else {
            val fracStr = frac.toString().padStart(2, '0')
            "$sign$intPart,$fracStr ₫"
        }
    }

    fun formatAmountInput(amount: Double?): String {
        if (amount == null || amount.isNaN() || amount == 0.0) return ""
        val absVal = abs(amount)
        val rounded = (absVal * 100.0).roundToLong() / 100.0
        val whole = rounded.toLong()
        val frac = ((rounded - whole) * 100.0).roundToLong().toInt()
        val df = DecimalFormat("#,##0", viSymbols)
        val intPart = df.format(whole)
        return if (frac == 0) intPart else "$intPart,${frac.toString().padStart(2, '0')}"
    }

    fun parseAmount(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        var cleaned = raw.replace("₫", "")
            .replace("đ", "")
            .replace(" ", "")
            .trim()
        if (cleaned.isEmpty()) return null
        val lastDot = cleaned.lastIndexOf('.')
        val lastComma = cleaned.lastIndexOf(',')
        cleaned = if (lastComma > lastDot) {
            cleaned.replace(".", "").replace(',', '.')
        } else {
            cleaned.replace(".", "")
        }
        return cleaned.toDoubleOrNull()
    }

    fun getLocalDateString(cal: Calendar = Calendar.getInstance()): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return "%04d-%02d-%02d".format(Locale.US, y, m, d)
    }

    fun getLocalTimeString(cal: Calendar = Calendar.getInstance()): String {
        val h = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        return "%02d:%02d".format(Locale.US, h, min)
    }

    fun getCurrentMonthKey(cal: Calendar = Calendar.getInstance()): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        return "%04d-%02d".format(Locale.US, y, m)
    }

    fun shiftMonth(monthKey: String, delta: Int): String {
        val parts = monthKey.split("-")
        if (parts.size != 2) return getCurrentMonthKey()
        val y = parts[0].toIntOrNull() ?: 2026
        val m = (parts[1].toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m + delta)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return getCurrentMonthKey(cal)
    }

    fun formatMonthLabel(monthKey: String, lang: String): String {
        val parts = monthKey.split("-")
        if (parts.size != 2) return monthKey
        val y = parts[0]
        val mIdx = (parts[1].toIntOrNull() ?: 1).coerceIn(1, 12) - 1
        val names = if (lang == "vi") {
            listOf("Tháng 1", "Tháng 2", "Tháng 3", "Tháng 4", "Tháng 5", "Tháng 6",
                "Tháng 7", "Tháng 8", "Tháng 9", "Tháng 10", "Tháng 11", "Tháng 12")
        } else {
            listOf("January", "February", "March", "April", "May", "June",
                "July", "August", "September", "October", "November", "December")
        }
        return "${names[mIdx]} $y"
    }

    fun formatShortMonthLabel(monthKey: String): String {
        val parts = monthKey.split("-")
        if (parts.size != 2) return monthKey
        return "${parts[1]}/${parts[0].takeLast(2)}"
    }

    fun formatTimeDisplay(hour: Int, minute: Int): String {
        return "%02d:%02d".format(Locale.US, hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    fun escapeCsv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
