@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.masar.finance.ui

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextAlign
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

private val saffron = Color(0xFFE9A23B)
private val green = Color(0xFF17744C)
private val red = Color(0xFFB93B2E)

@Composable
fun MasarScreen(vm: MoneyViewModel = viewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editing by remember { mutableStateOf<Tx?>(null) }
    val monthTxs = s.txs.filter { YearMonth.from(day(it.date)) == month }

    editing?.let { tx -> Editor(vm, s, tx) { editing = null }; return }
    BackHandler(tab != 0) { tab = 0 }

    Scaffold(bottomBar = {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            if (tab < 2) BigButton("+ سجّل عملية") { editing = blank() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("الرئيسية", "العمليات", "الميزانية", "التقارير").forEachIndexed { i, name ->
                    Pill(name, tab == i, MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.primary) { tab = i }
                }
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(listOf("مسار المالي", "العمليات", "ميزانية الشهر", "التقارير", "الإعدادات")[tab],
                    Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TextButton({ tab = 4 }) { Text("الإعدادات") }
            }
            if (tab < 4) Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ month = month.minusMonths(1) }) { Text("السابق") }
                Text("${month.monthValue}/${month.year}", Modifier.weight(1f), textAlign = TextAlign.Center)
                TextButton({ month = month.plusMonths(1) }) { Text("التالي") }
            }
            Crossfade(tab, label = "tab") { current -> Column { when (current) {
                0 -> Home(s, monthTxs) { editing = it }
                1 -> Transactions(monthTxs) { editing = it }
                2 -> Budgets(vm, s, monthTxs)
                3 -> Reports(s, monthTxs, month)
                else -> Settings(vm, s)
            } } }
        }
    }
}

@Composable
private fun BigButton(text: String, enabled: Boolean = true, click: () -> Unit) =
    Button(click, Modifier.fillMaxWidth().height(56.dp), enabled = enabled, shape = RoundedCornerShape(18.dp)) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }

@Composable
private fun Pill(text: String, selected: Boolean, on: Color, ink: Color, click: () -> Unit) =
    Surface(onClick = click, shape = CircleShape,
        color = if (selected) on else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (selected) ink else MaterialTheme.colorScheme.onSurface) {
        Text(text, Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }

@Composable
private fun Box20(content: @Composable ColumnScope.() -> Unit) = Card(
    Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(20.dp)
) { Column(Modifier.padding(16.dp), content = content) }

@Composable
private fun Info(title: String, value: String) = Card(
    Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(16.dp)
) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/* The month drawn as a path: running net of income minus expenses, read right to left. */
@Composable
private fun MonthPath(month: List<Tx>) {
    val line = MaterialTheme.colorScheme.primary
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
        drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        val endX = if (points.size > 1) 0f else size.width
        drawCircle(saffron, 6.dp.toPx(), androidx.compose.ui.geometry.Offset(endX, y(points.last())))
    }
}

