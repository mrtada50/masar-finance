@file:OptIn(ExperimentalMaterial3Api::class)

package com.masar.finance.ui

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.masar.finance.data.*
import com.masar.finance.domain.*
import com.masar.finance.utils.MoneyFormatter.format
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val types = listOf("مصروف", "دخل", "ادخار", "سحب ادخار")
private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private fun day(d: Long) = LocalDate.ofEpochDay(d)
private fun blank() = Tx(amount = 0, type = EXPENSE, category = "", description = "",
    method = "نقد", notes = "", date = LocalDate.now().toEpochDay())

@Composable
fun MasarScreen(vm: MoneyViewModel = viewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editing by remember { mutableStateOf<Tx?>(null) }
    val monthTxs = s.txs.filter { YearMonth.from(day(it.date)) == month }

    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf("🏠" to "الرئيسية", "🧾" to "العمليات", "🎯" to "الميزانية",
                    "📊" to "التقارير", "⚙️" to "الإعدادات").forEachIndexed { i, (icon, name) ->
                    NavigationBarItem(tab == i, { tab = i }, { Text(icon) }, label = { Text(name) })
                }
            }
        },
        floatingActionButton = {
            if (tab < 2) FloatingActionButton({ editing = blank() }) { Text("+") }
        }
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            if (tab < 4) Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ month = month.minusMonths(1) }) { Text("السابق") }
                Text("${month.monthValue}/${month.year}", Modifier.weight(1f))
                TextButton({ month = month.plusMonths(1) }) { Text("التالي") }
            }
            when (tab) {
                0 -> Home(s, monthTxs) { editing = it }
                1 -> Transactions(monthTxs) { editing = it }
                2 -> Budgets(vm, s, monthTxs)
                3 -> Reports(s, monthTxs, month)
                else -> Settings(vm, s)
            }
        }
    }
    editing?.let { tx -> Editor(vm, s, tx) { editing = null } }
}

@Composable
private fun Info(title: String, value: String) = Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Row(Modifier.padding(16.dp)) {
        Text(title, Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun TxRow(tx: Tx, open: (Tx) -> Unit) = ListItem(
    headlineContent = { Text(tx.description.ifBlank { tx.category }) },
    supportingContent = { Text("${types[tx.type]} • ${tx.category} • ${day(tx.date).format(dateFormat)}") },
    trailingContent = { Text(format(tx.amount)) },
    modifier = Modifier.clickable { open(tx) }
)

@Composable
private fun Home(s: State, month: List<Tx>, open: (Tx) -> Unit) = LazyColumn {
    item {
        Info("الرصيد المتاح", format(Calc.balance(s.txs)))
        Info("مجموع الادخار", format(Calc.saved(s.txs)))
        Info("دخل الشهر", format(Calc.total(month, INCOME)))
        Info("مصروف الشهر", format(Calc.total(month, EXPENSE)))
        Info("أعلى فئة صرف", Calc.byCategory(month).firstOrNull()?.first ?: "—")
        Text("آخر العمليات", style = MaterialTheme.typography.titleMedium)
    }
    items(s.txs.take(5), key = { it.id }) { TxRow(it, open) }
}

@Composable
private fun Chips(options: List<String>, selected: String, pick: (String) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        options.forEach {
            FilterChip(it == selected, { pick(it) }, { Text(it) }, Modifier.padding(end = 6.dp))
        }
    }

@Composable
private fun Field(value: String, label: String, number: Boolean = false, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text))

@Composable
private fun Transactions(month: List<Tx>, open: (Tx) -> Unit) {
    var query by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("الكل") }
    var byAmount by remember { mutableStateOf(false) }
    val list = month.filter {
        (type == "الكل" || types[it.type] == type) &&
            (it.description.contains(query, true) || it.category.contains(query, true))
    }.let { l -> if (byAmount) l.sortedByDescending { it.amount } else l }
    Field(query, "بحث بالوصف أو الفئة") { query = it }
    Chips(listOf("الكل") + types, type) { type = it }
    TextButton({ byAmount = !byAmount }) { Text(if (byAmount) "الترتيب: المبلغ" else "الترتيب: الأحدث") }
    LazyColumn { items(list, key = { it.id }) { TxRow(it, open) } }
}

@Composable
private fun Editor(vm: MoneyViewModel, s: State, tx: Tx, close: () -> Unit) {
    val context = LocalContext.current
    var amount by remember { mutableStateOf(if (tx.amount > 0) tx.amount.toString() else "") }
    var type by remember { mutableIntStateOf(tx.type) }
    var category by remember { mutableStateOf(tx.category) }
    var description by remember { mutableStateOf(tx.description) }
    var method by remember { mutableStateOf(tx.method) }
    var notes by remember { mutableStateOf(tx.notes) }
    var date by remember { mutableLongStateOf(tx.date) }
    var confirm by remember { mutableStateOf(false) }
    val options = s.categories.filter { it.kind == minOf(type, SAVE) }.map { it.name }
    val value = amount.toLongOrNull() ?: 0

    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (tx.id == 0L) "عملية جديدة" else "تعديل العملية") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Field(amount, "المبلغ (د.ع)", true) { amount = it.filter(Char::isDigit).take(12) }
                Chips(types, types[type]) { type = types.indexOf(it); category = "" }
                Chips(options, category) { category = it }
                Field(description, "الوصف") { description = it }
                Chips(listOf("نقد", "بطاقة", "تحويل"), method) { method = it }
                Field(notes, "ملاحظات") { notes = it }
                TextButton({
                    val d = day(date)
                    DatePickerDialog(context, { _, y, m, dd ->
                        date = LocalDate.of(y, m + 1, dd).toEpochDay()
                    }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                }) { Text(day(date).format(dateFormat)) }
                if (tx.id != 0L) TextButton({ if (confirm) { vm.run { delete(tx) }; close() } else confirm = true }) {
                    Text(if (confirm) "اضغط مرة ثانية لتأكيد الحذف" else "حذف")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = value > 0 && category in options, onClick = {
                vm.run { save(Tx(tx.id, value, type, category, description.trim(), method, notes.trim(), date)) }
                close()
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(close) { Text("إلغاء") } }
    )
}

