package co.finanzaspro.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TxType { INCOME_FIXED, INCOME_VARIABLE, EXPENSE, TRANSFER, GOAL_CONTRIBUTION }
enum class AccountType { CASH, BANK, WALLET, CREDIT }
enum class CategoryKind { INCOME, EXPENSE }
enum class Scope { PERSONAL, FAMILY }
enum class Frequency { ONCE, WEEKLY, BIWEEKLY, MONTHLY, YEARLY }
enum class BudgetPeriod { DAILY, WEEKLY, MONTHLY, YEARLY }

fun TxType.isIncome(): Boolean = this == TxType.INCOME_FIXED || this == TxType.INCOME_VARIABLE

/** Todos los valores de dinero son enteros en pesos colombianos (nunca Double). */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    /** Para tarjetas de crédito, un valor negativo representa deuda inicial. */
    val initialBalance: Long,
    val scope: Scope = Scope.PERSONAL,
    val archived: Boolean = false,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String,
    val kind: CategoryKind,
)

/**
 * date = LocalDate.toEpochDay().
 * GOAL_CONTRIBUTION: amount > 0 es aporte, amount < 0 es retiro de la meta.
 * TRANSFER: sale de accountId y entra a toAccountId.
 */
@Entity(
    tableName = "transactions",
    indices = [Index("date"), Index("accountId"), Index("categoryId"), Index("type")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    val amount: Long,
    val date: Long,
    val categoryId: Long?,
    val description: String,
    val scope: Scope,
    val member: String,
    val accountId: Long,
    val toAccountId: Long?,
    val goalId: Long?,
    val frequency: Frequency = Frequency.ONCE,
)

@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    val amount: Long,
    val categoryId: Long?,
    val description: String,
    val scope: Scope,
    val member: String,
    val accountId: Long,
    val toAccountId: Long?,
    val goalId: Long?,
    val frequency: Frequency,
    val nextDate: Long,
    val anchorDay: Int,
)

@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val period: BudgetPeriod,
    /** null = presupuesto total (todas las categorías de gasto). */
    val categoryId: Long?,
    val amount: Long,
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Long,
    val initial: Long,
    val deadline: Long,
    val monthly: Long,
    val paused: Boolean = false,
)

@Entity(
    tableName = "alerts_sent",
    indices = [Index(value = ["budgetId", "periodKey", "threshold"], unique = true)],
)
data class AlertSentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val budgetId: Long,
    val periodKey: String,
    val threshold: Int,
)