@Composable
private fun TxRow(tx: Tx, open: (Tx) -> Unit) {
    val color = when (tx.type) { INCOME -> green; EXPENSE -> red; else -> MaterialTheme.colorScheme.primary }
    Surface(onClick = { open(tx) }, shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.padding(vertical = 3.dp)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = .12f)),
                contentAlignment = Alignment.Center) {
                Text(tx.category.removePrefix("ال").take(1), color = color, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(tx.description.ifBlank { tx.category }, fontWeight = FontWeight.Medium, maxLines = 1)
                Text("${tx.category}، ${day(tx.date).format(dateFormat)}", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(format(tx.amount), color = color, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Home(s: State, month: List<Tx>, open: (Tx) -> Unit) = LazyColumn {
    item {
        Text("المتاح للصرف", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(format(Calc.balance(s.txs)), fontSize = 40.sp, fontWeight = FontWeight.Bold)
        MonthPath(month)
        Row(Modifier.padding(vertical = 12.dp)) {
            listOf(Triple("دخل", Calc.total(month, INCOME), green), Triple("مصروف", Calc.total(month, EXPENSE), red),
                Triple("ادخار", Calc.saved(s.txs), MaterialTheme.colorScheme.onSurface)).forEach { (label, v, c) ->
                Column(Modifier.weight(1f)) {
                    Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(format(v), color = c, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (s.txs.isEmpty()) Text("سجّل أول مصروف أو دخل حتى يبدأ مسارك")
    }
    items(s.txs.take(5), key = { it.id }) { TxRow(it, open) }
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
    var details by remember { mutableStateOf(false) }
    var all by remember { mutableStateOf(false) }
    val options = s.categories.filter { it.kind == minOf(type, SAVE) }.map { it.name }
    val chosen = if (category in options) category else options.firstOrNull().orEmpty()
    val value = amount.toLongOrNull() ?: 0
    val scheme = MaterialTheme.colorScheme
    BackHandler(onBack = close)

    Surface(Modifier.fillMaxSize(), color = scheme.background) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (tx.id == 0L) "عملية جديدة" else "تعديل العملية", Modifier.weight(1f),
                    fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TextButton(close) { Text("إلغاء") }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("مصروف", "دخل", "ادخار").forEachIndexed { i, name ->
                        Pill(name, minOf(type, SAVE) == i, scheme.primary, scheme.onPrimary) { type = i }
                    }
                    if (type >= SAVE) Pill("سحب", type == WITHDRAW, red, Color.White) {
                        type = if (type == SAVE) WITHDRAW else SAVE
                    }
                }
                Text(format(value), Modifier.fillMaxWidth(), fontSize = 44.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val shown = if (all) options else (options.take(5) + chosen).distinct()
                    shown.forEach { Pill(it, it == chosen, scheme.primary, scheme.onPrimary) { category = it } }
                    if (!all && options.size > 5) Pill("المزيد", false, scheme.primary, scheme.onPrimary) { all = true }
                }
                TextButton({ details = !details }) {
                    Text("${day(date).format(dateFormat)}، $method. اضغط للتفاصيل")
                }
                if (details) {
                    Field(description, "الوصف") { description = it }
                    Field(notes, "ملاحظات") { notes = it }
                    Chips(listOf("نقد", "بطاقة", "تحويل"), method) { method = it }
                    TextButton({
                        val d = day(date)
                        DatePickerDialog(context, { _, y, m, dd ->
                            date = LocalDate.of(y, m + 1, dd).toEpochDay()
                        }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }) { Text("تغيير التاريخ") }
                }
                if (tx.id != 0L) TextButton({ if (confirm) { vm.run { delete(tx) }; close() } else confirm = true }) {
                    Text(if (confirm) "اضغط مرة ثانية لتأكيد الحذف" else "حذف العملية", color = red)
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                listOf("1 2 3", "4 5 6", "7 8 9", "000 0 ⌫").forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.split(" ").forEach { key ->
                            Surface(onClick = {
                                amount = if (key == "⌫") amount.dropLast(1)
                                else (amount + key).trimStart('0').take(12)
                            }, modifier = Modifier.weight(1f).height(50.dp),
                                shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainer) {
                                Box(contentAlignment = Alignment.Center) { Text(key, fontSize = 22.sp) }
                            }
                        }
                    }
                }
            }
            BigButton("حفظ", value > 0 && chosen.isNotEmpty()) {
                vm.run { save(Tx(tx.id, value, type, chosen, description.trim(), method, notes.trim(), date)) }
                close()
            }
        }
    }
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
private fun Budgets(vm: MoneyViewModel, s: State, month: List<Tx>) {
    val spent = Calc.byCategory(month).toMap()
    var selected by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    LazyColumn {
        items(s.categories.filter { it.kind == EXPENSE }, key = { it.name }) { c ->
            val limit = s.budgets.firstOrNull { it.category == c.name }?.amount ?: 0
            val used = spent[c.name] ?: 0
            val percent = if (limit > 0) used * 100 / limit else 0
            val color = if (percent >= 100) red else if (percent >= 80) saffron else MaterialTheme.colorScheme.primary
            Box20 {
                Column(Modifier.fillMaxWidth().clickable {
                    selected = c.name; input = if (limit > 0) limit.toString() else ""
                }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        Text(c.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        if (limit > 0) Text("$percent%", color = color, fontWeight = FontWeight.Bold)
                    }
                    if (limit > 0) {
                        LinearProgressIndicator(progress = { (percent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = color)
                        Text("صرفت ${format(used)} من ${format(limit)}", fontSize = 12.sp)
                    } else Text("اضغط لتحديد ميزانية", fontSize = 12.sp)
                }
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
        val sum = categories.sumOf { it.second }
        val palette = listOf(Color(0xFF0C5C4C), saffron, Color(0xFF3E6FB0), Color(0xFF9AA8A4))
        if (sum > 0) Box20 {
            Canvas(Modifier.size(180.dp).align(Alignment.CenterHorizontally).padding(12.dp)) {
                var start = -90f
                val slices = categories.take(3).map { it.second } + categories.drop(3).sumOf { it.second }
                slices.forEachIndexed { i, v ->
                    val sweep = v * 360f / sum
                    drawArc(palette[i], start, sweep, false, style = Stroke(22.dp.toPx()))
                    start += sweep
                }
            }
            Text("مصروف الشهر ${format(sum)}", Modifier.align(Alignment.CenterHorizontally))
        }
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
