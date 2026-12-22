package com.masar.finance.domain

import com.masar.finance.data.Tx
import org.junit.Assert.assertEquals
import org.junit.Test

class CalcTest {
    private fun tx(amount: Long, type: Int) = Tx(0, amount, type, "a", "", "", "", 0)

    @Test fun savingsAreNotExpenses() {
        val list = listOf(tx(1000, INCOME), tx(250, EXPENSE), tx(300, SAVE), tx(100, WITHDRAW))
        assertEquals(250L, Calc.total(list, EXPENSE))
        assertEquals(200L, Calc.saved(list))
        assertEquals(550L, Calc.balance(list))
    }

    @Test fun emptyIsZero() = assertEquals(0L, Calc.balance(emptyList()))
}
