package com.example.ui.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object TerminalFormatters {

    private val spaceSymbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ' '
        decimalSeparator = '.'
    }

    fun formatPrice(price: Double): String {
        if (price <= 0.0) return "—"
        val df = DecimalFormat("#,##0.00", spaceSymbols)
        return "$${df.format(price)}"
    }

    fun formatPriceCompact(price: Double): String {
        if (price <= 0.0) return "—"
        val df = DecimalFormat("#,##0.0", spaceSymbols)
        return df.format(price)
    }

    fun formatPercentSigned(value: Double?): String {
        if (value == null) return "—"
        val sign = if (value > 0) "+" else ""
        return String.format(Locale.US, "%s%.2f%%", sign, value)
    }

    fun formatFundingRate(rate: Double?): String {
        if (rate == null) return "—"
        val pct = rate * 100.0
        val sign = if (pct > 0) "+" else ""
        return String.format(Locale.US, "%s%.4f%%", sign, pct)
    }

    fun formatOpenInterestBillions(billions: Double?): String {
        if (billions == null || billions <= 0.0) return "—"
        return String.format(Locale.US, "$%.2f млрд", billions)
    }

    fun formatUsdCompact(amount: Double, signed: Boolean = false): String {
        val absVal = abs(amount)
        val sign = when {
            !signed -> ""
            amount > 0.5 -> "+"
            amount < -0.5 -> "-"
            else -> ""
        }
        return when {
            absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%s$%.2f млрд", sign, absVal / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(Locale.US, "%s$%.2fM", sign, absVal / 1_000_000.0)
            absVal >= 1_000.0 -> String.format(Locale.US, "%s$%.1fK", sign, absVal / 1_000.0)
            else -> String.format(Locale.US, "%s$%.0f", sign, absVal)
        }
    }

    fun formatUsdExact(amount: Double, signed: Boolean = false): String {
        val sign = when {
            !signed -> ""
            amount > 0.005 -> "+"
            amount < -0.005 -> "-"
            else -> ""
        }
        val df = DecimalFormat("#,##0.00", spaceSymbols)
        return "${sign}$${df.format(abs(amount))}"
    }

    fun formatUsdWhole(amount: Double): String {
        val df = DecimalFormat("#,##0", spaceSymbols)
        return "$${df.format(amount)}"
    }

    fun formatTimeHms(timestampMs: Long): String {
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.US)
        return sdf.format(Date(timestampMs))
    }

    fun formatEpochSecHms(epochSec: Long): String {
        return formatTimeHms(epochSec * 1000L)
    }

    fun formatChartAxisTime(epochSec: Long, intervalSeconds: Int): String {
        val pattern = when {
            intervalSeconds < 60 -> "HH:mm:ss"
            intervalSeconds < 14400 -> "HH:mm"
            intervalSeconds < 86400 -> "dd.MM HH:mm"
            else -> "dd.MM"
        }
        val sdf = SimpleDateFormat(pattern, Locale.US)
        return sdf.format(Date(epochSec * 1000L))
    }
}
