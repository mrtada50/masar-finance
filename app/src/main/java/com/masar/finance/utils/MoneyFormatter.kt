package com.masar.finance.utils

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Amounts are whole Iraqi dinars stored as Long. */
object MoneyFormatter {
    fun format(amount: Long): String {
        val formatter = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))
        return "${formatter.format(amount)} د.ع"
    }
}
