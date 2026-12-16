package co.finanzaspro.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.finanzaspro.AppViewModel
import co.finanzaspro.ReportData
import co.finanzaspro.data.BudgetPeriod
import co.finanzaspro.data.CategoryKind
import co.finanzaspro.data.isIncome
import co.finanzaspro.domain.Finance
import co.finanzaspro.domain.InsightLevel
import co.finanzaspro.domain.Periods
import java.time.LocalDate

// ====================== REPORTES ======================

@Composable
fun ReportsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val period by vm.reportPeriod.collectAsState()
    val date by vm.reportDate.collectAsState()
    val cur by vm.reportCurrent.collectAsState()
    val prev by vm.reportPrevious.collectAsState()
    val yearTxs by vm.reportYearTxs.collectAsState()
    val cats by vm.categories.collectAsState()
    val catMap = cats.associateBy { it.id }
    var selected by remember { mutableStateOf<Int?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ScreenHeader("Reportes", onBack)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BudgetPeriod.values().forEach { p ->
                    FilterChip(selected = period == p, onClick = { vm.reportPeriod.value = p; selected = null }, label = { Text(Periods.periodName(p)) })
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.reportDate.value = Periods.shift(period, date, -1) }) { Text("‹ Anterior") }
                Text(Periods.label(period, date), fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { vm.reportDate.value = Periods.shift(period, date, 1) }) { Text("Siguiente ›") }
            }
        }
        item {
            SectionCard {
                val net = cur.income - cur.expense - cur.goal
                SummaryLine("Ingresos", cur.income.cop(), Fin.income)
                SummaryLine("Gastos", cur.expense.cop(), Fin.expense)
                SummaryLine("Ahorro (aportes a metas)", cur.goal.cop(), Fin.savings)
                SummaryLine("Resultado del periodo", net.cop(), MaterialTheme.colorScheme.onSurface)
            }
        }
        item {
            SectionCard {
                Text("Comparativo con el periodo anterior", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                CompareLine("Ingresos", cur.income, prev.income)
                CompareLine("Gastos", cur.expense, prev.expense)
                CompareLine("Ahorro", cur.goal, prev.goal)
            }
        }
        if (period == BudgetPeriod.YEARLY) {
            item {
                SectionCard {
                    Text("Mes a mes", fontWeight = FontWeight.SemiBold)
                    val inc = LongArray(12)
                    val exp = LongArray(12)
                    yearTxs.forEach { t ->
                        val m = LocalDate.ofEpochDay(t.date).monthValue - 1
                        if (t.type.isIncome()) inc[m] += t.amount
                        if (t.type == co.finanzaspro.data.TxType.EXPENSE) exp[m] += t.amount
                    }
                    BarPairChart(
                        labels = (1..12).map { Periods.monthName(it).take(1) },
                        incomes = inc.toList(), expenses = exp.toList(),
                    )
                    Text("Verde: ingresos · Rojo: gastos", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            SectionCard {
                Text("Distribución de gastos", fontWeight = FontWeight.SemiBold)
                if (cur.byCategory.isEmpty()) {
                    EmptyState("Sin gastos en este periodo.")
                } else {
                    val total = cur.byCategory.sumOf { it.total }
                    val sel = selected?.takeIf { it in cur.byCategory.indices }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        DonutChart(
                            cur.byCategory.mapIndexed { i, c -> ChartColors[i % ChartColors.size] to c.total }, sel,
                            sel?.let { catMap[cur.byCategory[it].categoryId]?.name ?: "Sin categoría" } ?: "Total",
                            (sel?.let { cur.byCategory[it].total } ?: total).cop(),
                        )
                    }
                    cur.byCategory.forEachIndexed { i, c ->
                        LegendRow(
                            ChartColors[i % ChartColors.size],
                            (catMap[c.categoryId]?.icon ?: "📦") + " " + (catMap[c.categoryId]?.name ?: "Sin categoría"),
                            c.total.cop(), Finance.percent(c.total, total), sel == i,
                        ) { selected = if (selected == i) null else i }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CompareLine(label: String, now: Long, before: Long) {
    val text = when {
        before == 0L && now == 0L -> "sin datos"
        before == 0L -> "antes: $0"
        else -> {
            val diff = Finance.percent(kotlin.math.abs(now - before), before)
            (if (now >= before) "▲ $diff %" else "▼ $diff %") + "  (antes ${before.cop()})"
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("$label: ${now.cop()}")
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ====================== ASISTENTE ======================

@Composable
fun AssistantScreen(vm: AppViewModel, onBack: () -> Unit) {
    val result by vm.assistant.collectAsState()
    val cats by vm.categories.collectAsState()
    val catMap = cats.associateBy { it.id }
    var simCat by remember { mutableStateOf<Long?>(null) }
    var simPct by remember { mutableFloatStateOf(10f) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("Asistente financiero", onBack) }
        val r = result
        if (r == null) {
            item { EmptyState("Analizando tus movimientos…") }
        } else if (!r.sufficient) {
            item {
                SectionCard {
                    Text("Datos insuficientes", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(r.message)
                    Spacer(Modifier.height(6.dp))
                    Text("El asistente solo usa tus movimientos reales; no inventa datos.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            item {
                SectionCard {
                    Text("Capacidad real de ahorro", fontWeight = FontWeight.Bold)
                    Text("Promedio de ${r.monthsUsed} ${if (r.monthsUsed == 1) "mes" else "meses"} registrados", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    SummaryLine("Ingresos promedio", r.avgIncome.cop(), Fin.income)
                    SummaryLine("Gastos promedio", r.avgExpense.cop(), Fin.expense)
                    SummaryLine(if (r.capacity >= 0) "Capacidad de ahorro mensual" else "Déficit mensual", kotlin.math.abs(r.capacity).cop(), if (r.capacity >= 0) Fin.savings else Fin.expense)
                }
            }
            item {
                SectionCard {
                    Text("Proyección del ahorro", fontWeight = FontWeight.Bold)
                    Text("Ahorro actual en metas + capacidad mensual", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    r.scenarios.forEach { s ->
                        Text(s.name, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Al mes: ${s.monthly.cop()}", style = MaterialTheme.typography.bodySmall)
                            Text("12 m: ${s.in12.cop()}", style = MaterialTheme.typography.bodySmall)
                            Text("24 m: ${s.in24.cop()}", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            item { Text("Recomendaciones", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            if (r.insights.isEmpty()) {
                item { EmptyState("Todo en orden: no encontré desviaciones en tus datos.") }
            }
            r.insights.forEach { ins ->
                item {
                    SectionCard {
                        val icon = when (ins.level) { InsightLevel.WARN -> "⚠️"; InsightLevel.OK -> "✅"; InsightLevel.INFO -> "💡" }
                        Text("$icon ${ins.title}", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(ins.detail, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item {
                SectionCard {
                    Text("Simulador de escenarios", fontWeight = FontWeight.Bold)
                    Text("¿Y si reduces el gasto de una categoría?", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    val options = r.categoryMonthlyAvg.entries.sortedByDescending { it.value }.map { it.key }
                    Picker(
                        "Categoría", options, simCat?.takeIf { it in options }, { id -> (catMap[id]?.name ?: "Sin categoría") + " (" + (r.categoryMonthlyAvg[id] ?: 0L).let { v -> co.finanzaspro.domain.Money.format(v) } + "/mes)" },
                    ) { simCat = it }
                    Text("Reducción: ${simPct.toInt()} %")
                    Slider(value = simPct, onValueChange = { simPct = it }, valueRange = 0f..50f, steps = 9)
                    val base = simCat?.let { r.categoryMonthlyAvg[it] }
                    if (base != null) {
                        val saving = base * simPct.toInt() / 100
                        Text("Ahorrarías ${saving.cop()} al mes → ${(saving * 12).cop()} en 12 meses.", fontWeight = FontWeight.SemiBold)
                        Text("Capacidad mensual con el ajuste: ${(r.capacity + saving).cop()}", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Elige una categoría para simular.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
