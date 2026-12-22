package com.masar.finance.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.masar.finance.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class State(
    val txs: List<Tx> = emptyList(),
    val categories: List<Category> = emptyList(),
    val budgets: List<Budget> = emptyList()
)

class MoneyViewModel(app: Application) : AndroidViewModel(app) {
    private val db = Db.get(app)
    private val dao = db.dao()
    val state = combine(dao.txs(), dao.categories(), dao.budgets(), ::State)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), State())

    fun run(block: suspend MoneyDao.() -> Unit) = viewModelScope.launch { dao.block() }

    private fun io(done: String, block: suspend () -> Unit) = viewModelScope.launch {
        val message = try {
            withContext(Dispatchers.IO) { block() }
            done
        } catch (e: Exception) {
            "فشلت العملية: ${e.message}"
        }
        Toast.makeText(getApplication(), message, Toast.LENGTH_LONG).show()
    }

    private fun write(uri: Uri, text: String) {
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!
            .use { it.write(text.toByteArray()) }
    }

    fun exportCsv(uri: Uri) = io("تم تصدير CSV") {
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val names = listOf("مصروف", "دخل", "ادخار", "سحب ادخار")
        val rows = state.value.txs.joinToString("\n") {
            listOf(LocalDate.ofEpochDay(it.date).toString(), names[it.type], it.amount.toString(),
                q(it.category), q(it.description), q(it.method), q(it.notes)).joinToString(",")
        }
        write(uri, "\uFEFFdate,type,amount,category,description,method,notes\n$rows")
    }

    fun backup(uri: Uri) = io("تم حفظ النسخة الاحتياطية") {
        val s = state.value
        val root = JSONObject().put("app", "masar").put("version", 1)
        root.put("tx", JSONArray(s.txs.map {
            JSONObject().put("id", it.id).put("amount", it.amount).put("type", it.type)
                .put("category", it.category).put("description", it.description)
                .put("method", it.method).put("notes", it.notes).put("date", it.date)
        }))
        root.put("categories", JSONArray(s.categories.map {
            JSONObject().put("name", it.name).put("kind", it.kind)
        }))
        root.put("budgets", JSONArray(s.budgets.map {
            JSONObject().put("category", it.category).put("amount", it.amount)
        }))
        write(uri, root.toString())
    }

    fun restore(uri: Uri) = io("تمت الاستعادة") {
        val text = getApplication<Application>().contentResolver.openInputStream(uri)!!
            .bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        require(root.getString("app") == "masar" && root.getInt("version") == 1) { "ملف غير صالح" }
        fun <T> read(key: String, map: (JSONObject) -> T): List<T> {
            val array = root.getJSONArray(key)
            return List(array.length()) { map(array.getJSONObject(it)) }
        }
        val txs = read("tx") {
            Tx(it.getLong("id"), it.getLong("amount"), it.getInt("type"), it.getString("category"),
                it.getString("description"), it.getString("method"), it.getString("notes"), it.getLong("date"))
        }
        require(txs.all { it.amount > 0 && it.type in 0..3 }) { "بيانات غير صالحة" }
        val categories = read("categories") { Category(it.getString("name"), it.getInt("kind")) }
        val budgets = read("budgets") { Budget(it.getString("category"), it.getLong("amount")) }
        db.withTransaction {
            dao.clearTx(); dao.clearCategories(); dao.clearBudgets()
            txs.forEach { dao.save(it) }
            categories.forEach { dao.save(it) }
            budgets.forEach { dao.save(it) }
        }
    }
}
