package com.sierracode.norte.util

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale
import androidx.compose.ui.text.TextStyle

/**
 * Formatea una cantidad en centavos con la moneda especificada (código ISO 4217, p. ej. "MXN", "USD").
 * Utiliza java.util.Currency y el Locale correspondiente para formatear según estándares internacionales.
 */
fun money(cents: Long, currencyCode: String = "MXN"): String {
    val amount = cents / 100.0
    val validCode = currencyCode.trim().uppercase()

    val locale = when (validCode) {
        "MXN" -> Locale("es", "MX")
        "USD" -> Locale.US
        "EUR" -> Locale.GERMANY
        "CAD" -> Locale.CANADA
        "GBP" -> Locale.UK
        else -> Locale.getDefault()
    }

    return try {
        val currency = Currency.getInstance(validCode)
        val format = NumberFormat.getCurrencyInstance(locale).apply {
            this.currency = currency
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        format.format(amount)
    } catch (_: Exception) {
        // Fallback robusto en caso de código no reconocido
        "$validCode %.2f".format(Locale.US, amount)
    }
}

fun formatDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

fun TextStyle.withTabularFigures(): TextStyle = copy(fontFeatureSettings = "tnum")

fun parseMoneyToCents(text: String): Long? {
    val input = text.trim().replace("$", "").replace(" ", "")
    if (input.isEmpty()) return null

    val normalized = when {
        ',' in input && '.' in input ->
            if (input.lastIndexOf(',') > input.lastIndexOf('.')) {
                input.replace(".", "").replace(',', '.')
            } else {
                input.replace(",", "")
            }
        ',' in input ->
            if (input.matches(Regex("[+-]?\\d{1,3}(,\\d{3})+"))) input.replace(",", "")
            else input.replace(',', '.')
        else -> input
    }
    val amount = normalized.toBigDecimalOrNull() ?: return null

    return try {
        amount.setScale(2, java.math.RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact()
    } catch (_: ArithmeticException) {
        null
    }
}
