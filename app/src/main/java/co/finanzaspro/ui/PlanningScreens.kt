package co.finanzaspro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import co.finanzaspro.AppViewModel
import co.finanzaspro.data.AccountEntity
import co.finanzaspro.data.BudgetEntity
import co.finanzaspro.data.BudgetPeriod
import co.finanzaspro.data.CategoryEntity
import co.finanzaspro.data.CategoryKind
import co.finanzaspro.data.GoalEntity
import co.finanzaspro.domain.Finance
import co.finanzaspro.domain.GoalState
import co.finanzaspro.domain.Money
import co.finanzaspro.domain.Periods
import java.time.LocalDate

// ====================== PRESUPUESTOS ======================

@Composable
fun BudgetsScreen(vm: AppViewModel) {
    val budgets by vm.budgets.collectAsState()
    val spent by vm.budgetSpent.collectAsState()
    val cats by vm.categories.collectAsState()
    val catMap = cats.associateBy { it.id }
    val today by vm.today.collectAsState()
    var editing by remember { mutableStateOf<BudgetEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    // Aviso de incoherencia: la suma de límites por categoría supera el presupuesto total del mismo periodo.
    val warnings = BudgetPeriod.values().mapNotNull { p ->
        val same = budgets.filter { it.period == p }
        val total = same.firstOrNull { it.categoryId == null }
        val sumCats = same.filter { it.categoryId != null }.sumOf { it.amount }
        if (total != null && sumCats > total.amount) "Presupuesto ${Periods.periodName(p).lowercase()}: los límites por categoría suman ${Money.format(sumCats)} y superan el total de ${Money.format(total.amount)}." else null
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Presupuestos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Proyectado frente a gasto real del periodo actual (${Periods.label(BudgetPeriod.MONTHLY, today)}).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { PrimaryButton("Nuevo presupuesto") { creating = true } }
        warnings.forEach { w ->
            item {
                SectionCard { Text("⚠️ $w", color = Fin.alert) }
            }
        }
        if (budgets.isEmpty()) {
            item { EmptyState("Crea un presupuesto diario, semanal, mensual o anual, total o por categoría. Recibirás alertas al 70 %, 85 % y 100 %.") }
        }
        BudgetPeriod.values().forEach { p ->
            val list = budgets.filter { it.period == p }
            if (list.isNotEmpty()) {
                item { Text(Periods.periodName(p), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                items(list, key = { it.id }) { b ->
                    val s = spent[b.id] ?: 0L
                    val pct = Finance.percent(s, b.amount)
                    SectionCard {
                        val name = b.categoryId?.let { catMap[it] }?.let { it.icon + " " + it.name } ?: "💰 Total de gastos"
                        Text(name, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Presupuesto ${b.amount.cop()}")
                            Text("Real ${s.cop()}")
                        }
                        Text(
                            if (b.amount - s >= 0) "Disponible: ${(b.amount - s).cop()}" else "Excedido por ${(s - b.amount).cop()}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(6.dp))
                        BudgetBar(pct)
                        Row {
                            TextButton(onClick = { editing = b }) { Text("Editar") }
                            TextButton(onClick = { vm.deleteBudget(b) }) { Text("Eliminar") }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (creating || editing != null) {
        BudgetDialog(
            initial = editing,
            categories = cats.filter { it.kind == CategoryKind.EXPENSE },
            onDismiss = { creating = false; editing = null },
            onSave = { vm.saveBudget(it); creating = false; editing = null },
        )
    }
}

private data class CatOpt(val cat: CategoryEntity?)

@Composable
private fun BudgetDialog(initial: BudgetEntity?, categories: List<CategoryEntity>, onDismiss: () -> Unit, onSave: (BudgetEntity) -> Unit) {
    var period by remember { mutableStateOf(initial?.period ?: BudgetPeriod.MONTHLY) }
    var categoryId by remember { mutableStateOf(initial?.categoryId) }
    var digits by remember { mutableStateOf(initial?.amount?.toString() ?: "") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo presupuesto" else "Editar presupuesto") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Picker("Periodo", BudgetPeriod.values().toList(), period, { Periods.periodName(it) }) { period = it }
                val opts = listOf(CatOpt(null)) + categories.map { CatOpt(it) }
                Picker("Aplica a", opts, opts.first { it.cat?.id == categoryId }, { o -> o.cat?.let { c -> c.icon + " " + c.name } ?: "Total de gastos" }) { categoryId = it.cat?.id }
                CopField("Valor del presupuesto", digits, { digits = it }, error = error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = Money.parse(digits)
                if (v <= 0) error = true else onSave(BudgetEntity(id = initial?.id ?: 0, period = period, categoryId = categoryId, amount = v))
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ====================== METAS ======================

@Composable
fun GoalsScreen(vm: AppViewModel) {
    val goals by vm.goals.collectAsState()
    val saved by vm.goalSaved.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val today by vm.today.collectAsState()
    var editing by remember { mutableStateOf<GoalEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var contributing by remember { mutableStateOf<GoalEntity?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Metas de ahorro", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        item { PrimaryButton("Nueva meta") { creating = true } }
        if (goals.isEmpty()) item { EmptyState("Crea tu primera meta: un viaje, un fondo de emergencia, una moto…") }
        items(goals, key = { it.id }) { g ->
            val st = Finance.goal(g, saved[g.id] ?: 0L, today)
            SectionCard {
                Text("🎯 ${g.name}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Meta ${g.target.cop()} · Fecha límite ${LocalDate.ofEpochDay(g.deadline).let { "${it.dayOfMonth} ${Periods.monthName(it.monthValue)} ${it.year}" }}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { (st.pct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(10.dp),
                    color = Fin.savings,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${st.pct} % cumplido", fontWeight = FontWeight.SemiBold)
                    Text("Pendiente ${st.pending.cop()}")
                }
                Text("Ahorrado ${st.saved.cop()}", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                when (st.state) {
                    GoalState.COMPLETE -> Text("🎉 ¡Meta cumplida!", fontWeight = FontWeight.Bold)
                    GoalState.OVERDUE -> Text("⛔ Fecha vencida. Faltan ${st.pending.cop()}.", color = Fin.expense)
                    else -> {
                        Text("Debes ahorrar ${st.requiredMonthly.cop()} al mes (${st.monthsLeft} ${if (st.monthsLeft == 1) "mes" else "meses"}).")
                        if (g.monthly > 0) Text("Aporte programado: ${g.monthly.cop()} al mes", style = MaterialTheme.typography.bodySmall)
                        st.projectedDate?.let { Text("Proyección: la cumplirías en ${Periods.monthName(it.monthValue)} ${it.year}", style = MaterialTheme.typography.bodySmall) }
                        val msg = when (st.state) {
                            GoalState.ON_TRACK -> "✅ En camino"
                            GoalState.LATE -> "⚠️ Atrasada: con tu aporte actual llegarías después de la fecha límite"
                            GoalState.PAUSED -> "⏸ Pausada"
                            else -> "ℹ️ Define un aporte mensual para ver la proyección"
                        }
                        Text(msg, fontWeight = FontWeight.SemiBold)
                    }
                }
                Row {
                    TextButton(onClick = { contributing = g }) { Text("Aportar / retirar") }
                    TextButton(onClick = { editing = g }) { Text("Editar") }
                    TextButton(onClick = { vm.saveGoal(g.copy(paused = !g.paused)) }) { Text(if (g.paused) "Reanudar" else "Pausar") }
                }
                TextButton(onClick = { vm.deleteGoal(g) }) { Text("Eliminar meta") }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (creating || editing != null) {
        GoalDialog(editing, onDismiss = { creating = false; editing = null }) { vm.saveGoal(it); creating = false; editing = null }
    }
    contributing?.let { g ->
        ContributionDialog(g, accounts.filter { !it.archived }, onDismiss = { contributing = null }) { accId, amount ->
            vm.contributeToGoal(g.id, accId, amount, g.name)
            contributing = null
        }
    }
}

@Composable
private fun GoalDialog(initial: GoalEntity?, onDismiss: () -> Unit, onSave: (GoalEntity) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var target by remember { mutableStateOf(initial?.target?.toString() ?: "") }
    var start by remember { mutableStateOf(initial?.initial?.toString() ?: "") }
    var monthly by remember { mutableStateOf(initial?.monthly?.toString() ?: "") }
    var deadline by remember { mutableStateOf(initial?.let { LocalDate.ofEpochDay(it.deadline) } ?: LocalDate.now().plusMonths(12)) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nueva meta" else "Editar meta") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true, isError = error && name.isBlank())
                CopField("Valor objetivo", target, { target = it }, error = error && Money.parse(target) <= 0)
                CopField("Ahorro inicial", start, { start = it })
                DateField("Fecha límite", deadline) { deadline = it }
                CopField("Aporte mensual programado", monthly, { monthly = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val t = Money.parse(target)
                if (name.isBlank() || t <= 0) error = true
                else onSave(
                    GoalEntity(
                        id = initial?.id ?: 0, name = name.trim(), target = t, initial = Money.parse(start),
                        deadline = deadline.toEpochDay(), monthly = Money.parse(monthly), paused = initial?.paused ?: false,
                    )
                )
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun ContributionDialog(goal: GoalEntity, accounts: List<AccountEntity>, onDismiss: () -> Unit, onSave: (Long, Long) -> Unit) {
    var digits by remember { mutableStateOf("") }
    var withdraw by remember { mutableStateOf(false) }
    var accId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(goal.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(selected = !withdraw, onClick = { withdraw = false }, label = { Text("Aportar") })
                    androidx.compose.material3.FilterChip(selected = withdraw, onClick = { withdraw = true }, label = { Text("Retirar") })
                }
                CopField("Valor", digits, { digits = it }, error = error)
                Picker(if (withdraw) "A la cuenta" else "Desde la cuenta", accounts, accounts.firstOrNull { it.id == accId }, { it.name }) { accId = it.id }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = Money.parse(digits)
                val a = accId
                if (v <= 0 || a == null) error = true else onSave(a, if (withdraw) -v else v)
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
