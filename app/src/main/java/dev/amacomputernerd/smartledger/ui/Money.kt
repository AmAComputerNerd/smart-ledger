package dev.amacomputernerd.smartledger.ui

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private val decimalAmount = Regex("""[0-9]{0,10}([.,][0-9]{0,2})?""")
private val australianLocale = Locale.forLanguageTag("en-AU")

fun String.toCents(allowZero: Boolean = false): Long? {
    if (!decimalAmount.matches(this)) return null
    return replace(',', '.').toBigDecimalOrNull()?.movePointRight(2)?.longValueExact()
        ?.takeIf { allowZero || it > 0 }
}

fun editableAmount(cents: Long): String = BigDecimal.valueOf(cents, 2).toPlainString()

fun money(cents: Long): String =
    NumberFormat.getCurrencyInstance(australianLocale).format(BigDecimal.valueOf(cents, 2))