@Composable
private fun Budgets(vm: MoneyViewModel, s: State, month: List<Tx>) {
    val spent = Calc.byCategory(month).toMap()
    var selected by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    LazyColumn {
        items(s.categories.filter { it.kind == EXPENSE }, key = { it.name }) { c ->
            val limit = s.budgets.firstOrNull { it.category == c.name }?.amount ?: 0
            val used = spent[c.name] ?: 0
            val percent = if (limit > 0) used * 100 / limit else 0
            Column(Modifier.fillMaxWidth().clickable {
                selected = c.name; input = if (limit > 0) limit.toString() else ""
            }.padding(vertical = 8.dp)) {
                Text(c.name)
                if (limit > 0) {
                    Text("صرفت ${format(used)} • المتبقي ${format(limit - used)} • $percent%")
                    LinearProgressIndicator(progress = { (percent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth())
                    if (percent >= 80) Text(if (percent >= 100) "⚠️ وصلت حد الميزانية" else "⚠️ تجاوزت 80%",
                        color = MaterialTheme.colorScheme.error)
                } else Text("اضغط لتحديد ميزانية")
            }
        }
    }
    selected?.let { name ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(name) },
            text = { Field(input, "الحد الشهري (0 للإلغاء)", true) { input = it.filter(Char::isDigit).take(12) } },
            confirmButton = {
                TextButton({
                    val v = input.toLongOrNull() ?: 0
                    vm.run { if (v > 0) save(Budget(name, v)) else delete(Budget(name, 0)) }
                    selected = null
                }) { Text("حفظ") }
            }
        )
    }
}

@Composable
private fun Bar(label: String, value: Long, max: Long) = Column(Modifier.padding(vertical = 4.dp)) {
    Text("$label: ${format(value)}")
    LinearProgressIndicator(progress = { if (max > 0) (value.toFloat() / max).coerceIn(0f, 1f) else 0f },
        modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Reports(s: State, month: List<Tx>, selected: YearMonth) =
    Column(Modifier.verticalScroll(rememberScrollState())) {
        val categories = Calc.byCategory(month)
        Text("المصروف حسب الفئة", style = MaterialTheme.typography.titleMedium)
        if (categories.isEmpty()) Text("لا توجد مصاريف بهذا الشهر")
        categories.forEach { Bar(it.first, it.second, categories.first().second) }
        Text("الدخل والمصروف لآخر 6 أشهر", style = MaterialTheme.typography.titleMedium)
        val months = (5 downTo 0).map { selected.minusMonths(it.toLong()) }.map { m ->
            m to s.txs.filter { YearMonth.from(day(it.date)) == m }
        }
        val max = months.maxOf { maxOf(Calc.total(it.second, INCOME), Calc.total(it.second, EXPENSE)) }
        months.forEach { (m, list) ->
            Bar("دخل ${m.monthValue}/${m.year}", Calc.total(list, INCOME), max)
            Bar("مصروف ${m.monthValue}/${m.year}", Calc.total(list, EXPENSE), max)
        }
        Text("أرصدة الادخار", style = MaterialTheme.typography.titleMedium)
        s.categories.filter { it.kind == SAVE }.forEach { goal ->
            Info(goal.name, format(Calc.saved(s.txs.filter { it.category == goal.name })))
        }
    }

@Composable
private fun Settings(vm: MoneyViewModel, s: State) = Column(Modifier.verticalScroll(rememberScrollState())) {
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableIntStateOf(EXPENSE) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        it?.let(vm::exportCsv)
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        it?.let(vm::backup)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreUri = it }
    Button({ csv.launch("masar.csv") }) { Text("تصدير CSV") }
    Button({ json.launch("masar-backup.json") }) { Text("نسخة احتياطية") }
    Button({ open.launch(arrayOf("*/*")) }) { Text("استعادة نسخة") }

    Text("الفئات", style = MaterialTheme.typography.titleMedium)
    val kinds = listOf("مصروف", "دخل", "ادخار")
    Chips(kinds, kinds[kind]) { kind = kinds.indexOf(it) }
    Field(name, "فئة جديدة") { name = it }
    TextButton({ vm.run { save(Category(name.trim(), kind)) }; name = "" }, enabled = name.isNotBlank()) {
        Text("إضافة")
    }
    s.categories.filter { it.kind == kind }.forEach { c ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.name, Modifier.weight(1f))
            val used = s.txs.any { it.category == c.name } || s.budgets.any { it.category == c.name }
            TextButton({ vm.run { delete(c) } }, enabled = !used) { Text("حذف") }
        }
    }
    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("تأكيد الاستعادة") },
            text = { Text("راح تنمسح البيانات الحالية وتحل محلها بيانات الملف.") },
            confirmButton = { TextButton({ vm.restore(uri); restoreUri = null }) { Text("استعادة") } },
            dismissButton = { TextButton({ restoreUri = null }) { Text("إلغاء") } }
        )
    }
}
