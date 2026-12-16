package co.finanzaspro.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class AccountBalance(val accountId: Long, val balance: Long)
data class CategoryTotal(val categoryId: Long?, val total: Long)
data class GoalSaved(val goalId: Long, val total: Long)

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY id")
    suspend fun all(): List<AccountEntity>

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    /**
     * Saldo = inicial + ingresos - gastos - aportes a metas - transferencias enviadas + transferencias recibidas.
     * Las tarjetas de crédito usan la misma fórmula (un saldo negativo es deuda).
     */
    @Query(
        """SELECT a.id AS accountId,
        a.initialBalance
        + COALESCE((SELECT SUM(amount) FROM transactions WHERE accountId = a.id AND type IN ('INCOME_FIXED','INCOME_VARIABLE')), 0)
        - COALESCE((SELECT SUM(amount) FROM transactions WHERE accountId = a.id AND type IN ('EXPENSE','GOAL_CONTRIBUTION','TRANSFER')), 0)
        + COALESCE((SELECT SUM(amount) FROM transactions WHERE toAccountId = a.id AND type = 'TRANSFER'), 0) AS balance
        FROM accounts a"""
    )
    fun observeBalances(): Flow<List<AccountBalance>>

    @Insert
    suspend fun insert(a: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<AccountEntity>)

    @Update
    suspend fun update(a: AccountEntity)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY id")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id")
    suspend fun all(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(c: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<CategoryEntity>)

    @Delete
    suspend fun delete(c: CategoryEntity)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE date BETWEEN :from AND :to ORDER BY date DESC, id DESC")
    fun observeRange(from: Long, to: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    suspend fun all(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type IN ('INCOME_FIXED','INCOME_VARIABLE') AND date BETWEEN :from AND :to")
    fun incomeTotal(from: Long, to: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 'EXPENSE' AND date BETWEEN :from AND :to")
    fun expenseTotal(from: Long, to: Long): Flow<Long>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 'GOAL_CONTRIBUTION' AND date BETWEEN :from AND :to")
    fun goalTotal(from: Long, to: Long): Flow<Long>

    @Query("SELECT categoryId AS categoryId, SUM(amount) AS total FROM transactions WHERE type = 'EXPENSE' AND date BETWEEN :from AND :to GROUP BY categoryId ORDER BY total DESC")
    fun expenseByCategory(from: Long, to: Long): Flow<List<CategoryTotal>>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 'EXPENSE' AND date BETWEEN :from AND :to AND (:categoryId IS NULL OR categoryId = :categoryId)")
    fun observeExpenseSum(from: Long, to: Long, categoryId: Long?): Flow<Long>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE type = 'EXPENSE' AND date BETWEEN :from AND :to AND (:categoryId IS NULL OR categoryId = :categoryId)")
    suspend fun sumExpense(from: Long, to: Long, categoryId: Long?): Long

    @Query("SELECT goalId AS goalId, SUM(amount) AS total FROM transactions WHERE type = 'GOAL_CONTRIBUTION' AND goalId IS NOT NULL GROUP BY goalId")
    fun goalSaved(): Flow<List<GoalSaved>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(t: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<TransactionEntity>)

    @Update
    suspend fun update(t: TransactionEntity)

    @Delete
    suspend fun delete(t: TransactionEntity)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY id")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY id")
    suspend fun all(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(b: BudgetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<BudgetEntity>)

    @Delete
    suspend fun delete(b: BudgetEntity)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY id")
    fun observeAll(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals ORDER BY id")
    suspend fun all(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(g: GoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<GoalEntity>)

    @Delete
    suspend fun delete(g: GoalEntity)

    @Query("DELETE FROM goals")
    suspend fun deleteAll()
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM recurring_rules ORDER BY nextDate")
    fun observeAll(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules ORDER BY id")
    suspend fun all(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE nextDate <= :today")
    suspend fun due(today: Long): List<RecurringRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(r: RecurringRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<RecurringRuleEntity>)

    @Update
    suspend fun update(r: RecurringRuleEntity)

    @Delete
    suspend fun delete(r: RecurringRuleEntity)

    @Query("DELETE FROM recurring_rules")
    suspend fun deleteAll()
}

@Dao
interface AlertDao {
    @Query("SELECT COUNT(*) FROM alerts_sent WHERE budgetId = :budgetId AND periodKey = :key AND threshold = :threshold")
    suspend fun exists(budgetId: Long, key: String, threshold: Int): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(a: AlertSentEntity): Long

    @Query("DELETE FROM alerts_sent")
    suspend fun deleteAll()
}
