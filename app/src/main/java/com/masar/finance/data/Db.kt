package com.masar.finance.data

import android.content.Context
import androidx.room.*
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tx")
data class Tx(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Long, val type: Int, val category: String,
    val description: String, val method: String, val notes: String, val date: Long
)

@Entity(tableName = "category", primaryKeys = ["name", "kind"])
data class Category(val name: String, val kind: Int)

@Entity(tableName = "budget")
data class Budget(@PrimaryKey val category: String, val amount: Long)

@Dao
interface MoneyDao {
    @Query("SELECT * FROM tx ORDER BY date DESC, id DESC") fun txs(): Flow<List<Tx>>
    @Query("SELECT * FROM category") fun categories(): Flow<List<Category>>
    @Query("SELECT * FROM budget") fun budgets(): Flow<List<Budget>>
    @Upsert suspend fun save(tx: Tx)
    @Delete suspend fun delete(tx: Tx)
    @Upsert suspend fun save(c: Category)
    @Delete suspend fun delete(c: Category)
    @Upsert suspend fun save(b: Budget)
    @Delete suspend fun delete(b: Budget)
    @Query("DELETE FROM tx") suspend fun clearTx()
    @Query("DELETE FROM category") suspend fun clearCategories()
    @Query("DELETE FROM budget") suspend fun clearBudgets()
}

@Database(entities = [Tx::class, Category::class, Budget::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): MoneyDao

    companion object {
        @Volatile private var instance: Db? = null

        fun get(context: Context): Db = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, Db::class.java, "masar.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        val expense = listOf("البيت والعائلة", "الطفل والأولاد", "الزوجة ومصروفها",
                            "مصاريف شخصية", "الأكل والمطاعم", "العمل والمواصلات", "صيانة السيارة",
                            "الفواتير والالتزامات", "الطبية", "الطوارئ", "أخرى")
                        val income = listOf("الدخل اليومي", "الراتب الشهري", "دخل إضافي", "مصادر أخرى")
                        val goals = listOf("صندوق الطوارئ", "احتياطي السيارة", "ادخار العائلة")
                        listOf(0 to expense, 1 to income, 2 to goals).forEach { (kind, names) ->
                            names.forEach {
                                db.execSQL("INSERT INTO category(name, kind) VALUES(?, ?)", arrayOf<Any>(it, kind))
                            }
                        }
                    }
                }).build().also { instance = it }
        }
    }
}
