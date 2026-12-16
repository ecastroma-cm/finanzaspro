@file:OptIn(ExperimentalCoroutinesApi::class)

package co.finanzaspro

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import co.finanzaspro.data.AccountEntity
import co.finanzaspro.data.BackupManager
import co.finanzaspro.data.BudgetEntity
import co.finanzaspro.data.BudgetPeriod
import co.finanzaspro.data.CategoryEntity
import co.finanzaspro.data.CategoryTotal
import co.finanzaspro.data.GoalEntity
import co.finanzaspro.data.RecurringRuleEntity
import co.finanzaspro.data.TransactionEntity
import co.finanzaspro.data.TxType
import co.finanzaspro.domain.Assistant
import co.finanzaspro.domain.AssistantResult
import co.finanzaspro.domain.Periods
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class ReportData(val income: Long, val expense: Long, val goal: Long, val byCategory: List<CategoryTotal>)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val fa = app as FinanzasApp
    val repo = fa.repo
    val settings = fa.settings
    private val backup: BackupManager = fa.backup
    private val txDao = repo.tx

    private fun <T> Flow<T>.state(init: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), init)

    val today = MutableStateFlow(LocalDate.now())

    fun refreshToday() {
        today.value = LocalDate.now()
        viewModelScope.launch { repo.runRecurring(LocalDate.now()) }
    }

    init {
        viewModelScope.launch {
            if (!settings.seeded) {
                repo.seed()
                settings.markSeeded()
            }
            repo.runRecurring(LocalDate.now())
        }
    }

    // ---------- Datos base ----------
    val accounts = repo.accounts.observeAll().state(emptyList())
    val balances = repo.accounts.observeBalances().map { l -> l.associate { it.accountId to it.balance } }.state(emptyMap())
    val categories = repo.categories.observeAll().state(emptyList())
    val goals = repo.goals.observeAll().state(emptyList())
    val goalSaved = txDao.goalSaved().map { l -> l.associate { it.goalId to it.total } }.state(emptyMap())
    val budgets = repo.budgets.observeAll().state(emptyList())
    val rules = repo.rules.observeAll().state(emptyList())
    val recent = txDao.observeRecent(5).state(emptyList())

    /** Ahorro acumulado = ahorros iniciales de las metas + aportes (menos retiros). */
    val savedTotal = combine(goals, goalSaved) { gs, saved -> gs.sumOf { it.initial } + saved.values.sum() }.state(0L)

    // ---------- Mes seleccionado (Inicio y Movimientos) ----------
    val month = MutableStateFlow(YearMonth.now())
    private val monthRange = month.map { it.atDay(1).toEpochDay() to it.atEndOfMonth().toEpochDay() }
    val monthIncome = monthRange.flatMapLatest { txDao.incomeTotal(it.first, it.second) }.state(0L)
    val monthExpense = monthRange.flatMapLatest { txDao.expenseTotal(it.first, it.second) }.state(0L)
    val monthByCategory = monthRange.flatMapLatest { txDao.expenseByCategory(it.first, it.second) }.state(emptyList())
    val monthTransactions = monthRange.flatMapLatest { txDao.observeRange(it.first, it.second) }.state(emptyList())

    fun shiftMonth(n: Long) {
        month.value = month.value.plusMonths(n)
    }

    // ---------- Presupuestos: gasto real del periodo actual de cada presupuesto ----------
    val budgetSpent = combine(budgets, today) { b, t -> b to t }.flatMapLatest { (list, t) ->
        if (list.isEmpty()) flowOf(emptyMap<Long, Long>())
        else combine(
            list.map { b ->
                val (f, to) = Periods.range(b.period, t)
                txDao.observeExpenseSum(f, to, b.categoryId).map { b.id to it }
            }
        ) { arr -> arr.toMap() }
    }.state(emptyMap())

    // ---------- Reportes ----------
    val reportPeriod = MutableStateFlow(BudgetPeriod.MONTHLY)
    val reportDate = MutableStateFlow(LocalDate.now())

    private fun reportFor(p: BudgetPeriod, d: LocalDate): Flow<ReportData> {
        val (f, t) = Periods.range(p, d)
        return combine(txDao.incomeTotal(f, t), txDao.expenseTotal(f, t), txDao.goalTotal(f, t), txDao.expenseByCategory(f, t)) { i, e, g, c ->
            ReportData(i, e, g, c)
        }
    }

    private val reportKey = combine(reportPeriod, reportDate) { p, d -> p to d }
    val reportCurrent = reportKey.flatMapLatest { (p, d) -> reportFor(p, d) }.state(ReportData(0, 0, 0, emptyList()))
    val reportPrevious = reportKey.flatMapLatest { (p, d) -> reportFor(p, Periods.shift(p, d, -1)) }.state(ReportData(0, 0, 0, emptyList()))
    val reportYearTxs = reportDate.flatMapLatest { d ->
        val (f, t) = Periods.range(BudgetPeriod.YEARLY, d)
        txDao.observeRange(f, t)
    }.state(emptyList())

    // ---------- Asistente (últimos 6 meses) ----------
    private val assistantTxs = today.flatMapLatest { t ->
        txDao.observeRange(t.withDayOfMonth(1).minusMonths(5).toEpochDay(), t.toEpochDay())
    }
    val assistant = combine(assistantTxs, categories, budgets, savedTotal, today) { txs, cats, bs, saved, t ->
        Assistant.analyze(txs, cats.associateBy { it.id }, bs, t, saved)
    }.state<AssistantResult?>(null)

    // ---------- Acciones ----------
    suspend fun getTx(id: Long): TransactionEntity? = txDao.getById(id)

    fun saveTx(t: TransactionEntity) {
        viewModelScope.launch { repo.saveTransaction(t) }
    }

    fun deleteTx(t: TransactionEntity) {
        viewModelScope.launch { repo.deleteTransaction(t) }
    }

    fun restoreTx(t: TransactionEntity) {
        viewModelScope.launch { repo.restoreTransaction(t) }
    }

    fun saveBudget(b: BudgetEntity) {
        viewModelScope.launch {
            repo.budgets.insert(b)
            repo.checkAlerts(LocalDate.now())
        }
    }

    fun deleteBudget(b: BudgetEntity) {
        viewModelScope.launch { repo.budgets.delete(b) }
    }

    fun saveGoal(g: GoalEntity) {
        viewModelScope.launch { repo.goals.insert(g) }
    }

    fun deleteGoal(g: GoalEntity) {
        viewModelScope.launch { repo.goals.delete(g) }
    }

    fun saveAccount(a: AccountEntity) {
        viewModelScope.launch { if (a.id == 0L) repo.accounts.insert(a) else repo.accounts.update(a) }
    }

    fun saveCategory(c: CategoryEntity) {
        viewModelScope.launch { repo.categories.insert(c) }
    }

    fun deleteCategory(c: CategoryEntity) {
        viewModelScope.launch { repo.categories.delete(c) }
    }

    fun deleteRule(r: RecurringRuleEntity) {
        viewModelScope.launch { repo.rules.delete(r) }
    }

    /** Aporte (monto > 0) o retiro (monto < 0) de una meta, registrado como movimiento. */
    fun contributeToGoal(goalId: Long, accountId: Long, amount: Long, name: String) {
        val t = TransactionEntity(
            type = TxType.GOAL_CONTRIBUTION, amount = amount, date = LocalDate.now().toEpochDay(), categoryId = null,
            description = name, scope = co.finanzaspro.data.Scope.PERSONAL, member = "", accountId = accountId,
            toAccountId = null, goalId = goalId,
        )
        saveTx(t)
    }

    // ---------- Copias de seguridad ----------
    suspend fun exportJson(): String = backup.exportJson()
    suspend fun exportCsv(): String = backup.exportCsv()
    fun parseBackup(text: String): BackupManager.Parsed = backup.parse(text)
    suspend fun restoreBackup(p: BackupManager.Parsed) {
        backup.restore(p)
    }
}
