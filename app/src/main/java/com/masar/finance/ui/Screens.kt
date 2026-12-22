@file:OptIn(ExperimentalMaterial3Api::class)

package com.masar.finance.ui

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
            if (tab == 1) FloatingActionButton({ editing = blank() }) { Text("+") }
        }
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            if (tab < 4) Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ month = month.minusMonths(1) }) { Text("السابق") }
                Text("${month.monthValue}/${month.year}", Modifier.weight(1f))
                TextButton({ month = month.plusMonths(1) }) { Text("التالي") }
            }
            Crossfade(tab, label = "tab") { current -> Column { when (current) {
                0 -> Home(s, monthTxs, { editing = blank().copy(type = it) }) { editing = it }
                1 -> Transactions(monthTxs) { editing = it }
                2 -> Budgets(vm, s, monthTxs)
                3 -> Reports(s, monthTxs, month)
                else -> Settings(vm, s)
            } } }
        }
    }
    editing?.let { tx -> Editor(vm, s, tx) { editing = null } }
}

private val panel = Color(0xFF0F4C46)
private val saffron = Color(0xFFF2B65A)
private val green = Color(0xFF2E9E6B)
private val red = Color(0xFFD1584C)

private fun icon(category: String) = when {
    "الطفل" in category -> "🍼"
    "البيت" in category -> "🏡"
    "الزوجة" in category -> "💝"
    "الأكل" in category -> "🍽️"
    "السيارة" in category -> "🔧"
    "المواصلات" in category -> "🚕"
    "الفواتير" in category -> "🧾"
    "الطبية" in category -> "💊"
    "الطوارئ" in category -> "🚨"
    "الراتب" in category || "الدخل" in category || "دخل" in category -> "💵"
    "ادخار" in category || "صندوق" in category -> "🏦"
    else -> "🪙"
}

@Composable
private fun Info(title: String, value: String) = Card(
    Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(16.dp)
) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TxRow(tx: Tx, open: (Tx) -> Unit) = Card(
    onClick = { open(tx) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    shape = RoundedCornerShape(18.dp)
) {
    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center) { Text(icon(tx.category), fontSize = 20.sp) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(tx.description.ifBlank { tx.category }, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text("${types[tx.type]}، ${day(tx.date).format(dateFormat)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(format(tx.amount), fontWeight = FontWeight.Bold,
            color = when (tx.type) { INCOME -> green; EXPENSE -> red; else -> MaterialTheme.colorScheme.primary })
    }
}

/* The month drawn as a path: running net of income minus expenses, read right to left. */
@Composable
private fun MonthPath(month: List<Tx>) {
    var sum = 0L
    val points = listOf(0L) + month.sortedBy { it.date }
        .filter { it.type == INCOME || it.type == EXPENSE }
        .map { sum += if (it.type == INCOME) it.amount else -it.amount; sum }
    Canvas(Modifier.fillMaxWidth().height(56.dp).padding(6.dp)) {
        val low = points.min()
        val range = (points.max() - low).coerceAtLeast(1).toFloat()
        val step = size.width / (points.size - 1).coerceAtLeast(1)
        fun y(v: Long) = size.height * (1 - (v - low) / range)
        val path = Path().apply {
            moveTo(size.width, y(points.first()))
            points.drop(1).forEachIndexed { i, v -> lineTo(size.width - step * (i + 1), y(v)) }
        }
        drawPath(path, saffron, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        val endX = if (points.size > 1) 0f else size.width
        drawCircle(saffron, 6.dp.toPx(), androidx.compose.ui.geometry.Offset(endX, y(points.last())))
    }
}

@Composable
private fun Home(s: State, month: List<Tx>, add: (Int) -> Unit, open: (Tx) -> Unit) = LazyColumn {
    item {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(panel).padding(20.dp)) {
            Text("الرصيد المتاح", color = Color.White.copy(alpha = .75f))
            Text(format(Calc.balance(s.txs)), color = Color.White, fontSize = 34.sp,
                fontWeight = FontWeight.Bold)
            MonthPath(month)
            Row {
                listOf("دخل الشهر" to Calc.total(month, INCOME), "مصروف الشهر" to Calc.total(month, EXPENSE),
                    "الادخار" to Calc.saved(s.txs)).forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, color = Color.White.copy(alpha = .7f), fontSize = 12.sp)
                        Text(format(value), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Triple("إضافة مصروف", EXPENSE, red), Triple("إضافة دخل", INCOME, green)).forEach { (text, type, color) ->
                Button({ add(type) }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)
                ) { Text(text, fontWeight = FontWeight.Bold) }
            }
        }
        Calc.byCategory(month).firstOrNull()?.let { Info("أعلى صرف: ${icon(it.first)} ${it.first}", format(it.second)) }
        Text(if (s.txs.isEmpty()) "ابدأ مسارك: سجّل أول مصروف أو دخل" else "آخر العمليات",
            Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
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

    ModalBottomSheet(onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (tx.id == 0L) "عملية جديدة" else "تعديل العملية", style = MaterialTheme.typography.titleLarge)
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
            Button(
                enabled = value > 0 && category in options,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                onClick = {
                    vm.run { save(Tx(tx.id, value, type, category, description.trim(), method, notes.trim(), date)) }
                    close()
                }
            ) { Text(if (value > 0) "حفظ ${format(value)}" else "حفظ") }
        }
    }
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
private fun Bar(label: String, value: Long, max: Long) = Column(Modifier.padding(vertical = 6.dp)) {
    val progress by animateFloatAsState(if (max > 0) (value.toFloat() / max).coerceIn(0f, 1f) else 0f, label = "bar")
    Row {
        Text(label, Modifier.weight(1f))
        Text(format(value), fontWeight = FontWeight.SemiBold)
    }
    LinearProgressIndicator(progress = { progress },
        modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
        color = if (label.startsWith("دخل")) green else MaterialTheme.colorScheme.primary)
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
