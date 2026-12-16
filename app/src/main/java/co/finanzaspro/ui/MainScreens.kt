package co.finanzaspro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.finanzaspro.AppViewModel
import co.finanzaspro.data.AccountEntity
import co.finanzaspro.data.AccountType
import co.finanzaspro.data.CategoryEntity
import co.finanzaspro.data.CategoryKind
import co.finanzaspro.data.Frequency
import co.finanzaspro.data.Scope
import co.finanzaspro.data.TransactionEntity
import co.finanzaspro.data.TxType
import co.finanzaspro.data.isIncome
import co.finanzaspro.domain.Money
import co.finanzaspro.domain.Periods
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

// ====================== INICIO ======================

@Composable
fun HomeScreen(vm: AppViewModel, onSeeBudgets: () -> Unit, onEdit: (Long) -> Unit) {
    val month by vm.month.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val balances by vm.balances.collectAsState()
    val categories by vm.categories.collectAsState()
    val income by vm.monthIncome.collectAsState()
    val expense by vm.monthExpense.collectAsState()
    val saved by vm.savedTotal.collectAsState()
    val byCat by vm.monthByCategory.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val recent by vm.recent.collectAsState()
    var selected by remember { mutableStateOf<Int?>(null) }

    fun bal(a: AccountEntity) = balances[a.id] ?: a.initialBalance
    val active = accounts.filter { !it.archived }
    val available = active.filter { it.type != AccountType.CREDIT }.sumOf { bal(it) }
    val cardDebt = active.filter { it.type == AccountType.CREDIT }.sumOf { bal(it) }.coerceAtMost(0L)
    val catMap = categories.associateBy { it.id }

    // Presupuesto mensual: el total si existe; si no, la suma de límites por categoría.
    val monthly = budgets.filter { it.period == co.finanzaspro.data.BudgetPeriod.MONTHLY }
    val totalBudget = monthly.firstOrNull { it.categoryId == null }
    val budgetAmount: Long?
    val budgetSpent: Long
    if (totalBudget != null) {
        budgetAmount = totalBudget.amount
        budgetSpent = expense
    } else if (monthly.isNotEmpty()) {
        budgetAmount = monthly.sumOf { it.amount }
        val ids = monthly.map { it.categoryId }.toSet()
        budgetSpent = byCat.filter { it.categoryId in ids }.sumOf { it.total }
    } else {
        budgetAmount = null
        budgetSpent = 0
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("FinanzasPro", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            MonthSelector(month) { vm.shiftMonth(it) }
        }
        item {
            Card(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Saldo disponible", color = MaterialTheme.colorScheme.onPrimary)
                    Text(available.cop(), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                    if (cardDebt < 0) {
                        Text("Deuda en tarjetas: ${(-cardDebt).cop()}", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat("Ingresos", income.cop(), Fin.income, Modifier.weight(1f))
                MiniStat("Gastos", expense.cop(), Fin.expense, Modifier.weight(1f))
                MiniStat("Ahorro", saved.cop(), Fin.savings, Modifier.weight(1f))
            }
        }
        item {
            SectionCard {
                Text("Presupuesto del mes", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                if (budgetAmount == null) {
                    Text("Aún no tienes un presupuesto mensual.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onSeeBudgets) { Text("Crear presupuesto") }
                } else {
                    val pct = co.finanzaspro.domain.Finance.percent(budgetSpent, budgetAmount)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Disponible")
                        Text((budgetAmount - budgetSpent).cop(), fontWeight = FontWeight.Bold)
                    }
                    Text("Gastado ${budgetSpent.cop()} de ${budgetAmount.cop()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    BudgetBar(pct)
                }
            }
        }
        item {
            SectionCard {
                Text("Gastos por categoría", fontWeight = FontWeight.SemiBold)
                if (byCat.isEmpty()) {
                    EmptyState("Sin gastos registrados este mes.")
                } else {
                    val slices = byCat.mapIndexed { i, c -> ChartColors[i % ChartColors.size] to c.total }
                    val total = byCat.sumOf { it.total }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        val sel = selected?.takeIf { it in byCat.indices }
                        DonutChart(
                            slices, sel,
                            centerLabel = sel?.let { catMap[byCat[it].categoryId]?.name ?: "Sin categoría" } ?: "Total",
                            centerValue = (sel?.let { byCat[it].total } ?: total).cop(),
                        )
                    }
                    byCat.take(6).forEachIndexed { i, c ->
                        LegendRow(
                            ChartColors[i % ChartColors.size],
                            (catMap[c.categoryId]?.icon ?: "📦") + " " + (catMap[c.categoryId]?.name ?: "Sin categoría"),
                            c.total.cop(), co.finanzaspro.domain.Finance.percent(c.total, total), selected == i,
                        ) { selected = if (selected == i) null else i }
                    }
                }
            }
        }
        item {
            Text("Movimientos recientes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        if (recent.isEmpty()) {
            item { EmptyState("Aún no hay movimientos.\nToca + para registrar el primero.") }
        } else {
            items(recent, key = { it.id }) { t ->
                TxRow(t, catMap, accounts.associateBy { it.id }, onClick = { onEdit(t.id) }, onDelete = null)
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
fun MiniStat(label: String, value: String, color: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, color = color, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
        }
    }
}

// ====================== MOVIMIENTOS ======================

fun txTitle(t: TransactionEntity, cats: Map<Long, CategoryEntity>): String = when {
    t.description.isNotBlank() -> t.description
    t.type == TxType.TRANSFER -> "Transferencia"
    t.type == TxType.GOAL_CONTRIBUTION -> if (t.amount < 0) "Retiro de meta" else "Aporte a meta"
    else -> t.categoryId?.let { cats[it]?.name } ?: "Sin categoría"
}

@Composable
fun TxRow(
    t: TransactionEntity,
    cats: Map<Long, CategoryEntity>,
    accs: Map<Long, AccountEntity>,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val icon = when (t.type) {
        TxType.TRANSFER -> "🔁"
        TxType.GOAL_CONTRIBUTION -> "🎯"
        else -> t.categoryId?.let { cats[it]?.icon } ?: "📦"
    }
    val sign = when {
        t.type.isIncome() -> "+"
        t.type == TxType.EXPENSE -> "−"
        t.type == TxType.GOAL_CONTRIBUTION -> if (t.amount >= 0) "−" else "+"
        else -> ""
    }
    val color = when {
        t.type.isIncome() -> Fin.income
        t.type == TxType.EXPENSE -> Fin.expense
        t.type == TxType.GOAL_CONTRIBUTION -> Fin.savings
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val date = LocalDate.ofEpochDay(t.date)
    val account = accs[t.accountId]?.name ?: ""
    val sub = buildString {
        append("${date.dayOfMonth} ${Periods.monthName(date.monthValue).take(3)}")
        if (account.isNotEmpty()) append(" · $account")
        if (t.type == TxType.TRANSFER) t.toAccountId?.let { append(" → ${accs[it]?.name ?: ""}") }
        append(if (t.scope == Scope.FAMILY) " · Familiar" else " · Personal")
        if (t.member.isNotBlank()) append(" (${t.member})")
        if (t.frequency != Frequency.ONCE) append(" · 🔁 ${Periods.frequencyName(t.frequency)}")
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(txTitle(t, cats), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            Text(sign + abs(t.amount).cop(), color = color, fontWeight = FontWeight.Bold)
            if (onDelete != null) {
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Eliminar movimiento") }
            }
        }
    }
}

@Composable
fun TransactionsScreen(vm: AppViewModel, snackbar: SnackbarHostState, onEdit: (Long) -> Unit) {
    val month by vm.month.collectAsState()
    val list by vm.monthTransactions.collectAsState()
    val cats by vm.categories.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf<String?>(null) } // null = todos
    var scopeFilter by remember { mutableStateOf<Scope?>(null) }
    val catMap = cats.associateBy { it.id }
    val accMap = accounts.associateBy { it.id }

    val shown = list.filter { t ->
        val okType = when (filter) {
            null -> true
            "G" -> t.type == TxType.EXPENSE
            "I" -> t.type.isIncome()
            "T" -> t.type == TxType.TRANSFER
            else -> t.type == TxType.GOAL_CONTRIBUTION
        }
        val okScope = scopeFilter == null || t.scope == scopeFilter
        val q = query.trim()
        val okQuery = q.isEmpty() || txTitle(t, catMap).contains(q, true) || t.member.contains(q, true) ||
            (t.categoryId?.let { catMap[it]?.name }?.contains(q, true) == true)
        okType && okScope && okQuery
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Movimientos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            MonthSelector(month) { vm.shiftMonth(it) }
            OutlinedTextField(
                value = query, onValueChange = { query = it }, label = { Text("Buscar") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(null to "Todos", "G" to "Gastos", "I" to "Ingresos", "T" to "Transfer.", "M" to "Metas").forEach { (k, label) ->
                    FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(label) })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = scopeFilter == null, onClick = { scopeFilter = null }, label = { Text("Todo") })
                FilterChip(selected = scopeFilter == Scope.PERSONAL, onClick = { scopeFilter = Scope.PERSONAL }, label = { Text("Personal") })
                FilterChip(selected = scopeFilter == Scope.FAMILY, onClick = { scopeFilter = Scope.FAMILY }, label = { Text("Familiar") })
            }
        }
        if (shown.isEmpty()) {
            item { EmptyState(if (list.isEmpty()) "No hay movimientos en este mes.\nToca + para registrar uno." else "Ningún movimiento coincide con el filtro.") }
        } else {
            items(shown, key = { it.id }) { t ->
                TxRow(t, catMap, accMap, onClick = { onEdit(t.id) }, onDelete = {
                    vm.deleteTx(t)
                    scope.launch {
                        val r = snackbar.showSnackbar("Movimiento eliminado", actionLabel = "Deshacer", duration = SnackbarDuration.Short)
                        if (r == SnackbarResult.ActionPerformed) vm.restoreTx(t)
                    }
                })
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

// ====================== FORMULARIO DE MOVIMIENTO ======================

private val typeOptions = listOf(
    TxType.EXPENSE to "Gasto",
    TxType.INCOME_FIXED to "Ingreso fijo",
    TxType.INCOME_VARIABLE to "Ingreso variable",
    TxType.TRANSFER to "Transferencia",
    TxType.GOAL_CONTRIBUTION to "Aporte a meta",
)

@Composable
fun TxFormScreen(vm: AppViewModel, id: Long, onBack: () -> Unit) {
    val cats by vm.categories.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val goals by vm.goals.collectAsState()
    val activeAccounts = accounts.filter { !it.archived }

    var type by remember { mutableStateOf(TxType.EXPENSE) }
    var digits by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var desc by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(Scope.PERSONAL) }
    var member by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf<Long?>(null) }
    var toAccountId by remember { mutableStateOf<Long?>(null) }
    var goalId by remember { mutableStateOf<Long?>(null) }
    var frequency by remember { mutableStateOf(Frequency.ONCE) }
    var loaded by remember { mutableStateOf<TransactionEntity?>(null) }
    var showErrors by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        if (id != 0L) {
            vm.getTx(id)?.let { t ->
                loaded = t
                type = t.type
                digits = abs(t.amount).toString()
                date = LocalDate.ofEpochDay(t.date)
                categoryId = t.categoryId
                desc = t.description
                scope = t.scope
                member = t.member
                accountId = t.accountId
                toAccountId = t.toAccountId
                goalId = t.goalId
                frequency = t.frequency
            }
        }
    }
    LaunchedEffect(activeAccounts.size) {
        if (accountId == null && activeAccounts.isNotEmpty()) accountId = activeAccounts.first().id
    }

    val amount = Money.parse(digits)
    val kindCats = cats.filter { it.kind == if (type == TxType.EXPENSE) CategoryKind.EXPENSE else CategoryKind.INCOME }
    val error = when {
        amount <= 0 -> "Escribe un valor mayor a cero."
        accountId == null -> "Elige una cuenta."
        type == TxType.TRANSFER && (toAccountId == null || toAccountId == accountId) -> "Elige una cuenta de destino distinta."
        type == TxType.GOAL_CONTRIBUTION && goalId == null -> "Elige una meta."
        else -> null
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(if (id == 0L) "Nuevo movimiento" else "Editar movimiento", onBack)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            typeOptions.forEach { (k, label) ->
                FilterChip(selected = type == k, onClick = { type = k; categoryId = null }, label = { Text(label) })
            }
        }
        CopField("Valor", digits, { digits = it }, error = showErrors && amount <= 0)
        DateField("Fecha", date) { date = it }

        if (type == TxType.EXPENSE || type.isIncome()) {
            Picker("Categoría", kindCats, kindCats.firstOrNull { it.id == categoryId }, { it.icon + " " + it.name }) { categoryId = it.id }
        }
        if (type == TxType.GOAL_CONTRIBUTION) {
            Picker("Meta", goals, goals.firstOrNull { it.id == goalId }, { it.name }) { goalId = it.id }
        }
        Picker(
            if (type == TxType.TRANSFER) "Cuenta de origen" else if (type.isIncome()) "Cuenta de destino" else "Cuenta",
            activeAccounts, activeAccounts.firstOrNull { it.id == accountId }, { it.name },
        ) { accountId = it.id }
        if (type == TxType.TRANSFER) {
            Picker("Cuenta de destino", activeAccounts, activeAccounts.firstOrNull { it.id == toAccountId }, { it.name }) { toAccountId = it.id }
        }
        OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Descripción (opcional)") }, modifier = Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ámbito:")
            FilterChip(selected = scope == Scope.PERSONAL, onClick = { scope = Scope.PERSONAL }, label = { Text("Personal") })
            FilterChip(selected = scope == Scope.FAMILY, onClick = { scope = Scope.FAMILY }, label = { Text("Familiar") })
        }
        if (scope == Scope.FAMILY) {
            OutlinedTextField(value = member, onValueChange = { member = it }, label = { Text("Miembro (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        if (id == 0L) {
            Picker("Frecuencia", Frequency.values().toList(), frequency, { Periods.frequencyName(it) }) { frequency = it }
            if (frequency != Frequency.ONCE) {
                Text("Se registrará automáticamente en cada periodo. Puedes detenerlo en Más → Movimientos recurrentes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showErrors && error != null) Text(error, color = Fin.expense)

        PrimaryButton("Guardar") {
            if (error != null) {
                showErrors = true
            } else {
                val base = loaded
                val signed = if (type == TxType.GOAL_CONTRIBUTION && base != null && base.amount < 0) -amount else amount
                vm.saveTx(
                    TransactionEntity(
                        id = base?.id ?: 0, type = type, amount = signed, date = date.toEpochDay(),
                        categoryId = if (type == TxType.EXPENSE || type.isIncome()) categoryId else null,
                        description = desc.trim(), scope = scope, member = if (scope == Scope.FAMILY) member.trim() else "",
                        accountId = accountId!!, toAccountId = if (type == TxType.TRANSFER) toAccountId else null,
                        goalId = if (type == TxType.GOAL_CONTRIBUTION) goalId else null, frequency = frequency,
                    )
                )
                onBack()
            }
        }
        if (id != 0L) {
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
        }
        Spacer(Modifier.height(24.dp))
    }
}
