package co.finanzaspro.domain

import co.finanzaspro.data.BudgetEntity
import co.finanzaspro.data.CategoryEntity
import co.finanzaspro.data.TransactionEntity
import co.finanzaspro.data.TxType
import co.finanzaspro.data.isIncome
import java.time.LocalDate
import java.time.YearMonth

enum class InsightLevel { OK, INFO, WARN }

data class Insight(val title: String, val detail: String, val level: InsightLevel)

data class Scenario(val name: String, val monthly: Long, val in12: Long, val in24: Long)

data class AssistantResult(
    val sufficient: Boolean,
    val message: String,
    val avgIncome: Long,
    val avgExpense: Long,
    val capacity: Long,
    val scenarios: List<Scenario>,
    val insights: List<Insight>,
    /** Promedio mensual de gasto por categoría (clave -1 = sin categoría). */
    val categoryMonthlyAvg: Map<Long, Long>,
    val monthsUsed: Int,
)

/**
 * Asistente determinista: solo usa los movimientos reales registrados (sin IA externa, sin datos inventados).
 * Con menos de 30 días de datos o menos de 5 gastos responde "datos insuficientes".
 */
object Assistant {
    private fun empty(msg: String) = AssistantResult(false, msg, 0, 0, 0, emptyList(), emptyList(), emptyMap(), 0)

    fun analyze(
        txs: List<TransactionEntity>,
        cats: Map<Long, CategoryEntity>,
        budgets: List<BudgetEntity>,
        today: LocalDate,
        currentSaved: Long,
    ): AssistantResult {
        val expenses = txs.filter { it.type == TxType.EXPENSE }
        if (txs.isEmpty() || expenses.size < 5) {
            return empty("Aún no hay datos suficientes. Registra al menos 5 gastos durante 30 días para recibir recomendaciones.")
        }
        val first = txs.minOf { it.date }
        if (today.toEpochDay() - first < 30) {
            return empty("Tus movimientos cubren menos de 30 días. Sigue registrando para obtener un análisis confiable.")
        }

        val currentYm = YearMonth.from(today)
        val firstYm = YearMonth.from(LocalDate.ofEpochDay(first))
        // Se usan meses completos; solo si no hay ninguno se usa el mes en curso.
        val lastYm = if (firstYm.isBefore(currentYm)) currentYm.minusMonths(1) else currentYm
        val months = generateSequence(firstYm) { it.plusMonths(1) }.takeWhile { !it.isAfter(lastYm) }.toList()
        val n = months.size.toLong()

        fun ym(t: TransactionEntity) = YearMonth.from(LocalDate.ofEpochDay(t.date))
        val used = txs.filter { ym(it) in months }
        val incomeByMonth = months.associateWith { m -> used.filter { ym(it) == m && it.type.isIncome() }.sumOf { it.amount } }
        val expenseByMonth = months.associateWith { m -> used.filter { ym(it) == m && it.type == TxType.EXPENSE }.sumOf { it.amount } }

        val avgIncome = incomeByMonth.values.sum() / n
        val avgExpense = expenseByMonth.values.sum() / n
        val capacity = avgIncome - avgExpense
        val minIncome = incomeByMonth.values.minOrNull() ?: 0L

        fun scenario(name: String, monthly: Long) = Scenario(name, monthly, currentSaved + monthly * 12, currentSaved + monthly * 24)
        val scenarios = listOf(
            scenario("Prudente (mes de menor ingreso)", minIncome - avgExpense),
            scenario("Base (promedio real)", capacity),
            scenario("Optimista (gastas 10 % menos)", avgIncome - avgExpense * 90 / 100),
        )

        val catAvg = used.filter { it.type == TxType.EXPENSE }
            .groupBy { it.categoryId ?: -1L }
            .mapValues { (_, l) -> l.sumOf { it.amount } / n }

        fun catName(id: Long) = cats[id]?.name ?: "Sin categoría"
        val insights = mutableListOf<Insight>()

        // 1. Capacidad real
        if (capacity < 0) {
            insights += Insight(
                "Gastas más de lo que ingresas",
                "En promedio ingresas ${Money.format(avgIncome)} y gastas ${Money.format(avgExpense)} al mes: déficit de ${Money.format(-capacity)} mensuales.",
                InsightLevel.WARN,
            )
        } else if (avgIncome > 0) {
            val rate = Finance.percent(capacity, avgIncome)
            insights += Insight(
                "Tu capacidad real de ahorro",
                "Ahorras en promedio ${Money.format(capacity)} al mes (${rate} % de tus ingresos).",
                InsightLevel.OK,
            )
        }

        // 2. Categorías con gasto elevado
        val totalExp = catAvg.values.sum()
        catAvg.entries.sortedByDescending { it.value }.take(3).forEach { (id, v) ->
            val share = Finance.percent(v, totalExp)
            if (share >= 30) {
                insights += Insight(
                    "${catName(id)} concentra el $share % de tus gastos",
                    "Promedio de ${Money.format(v)} al mes. Podrías fijar un límite de ${Money.format(v * 90 / 100)} (10 % menos) y ahorrarías ${Money.format(v / 10)} mensuales.",
                    InsightLevel.INFO,
                )
            }
        }

        // 3. Desviación del mes actual frente al promedio de meses anteriores
        val prior = months.filter { it.isBefore(currentYm) }.takeLast(3)
        if (prior.size >= 2) {
            val curByCat = txs.filter { it.type == TxType.EXPENSE && ym(it) == currentYm }.groupBy { it.categoryId ?: -1L }
            curByCat.forEach { (id, list) ->
                val cur = list.sumOf { it.amount }
                val avg = prior.sumOf { m -> used.filter { ym(it) == m && it.type == TxType.EXPENSE && (it.categoryId ?: -1L) == id }.sumOf { it.amount } } / prior.size
                if (avg > 0 && cur > avg * 125 / 100 && cur - avg >= 50_000) {
                    insights += Insight(
                        "${catName(id)} va por encima de tu promedio",
                        "Este mes llevas ${Money.format(cur)}; tu promedio de los últimos ${prior.size} meses es ${Money.format(avg)} (${Finance.percent(cur - avg, avg)} % más).",
                        InsightLevel.WARN,
                    )
                }
            }
        }

        // 4. Desviaciones presupuestarias del periodo actual
        val windowStart = today.withDayOfMonth(1).minusMonths(5).toEpochDay()
        budgets.forEach { b ->
            val (f, t) = Periods.range(b.period, today)
            if (f < windowStart || b.amount <= 0) return@forEach
            val spent = txs.filter { it.type == TxType.EXPENSE && it.date in f..t && (b.categoryId == null || it.categoryId == b.categoryId) }.sumOf { it.amount }
            val pct = Finance.percent(spent, b.amount)
            val name = if (b.categoryId == null) "total" else catName(b.categoryId)
            if (pct >= 100) {
                insights += Insight(
                    "Superaste el presupuesto ${Periods.periodName(b.period).lowercase()} ($name)",
                    "Gastado ${Money.format(spent)} de ${Money.format(b.amount)} (${pct} %).",
                    InsightLevel.WARN,
                )
            } else if (pct >= 85) {
                insights += Insight(
                    "Cerca del límite ${Periods.periodName(b.period).lowercase()} ($name)",
                    "Llevas ${pct} %: te quedan ${Money.format(b.amount - spent)}.",
                    InsightLevel.WARN,
                )
            }
        }

        return AssistantResult(true, "", avgIncome, avgExpense, capacity, scenarios, insights, catAvg, months.size)
    }
}
