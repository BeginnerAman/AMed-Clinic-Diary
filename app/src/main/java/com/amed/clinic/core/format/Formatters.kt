package com.amed.clinic.core.format

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object CurrencyFormatter {
    /**
     * Formats integer paise (`Long`) into Indian Rupee format (`₹1,250`, `₹1,25,000.50`).
     * Whole rupee amounts omit `.00`. Never uses Float/Double math.
     */
    fun formatPaise(paise: Long, includeSymbol: Boolean = true): String {
        val isNegative = paise < 0L
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val remPaise = absPaise % 100L
        val groupedRupees = formatIndianGrouping(rupees)
        val prefix = buildString {
            if (isNegative) append('-')
            if (includeSymbol) append('₹')
        }
        return if (remPaise == 0L) {
            "$prefix$groupedRupees"
        } else {
            val decimals = remPaise.toString().padStart(2, '0')
            "$prefix$groupedRupees.$decimals"
        }
    }

    /**
     * Parses a user-entered Rupee string (e.g., "150", "150.5", "₹1,200") into exact `Long` paise.
     * Returns null if invalid or negative.
     */
    fun parseRupeesToPaise(input: String): Long? {
        val cleaned = input.trim()
            .replace("₹", "")
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return 0L
        if (cleaned.startsWith("-")) return null

        val parts = cleaned.split('.')
        if (parts.size > 2) return null

        val wholePart = parts[0].ifEmpty { "0" }
        if (!wholePart.all { it.isDigit() }) return null
        val rupees = wholePart.toLongOrNull() ?: return null

        val paise = if (parts.size == 2) {
            val frac = parts[1]
            if (!frac.all { it.isDigit() }) return null
            when {
                frac.isEmpty() -> 0L
                frac.length == 1 -> (frac.toLong() * 10L)
                frac.length == 2 -> frac.toLong()
                else -> frac.substring(0, 2).toLong()
            }
        } else {
            0L
        }
        return runCatching {
            Math.addExact(Math.multiplyExact(rupees, 100L), paise)
        }.getOrNull()
    }

    fun formatIndianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.substring(digits.length - 3)
        val remaining = digits.substring(0, digits.length - 3)
        val sb = StringBuilder()
        var count = 0
        for (i in remaining.length - 1 downTo 0) {
            sb.append(remaining[i])
            count++
            if (count == 2 && i != 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().append(',').append(lastThree).toString()
    }
}

object DateFormatters {
    private val dateDisplayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)
    private val shortDateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)
    private val monthYearFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)

    fun todayEpochDay(zoneId: ZoneId = ZoneId.systemDefault()): Long {
        return LocalDate.now(zoneId).toEpochDay()
    }

    fun formatEpochDay(epochDay: Long): String {
        return LocalDate.ofEpochDay(epochDay).format(dateDisplayFormatter)
    }

    fun formatShortEpochDay(epochDay: Long): String {
        return LocalDate.ofEpochDay(epochDay).format(shortDateFormatter)
    }

    fun formatExpiryEpochDay(epochDay: Long?): String {
        if (epochDay == null) return "No expiry"
        return LocalDate.ofEpochDay(epochDay).format(monthYearFormatter)
    }

    fun formatTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime().format(timeFormatter)
    }

    fun formatDateTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val dt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return "${dt.toLocalDate().format(dateDisplayFormatter)}, ${dt.toLocalTime().format(timeFormatter)}"
    }
}

object PlainDecimalFormatter {
    private val oneDecimal = DecimalFormat("0.#", DecimalFormatSymbols(Locale.ENGLISH))
    fun formatQty(value: Double): String = oneDecimal.format(value)
}
