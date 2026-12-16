package co.finanzaspro.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import co.finanzaspro.R
import co.finanzaspro.domain.Finance
import co.finanzaspro.domain.Money
import co.finanzaspro.domain.Periods
import java.time.LocalDate

class AlertNotifier(private val ctx: Context) {
    fun notify(id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    companion object {
        const val CHANNEL = "budget_alerts"
    }
}

class Repo(val db: AppDatabase, private val notifier: AlertNotifier) {
    val accounts = db.accountDao()
    val categories = db.categoryDao()
    val tx = db.transactionDao()
    val budgets = db.budgetDao()
    val goals = db.goalDao()
    val rules = db.ruleDao()
    private val alerts = db.alertDao()

    suspend fun seed() {
        if (accounts.count() == 0) {
            accounts.insertAll(
                listOf(
                    AccountEntity(name = "Efectivo", type = AccountType.CASH, initialBalance = 0),
                    AccountEntity(name = "Banco", type = AccountType.BANK, initialBalance = 0),
                    AccountEntity(name = "Nequi", type = AccountType.WALLET, initialBalance = 0),
                    AccountEntity(name = "Daviplata", type = AccountType.WALLET, initialBalance = 0),
                )
            )
        }
        if (categories.count() == 0) {
            val exp = listOf(
                "🏠" to "Arriendo", "💡" to "Servicios públicos", "🛒" to "Mercado", "🚌" to "Transporte",
                "🩺" to "Salud", "🎓" to "Educación", "💳" to "Deudas", "🎬" to "Ocio", "🐾" to "Mascotas",
                "🎁" to "Regalos", "🏦" to "Costos financieros", "📦" to "Otros gastos",
            )
            val inc = listOf(
                "💼" to "Salario", "🧾" to "Ingresos variables", "🎉" to "Prima de servicios",
                "🏖️" to "Cesantías", "➕" to "Bonificaciones", "💰" to "Otros ingresos",
            )
            categories.insertAll(
                exp.map { CategoryEntity(name = it.second, icon = it.first, kind = CategoryKind.EXPENSE) } +
                    inc.map { CategoryEntity(name = it.second, icon = it.first, kind = CategoryKind.INCOME) }
            )
        }
    }

    /** Guarda un movimiento. Si es nuevo y se repite, crea la regla de recurrencia. */
    suspend fun saveTransaction(t: TransactionEntity) {
        if (t.id == 0L) {
            tx.insert(t)
            if (t.frequency != Frequency.ONCE) {
                val d = LocalDate.ofEpochDay(t.date)
                rules.insert(
                    RecurringRuleEntity(
                        type = t.type, amount = t.amount, categoryId = t.categoryId, description = t.description,
                        scope = t.scope, member = t.member, accountId = t.accountId, toAccountId = t.toAccountId,
                        goalId = t.goalId, frequency = t.frequency,
                        nextDate = Periods.advance(t.frequency, d, d.dayOfMonth).toEpochDay(),
                        anchorDay = d.dayOfMonth,
                    )
                )
            }
        } else {
            tx.update(t)
        }
        checkAlerts(LocalDate.now())
    }

    suspend fun deleteTransaction(t: TransactionEntity) = tx.delete(t)

    suspend fun restoreTransaction(t: TransactionEntity) {
        tx.insert(t)
    }

    /** Genera los movimientos recurrentes vencidos (llamado al abrir la app y una vez al día por WorkManager). */
    suspend fun runRecurring(today: LocalDate) {
        var created = 0
        for (r in rules.due(today.toEpochDay())) {
            var next = LocalDate.ofEpochDay(r.nextDate)
            var guard = 0
            while (!next.isAfter(today) && guard < 400) {
                tx.insert(
                    TransactionEntity(
                        type = r.type, amount = r.amount, date = next.toEpochDay(), categoryId = r.categoryId,
                        description = r.description, scope = r.scope, member = r.member, accountId = r.accountId,
                        toAccountId = r.toAccountId, goalId = r.goalId, frequency = r.frequency,
                    )
                )
                next = Periods.advance(r.frequency, next, r.anchorDay)
                guard++
                created++
            }
            rules.update(r.copy(nextDate = next.toEpochDay()))
        }
        if (created > 0) checkAlerts(today)
    }

    /** Alertas locales al cruzar 70 %, 85 % y 100 %: una sola vez por presupuesto y periodo. */
    suspend fun checkAlerts(today: LocalDate) {
        val cats = categories.all().associateBy { it.id }
        for (b in budgets.all()) {
            if (b.amount <= 0) continue
            val (from, to) = Periods.range(b.period, today)
            val spent = tx.sumExpense(from, to, b.categoryId)
            val pct = Finance.percent(spent, b.amount)
            val key = Periods.key(b.period, today)
            val unsent = listOf(70, 85, 100).filter { pct >= it && alerts.exists(b.id, key, it) == 0 }
            if (unsent.isEmpty()) continue
            unsent.forEach { alerts.insert(AlertSentEntity(budgetId = b.id, periodKey = key, threshold = it)) }
            val top = unsent.max()
            val name = b.categoryId?.let { cats[it]?.name } ?: "total"
            val title = if (top >= 100) "Presupuesto superado ($name)" else "Presupuesto al $top % ($name)"
            val text = "Has gastado ${Money.format(spent)} de ${Money.format(b.amount)} en el presupuesto ${Periods.periodName(b.period).lowercase()}."
            notifier.notify((b.id * 10 + top / 10).toInt(), title, text)
        }
    }
}
