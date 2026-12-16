package co.finanzaspro.domain

import co.finanzaspro.data.BudgetPeriod
import co.finanzaspro.data.Frequency
import co.finanzaspro.data.GoalEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/** Formato colombiano: $1.250.000 (sin decimales). */
object Money {
    fun format(v: Long): String {
        val sign = if (v < 0) "-" else ""
        val digits = abs(v).toString()
        val sb = StringBuilder()
        for (i in digits.indices) {
            sb.append(digits[i])
            val rem = digits.length - 1 - i
            if (rem > 0 && rem % 3 == 0) sb.append('.')
        }
        return "$sign\$$sb"
    }

    /** Convierte solo los dígitos de un texto a pesos (máx. 13 dígitos). */
    fun parse(text: String): Long = text.filter { it.isDigit() }.take(13).toLongOrNull() ?: 0L

    fun compact(v: Long): String = when {
        abs(v) >= 1_000_000 -> {
            val m = v / 100_000 // un decimal
            val s = "${m / 10},${abs(m % 10)}"
            "$s M"
        }
        abs(v) >= 1_000 -> "${v / 1_000} mil"
        else -> v.toString()
    }
}

object Periods {
    val locale: Locale = Locale.forLanguageTag("es-CO")

    fun range(p: BudgetPeriod, d: LocalDate): Pair<Long, Long> = when (p) {
        BudgetPeriod.DAILY -> d.toEpochDay() to d.toEpochDay()
        BudgetPeriod.WEEKLY -> {
            val s = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            s.toEpochDay() to s.plusDays(6).toEpochDay()
        }
        BudgetPeriod.MONTHLY -> d.withDayOfMonth(1).toEpochDay() to d.withDayOfMonth(d.lengthOfMonth()).toEpochDay()
        BudgetPeriod.YEARLY -> d.withDayOfYear(1).toEpochDay() to d.withDayOfYear(d.lengthOfYear()).toEpochDay()
    }

    /** Clave única del periodo (para no repetir alertas). */
    fun key(p: BudgetPeriod, d: LocalDate): String = when (p) {
        BudgetPeriod.DAILY -> d.toString()
        BudgetPeriod.WEEKLY -> "W" + d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
        BudgetPeriod.MONTHLY -> "M" + d.year + "-" + d.monthValue
        BudgetPeriod.YEARLY -> "Y" + d.year
    }

    fun shift(p: BudgetPeriod, d: LocalDate, n: Long): LocalDate = when (p) {
        BudgetPeriod.DAILY -> d.plusDays(n)
        BudgetPeriod.WEEKLY -> d.plusWeeks(n)
        BudgetPeriod.MONTHLY -> d.plusMonths(n)
        BudgetPeriod.YEARLY -> d.plusYears(n)
    }

    fun periodName(p: BudgetPeriod): String = when (p) {
        BudgetPeriod.DAILY -> "Diario"
        BudgetPeriod.WEEKLY -> "Semanal"
        BudgetPeriod.MONTHLY -> "Mensual"
        BudgetPeriod.YEARLY -> "Anual"
    }

    fun monthName(m: Int): String =
        java.time.Month.of(m).getDisplayName(java.time.format.TextStyle.FULL, locale)
            .replaceFirstChar { it.uppercase() }

    fun label(p: BudgetPeriod, d: LocalDate): String = when (p) {
        BudgetPeriod.DAILY -> "${d.dayOfMonth} ${monthName(d.monthValue)} ${d.year}"
        BudgetPeriod.WEEKLY -> {
            val (f, t) = range(p, d)
            val a = LocalDate.ofEpochDay(f)
            val b = LocalDate.ofEpochDay(t)
            "${a.dayOfMonth} ${monthName(a.monthValue).take(3)} – ${b.dayOfMonth} ${monthName(b.monthValue).take(3)} ${b.year}"
        }
        BudgetPeriod.MONTHLY -> "${monthName(d.monthValue)} ${d.year}"
        BudgetPeriod.YEARLY -> "${d.year}"
    }

    /** Siguiente fecha de una recurrencia. Para mensual/anual respeta el día original (ej. 31 → fin de mes). */
    fun advance(f: Frequency, d: LocalDate, anchorDay: Int): LocalDate = when (f) {
        Frequency.ONCE -> d
        Frequency.WEEKLY -> d.plusWeeks(1)
        Frequency.BIWEEKLY -> d.plusWeeks(2)
        Frequency.MONTHLY -> {
            val n = d.withDayOfMonth(1).plusMonths(1)
            n.withDayOfMonth(min(anchorDay, n.lengthOfMonth()))
        }
        Frequency.YEARLY -> {
            val n = d.withDayOfMonth(1).plusYears(1)
            n.withDayOfMonth(min(anchorDay, n.lengthOfMonth()))
        }
    }

    fun frequencyName(f: Frequency): String = when (f) {
        Frequency.ONCE -> "Único"
        Frequency.WEEKLY -> "Semanal"
        Frequency.BIWEEKLY -> "Quincenal"
        Frequency.MONTHLY -> "Mensual"
        Frequency.YEARLY -> "Anual"
    }
}

enum class GoalState { COMPLETE, ON_TRACK, LATE, OVERDUE, PAUSED, NO_CONTRIBUTION }

data class GoalStatus(
    val saved: Long,
    val pending: Long,
    val pct: Int,
    val monthsLeft: Int,
    val requiredMonthly: Long,
    val projectedDate: LocalDate?,
    val state: GoalState,
)

object Finance {
    fun ceilDiv(a: Long, b: Long): Long = if (b <= 0) 0 else (a + b - 1) / b

    fun percent(part: Long, whole: Long): Int = if (whole <= 0) 0 else (part * 100 / whole).toInt()

    /**
     * Meta de ahorro.
     * - meses restantes = meses del calendario entre hoy y la fecha límite, contando el mes actual (mínimo 1).
     * - aporte requerido = redondeo hacia arriba de (pendiente / meses restantes).
     * - si la fecha ya venció y hay pendiente, el estado es OVERDUE y no se divide.
     */
    fun goal(g: GoalEntity, contributions: Long, today: LocalDate): GoalStatus {
        val saved = g.initial + contributions
        val pending = maxOf(0L, g.target - saved)
        val pct = percent(minOf(saved, g.target).coerceAtLeast(0), g.target)
        val deadline = LocalDate.ofEpochDay(g.deadline)
        val overdue = deadline.isBefore(today) && pending > 0
        val monthsLeft = if (overdue) 0
        else (ChronoUnit.MONTHS.between(today.withDayOfMonth(1), deadline.withDayOfMonth(1)).toInt() + 1).coerceAtLeast(1)
        val required = when {
            pending == 0L -> 0L
            overdue -> pending
            else -> ceilDiv(pending, monthsLeft.toLong())
        }
        val projected = if (pending > 0 && g.monthly > 0) today.plusMonths(ceilDiv(pending, g.monthly)) else null
        val state = when {
            pending == 0L -> GoalState.COMPLETE
            g.paused -> GoalState.PAUSED
            overdue -> GoalState.OVERDUE
            g.monthly <= 0 -> GoalState.NO_CONTRIBUTION
            projected != null && !projected.isAfter(deadline) -> GoalState.ON_TRACK
            else -> GoalState.LATE
        }
        return GoalStatus(saved, pending, pct, monthsLeft, required, projected, state)
    }
}
