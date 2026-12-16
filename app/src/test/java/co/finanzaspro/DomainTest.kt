package co.finanzaspro

import co.finanzaspro.data.BudgetPeriod
import co.finanzaspro.data.Frequency
import co.finanzaspro.data.GoalEntity
import co.finanzaspro.data.Scope
import co.finanzaspro.data.TransactionEntity
import co.finanzaspro.data.TxType
import co.finanzaspro.domain.Assistant
import co.finanzaspro.domain.Finance
import co.finanzaspro.domain.GoalState
import co.finanzaspro.domain.Money
import co.finanzaspro.domain.Periods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DomainTest {

    @Test fun formatoMonedaColombiano() {
        assertEquals("$1.250.000", Money.format(1_250_000))
        assertEquals("$0", Money.format(0))
        assertEquals("$999", Money.format(999))
        assertEquals("$1.000", Money.format(1000))
        assertEquals("-$45.500", Money.format(-45_500))
    }

    @Test fun parseSoloDigitos() {
        assertEquals(1250000L, Money.parse("1.250.000"))
        assertEquals(0L, Money.parse(""))
    }

    @Test fun semanaEmpiezaEnLunes() {
        val miercoles = LocalDate.of(2026, 12, 16)
        val (f, t) = Periods.range(BudgetPeriod.WEEKLY, miercoles)
        assertEquals(LocalDate.of(2026, 12, 14).toEpochDay(), f)
        assertEquals(LocalDate.of(2026, 12, 20).toEpochDay(), t)
    }

    @Test fun mesAnioBisiesto() {
        val (f, t) = Periods.range(BudgetPeriod.MONTHLY, LocalDate.of(2028, 2, 10))
        assertEquals(LocalDate.of(2028, 2, 1).toEpochDay(), f)
        assertEquals(LocalDate.of(2028, 2, 29).toEpochDay(), t)
    }

    @Test fun recurrenciaMensualRespetaFinDeMes() {
        val enero31 = LocalDate.of(2026, 1, 31)
        val feb = Periods.advance(Frequency.MONTHLY, enero31, 31)
        assertEquals(LocalDate.of(2026, 2, 28), feb)
        val mar = Periods.advance(Frequency.MONTHLY, feb, 31)
        assertEquals(LocalDate.of(2026, 3, 31), mar)
    }

    private fun goal(target: Long, initial: Long, deadline: LocalDate, monthly: Long, paused: Boolean = false) =
        GoalEntity(1, "Viaje", target, initial, deadline.toEpochDay(), monthly, paused)

    @Test fun aporteRequeridoRedondeaHaciaArriba() {
        val hoy = LocalDate.of(2026, 12, 16)
        // 10 millones, 1 millón ahorrado, vence en junio 2027 → diciembre..junio = 7 meses
        val s = Finance.goal(goal(10_000_000, 1_000_000, LocalDate.of(2027, 6, 30), 0), 0, hoy)
        assertEquals(7, s.monthsLeft)
        assertEquals(1_285_715L, s.requiredMonthly) // 9.000.000 / 7 = 1.285.714,28 → 1.285.715
        assertEquals(10, s.pct)
        assertEquals(GoalState.NO_CONTRIBUTION, s.state)
    }

    @Test fun metaVencidaNoDivide() {
        val hoy = LocalDate.of(2026, 12, 16)
        val s = Finance.goal(goal(1_000_000, 100_000, LocalDate.of(2026, 11, 1), 50_000), 0, hoy)
        assertEquals(GoalState.OVERDUE, s.state)
        assertEquals(900_000L, s.requiredMonthly)
    }

    @Test fun metaCumplida() {
        val hoy = LocalDate.of(2026, 12, 16)
        val s = Finance.goal(goal(1_000_000, 400_000, LocalDate.of(2027, 1, 1), 0), 700_000, hoy)
        assertEquals(GoalState.COMPLETE, s.state)
        assertEquals(100, s.pct)
        assertEquals(0L, s.pending)
        assertNull(s.projectedDate)
    }

    @Test fun metaEnCaminoSegunAporteProgramado() {
        val hoy = LocalDate.of(2026, 12, 16)
        val s = Finance.goal(goal(1_200_000, 0, LocalDate.of(2027, 12, 16), 100_000), 0, hoy)
        assertEquals(GoalState.ON_TRACK, s.state)
        assertEquals(LocalDate.of(2027, 12, 16), s.projectedDate)
    }

    @Test fun presupuestoEnCeroNoDivide() {
        assertEquals(0, Finance.percent(500, 0))
        assertEquals(150, Finance.percent(150, 100))
    }

    private fun tx(type: TxType, amount: Long, date: LocalDate) =
        TransactionEntity(0, type, amount, date.toEpochDay(), 1, "", Scope.PERSONAL, "", 1, null, null)

    @Test fun asistenteDatosInsuficientes() {
        val hoy = LocalDate.of(2026, 12, 16)
        val r = Assistant.analyze(listOf(tx(TxType.EXPENSE, 10_000, hoy)), emptyMap(), emptyList(), hoy, 0)
        assertFalse(r.sufficient)
    }

    @Test fun asistenteCalculaCapacidadReal() {
        val hoy = LocalDate.of(2026, 12, 16)
        val lista = mutableListOf<TransactionEntity>()
        for (m in 1..3) {
            val base = LocalDate.of(2026, 9 + m - 1, 5)
            lista += tx(TxType.INCOME_FIXED, 3_000_000, base)
            repeat(5) { lista += tx(TxType.EXPENSE, 400_000, base.plusDays(it.toLong())) }
        }
        val r = Assistant.analyze(lista, emptyMap(), emptyList(), hoy, 0)
        assertTrue(r.sufficient)
        assertEquals(3_000_000L, r.avgIncome)
        assertEquals(2_000_000L, r.avgExpense)
        assertEquals(1_000_000L, r.capacity)
        assertEquals(12_000_000L, r.scenarios[1].in12)
    }
}
