package dev.amacomputernerd.smartledger.ui

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

private val decimalAmount = Regex("""[0-9]{0,10}([.,][0-9]{0,2})?""")

fun String.toCents(): Long? {
    if (!decimalAmount.matches(this)) return null
    return replace(',', '.').toBigDecimalOrNull()?.movePointRight(2)?.longValueExact()
        ?.takeIf { it > 0 }
}

fun money(cents: Long): String =
    NumberFormat.getCurrencyInstance(Locale.US).format(BigDecimal.valueOf(cents, 2))
