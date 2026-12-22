package com.masar.finance.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {
    @Test fun smallAmount() = assertEquals("250 د.ع", MoneyFormatter.format(250))
    @Test fun grouping() = assertEquals("1,500,000 د.ع", MoneyFormatter.format(1_500_000))
    @Test fun zero() = assertEquals("0 د.ع", MoneyFormatter.format(0))
}
