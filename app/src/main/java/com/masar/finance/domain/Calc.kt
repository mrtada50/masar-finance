package com.masar.finance.domain

import com.masar.finance.data.Tx

const val EXPENSE = 0
const val INCOME = 1
const val SAVE = 2
const val WITHDRAW = 3

object Calc {
    fun total(list: List<Tx>, type: Int) = list.filter { it.type == type }.sumOf { it.amount }
    fun saved(list: List<Tx>) = total(list, SAVE) - total(list, WITHDRAW)
    fun balance(list: List<Tx>) = total(list, INCOME) - total(list, EXPENSE) - saved(list)
    fun byCategory(list: List<Tx>, type: Int = EXPENSE): List<Pair<String, Long>> =
        list.filter { it.type == type }.groupBy { it.category }
            .map { (name, items) -> name to items.sumOf { it.amount } }
            .sortedByDescending { it.second }
}
