package com.example.data.prefs

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class VaultCurrency(
  val code: String,
  val symbol: String,
  val displayName: String,
  val locale: Locale,
) {
  INR("INR", "₹", "Indian Rupee (INR)", Locale.Builder().setLanguage("en").setRegion("IN").build()),
  USD("USD", "$", "US Dollar (USD)", Locale.US),
  EUR("EUR", "€", "Euro (EUR)", Locale.GERMANY),
  GBP("GBP", "£", "British Pound (GBP)", Locale.UK),
  JPY("JPY", "¥", "Japanese Yen (JPY)", Locale.JAPAN);

  companion object {
    fun fromCode(code: String?): VaultCurrency =
      entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: INR
  }
}

object CurrencyFormatter {
  fun parseToPaise(input: String): Long? {
    var cleaned = input
      .replace("\u2212", "-")
      .replace(",", "")
      .replace("₹", "")
      .replace("$", "")
      .replace("€", "")
      .replace("£", "")
      .replace("¥", "")
      .replace("INR", "", ignoreCase = true)
      .replace("Rs.", "", ignoreCase = true)
      .replace("Rs", "", ignoreCase = true)
      .replace(" ", "")
      .trim()
    if (cleaned.startsWith("+")) {
      cleaned = cleaned.substring(1)
    }
    if (cleaned.isEmpty()) return null
    val regex = Regex("^-?(\\d+(\\.\\d{0,2})?|\\.\\d{1,2})$")
    if (!regex.matches(cleaned)) return null
    val doubleVal = cleaned.toDoubleOrNull() ?: return null
    return (doubleVal * 100.0).roundToLong()
  }

  fun paiseToInputString(paise: Long): String {
    if (paise == 0L) return ""
    val whole = paise / 100
    val frac = abs(paise % 100)
    return if (frac == 0L) {
      whole.toString()
    } else {
      val sign = if (paise < 0 && whole == 0L) "-" else ""
      "$sign$whole.${String.format(Locale.US, "%02d", frac).trimEnd('0')}"
    }
  }

  fun formatPaise(paise: Long, currency: VaultCurrency = VaultCurrency.INR, forceDecimals: Boolean = false): String {
    val showDecimals = forceDecimals || (paise % 100L != 0L)
    return format(paise / 100.0, currency, showDecimals)
  }

  fun format(amount: Double, currency: VaultCurrency, showDecimals: Boolean = true): String {
    if (currency == VaultCurrency.INR) {
      return formatIndianRupee(amount, showDecimals)
    }
    val formatter = NumberFormat.getCurrencyInstance(currency.locale)
    formatter.currency = Currency.getInstance(currency.code)
    val maxDigits = if (currency == VaultCurrency.JPY || !showDecimals) 0 else 2
    formatter.maximumFractionDigits = maxDigits
    formatter.minimumFractionDigits = if (currency == VaultCurrency.JPY || !showDecimals) 0 else 2
    return formatter.format(amount)
  }

  private fun formatIndianRupee(amount: Double, showDecimals: Boolean): String {
    val sign = if (amount < 0) "-" else ""
    val absVal = abs(amount)
    val totalPaise = (absVal * 100.0).roundToLong()
    val whole = if (showDecimals) totalPaise / 100 else absVal.roundToLong()
    val frac = if (showDecimals) totalPaise % 100 else 0L

    val digits = whole.toString()
    val grouped = if (digits.length <= 3) {
      digits
    } else {
      val lastThree = digits.takeLast(3)
      val prefix = digits.dropLast(3)
      val pairs = prefix.reversed().chunked(2).joinToString(",").reversed()
      "$pairs,$lastThree"
    }

    val decimalPart = if (showDecimals && frac > 0L) String.format(Locale.US, ".%02d", frac)
    else if (showDecimals) ".00"
    else ""
    return "${sign}₹$grouped$decimalPart"
  }

  fun formatCompactPaise(paise: Long, currency: VaultCurrency = VaultCurrency.INR): String {
    return formatCompact(paise / 100.0, currency)
  }

  fun formatCompact(amount: Double, currency: VaultCurrency): String {
    val absVal = abs(amount)
    val sign = if (amount < 0) "-" else ""
    return when {
      currency == VaultCurrency.INR && absVal >= 10_000_000 ->
        String.format(Locale.US, "%s%s%.1fCr", sign, currency.symbol, absVal / 10_000_000)
      currency == VaultCurrency.INR && absVal >= 100_000 ->
        String.format(Locale.US, "%s%s%.1fL", sign, currency.symbol, absVal / 100_000)
      absVal >= 1_000_000 ->
        String.format(Locale.US, "%s%s%.1fM", sign, currency.symbol, absVal / 1_000_000)
      absVal >= 1_000 ->
        String.format(Locale.US, "%s%s%.0fK", sign, currency.symbol, absVal / 1_000)
      else -> format(amount, currency, showDecimals = false)
    }
  }

  fun formatPercent(
    pct: Double,
    decimals: Int = 0,
    showPlus: Boolean = false,
  ): String {
    if (!pct.isFinite()) return "—"
    if (pct > 100.0) return ">100%"
    val prefix = if (showPlus && pct > 0.0) "+" else ""
    return if (decimals > 0) {
      val formatted = String.format(Locale.US, "%.${decimals}f", pct)
      val roundedDouble = formatted.toDoubleOrNull()
      if (roundedDouble != null && roundedDouble > 100.0) ">100%" else "$prefix$formatted%"
    } else {
      val rounded = pct.roundToLong()
      if (rounded > 100L) ">100%" else "$prefix$rounded%"
    }
  }

  fun formatPercent(
    part: Long,
    whole: Long,
    decimals: Int = 0,
    showPlus: Boolean = false,
    zeroFallback: String = "0%",
  ): String = if (whole > 0L) formatPercent((part * 100.0) / whole.toDouble(), decimals, showPlus) else zeroFallback
}

