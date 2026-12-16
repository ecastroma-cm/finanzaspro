package co.finanzaspro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.finanzaspro.domain.Money
import co.finanzaspro.domain.Periods
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.YearMonth

/** Cuando es true, los valores se muestran como "$ ••••" (modo privacidad). */
val LocalHideAmounts = compositionLocalOf { false }

@Composable
fun Long.cop(): String = if (LocalHideAmounts.current) "\$ ••••" else Money.format(this)

val ChartColors = listOf(
    Color(0xFF087F5B), Color(0xFF1C7ED6), Color(0xFFF59F00), Color(0xFFE03131), Color(0xFF7048E8),
    Color(0xFF0CA678), Color(0xFFD6336C), Color(0xFF495057), Color(0xFF1098AD), Color(0xFFF76707),
)

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            TextButton(onClick = onBack) { Text("←  Atrás") }
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
fun EmptyState(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun MonthSelector(month: YearMonth, onShift: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onShift(-1) }) { Text("‹", fontSize = 24.sp) }
        Text("${Periods.monthName(month.monthValue)} ${month.year}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = { onShift(1) }) { Text("›", fontSize = 24.sp) }
    }
}

/** Barra de progreso con color y texto según el umbral (no depende solo del color). */
@Composable
fun BudgetBar(pct: Int) {
    val color = when {
        pct >= 100 -> Fin.expense
        pct >= 85 -> Color(0xFFE8590C)
        pct >= 70 -> Fin.alert
        else -> MaterialTheme.colorScheme.primary
    }
    val note = when {
        pct >= 100 -> "⛔ Superado"
        pct >= 85 -> "⚠️ Crítico"
        pct >= 70 -> "⚠️ Atención"
        else -> "✅ En control"
    }
    Column {
        LinearProgressIndicator(
            progress = { (pct / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(10.dp),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$pct %", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(note, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun <T> Picker(
    label: String,
    items: List<T>,
    selected: T?,
    text: (T) -> String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${selected?.let(text) ?: "Seleccionar"}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { item ->
                DropdownMenuItem(text = { Text(text(item)) }, onClick = { onSelect(item); open = false })
            }
        }
    }
}

/** Formatea miles con punto mientras se escribe (1250000 → 1.250.000). El estado guarda solo dígitos. */
class CopVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val n = digits.length
        val sb = StringBuilder()
        for (i in 0 until n) {
            sb.append(digits[i])
            val rem = n - 1 - i
            if (rem > 0 && rem % 3 == 0) sb.append('.')
        }
        val formatted = sb.toString()
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                var dots = 0
                for (i in 0 until (offset - 1).coerceAtLeast(0)) {
                    val rem = n - 1 - i
                    if (rem > 0 && rem % 3 == 0) dots++
                }
                return (offset + dots).coerceAtMost(formatted.length)
            }

            override fun transformedToOriginal(offset: Int): Int =
                formatted.take(offset).count { it != '.' }.coerceAtMost(n)
        }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}

@Composable
fun CopField(label: String, digits: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), error: Boolean = false) {
    OutlinedTextField(
        value = digits,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(13)) },
        label = { Text(label) },
        prefix = { Text("\$ ") },
        singleLine = true,
        isError = error,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = CopVisualTransformation(),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, date: LocalDate, onChange: (LocalDate) -> Unit) {
    var show by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }, modifier = Modifier.fillMaxWidth()) {
        Text("$label: ${date.dayOfMonth} ${Periods.monthName(date.monthValue)} ${date.year}")
    }
    if (show) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    show = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text("Cancelar") } },
        ) { DatePicker(state = state) }
    }
}

/** Dona interactiva: al tocar un elemento de la leyenda se resalta y se muestra su valor en el centro. */
@Composable
fun DonutChart(slices: List<Pair<Color, Long>>, selected: Int?, centerLabel: String, centerValue: String, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.size(190.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val total = slices.sumOf { it.second }.toFloat()
            val stroke = size.minDimension * 0.16f
            val inset = stroke
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            if (total <= 0f) {
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            } else {
                var start = -90f
                slices.forEachIndexed { i, (c, v) ->
                    val sweep = v / total * 360f
                    drawArc(
                        color = c, startAngle = start, sweepAngle = (sweep - 1.5f).coerceAtLeast(0.5f), useCenter = false,
                        topLeft = topLeft, size = arcSize,
                        style = Stroke(width = if (selected == i) stroke * 1.35f else stroke),
                        alpha = if (selected == null || selected == i) 1f else 0.35f,
                    )
                    start += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(36.dp)) {
            Text(centerLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(centerValue, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
fun LegendRow(color: Color, name: String, value: String, pct: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        Text("$pct %", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

/** Barras agrupadas de ingresos y gastos por etiqueta. Al tocar un grupo se muestran sus valores. */
@Composable
fun BarPairChart(labels: List<String>, incomes: List<Long>, expenses: List<Long>) {
    var sel by remember { mutableStateOf<Int?>(null) }
    val incomeColor = Fin.income
    val expenseColor = Fin.expense
    val maxV = (incomes + expenses).maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(140.dp).pointerInput(labels.size) {
                detectTapGestures { pos ->
                    val w = size.width / labels.size.coerceAtLeast(1)
                    sel = (pos.x / w).toInt().coerceIn(0, labels.size - 1)
                }
            }
        ) {
            val groupW = size.width / labels.size
            labels.indices.forEach { i ->
                val barW = groupW * 0.3f
                val x0 = i * groupW + groupW * 0.15f
                val hi = size.height * (incomes[i].toFloat() / maxV)
                val he = size.height * (expenses[i].toFloat() / maxV)
                val dim = if (sel == null || sel == i) 1f else 0.4f
                drawRect(incomeColor, Offset(x0, size.height - hi), Size(barW, hi), alpha = dim, style = Fill)
                drawRect(expenseColor, Offset(x0 + barW + 2f, size.height - he), Size(barW, he), alpha = dim, style = Fill)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) }
        }
        sel?.let { i ->
            Text(
                "${labels[i]}: ingresos ${incomes[i].cop()} · gastos ${expenses[i].cop()}",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp),
            )
        } ?: Text("Toca una barra para ver los valores", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    Button(onClick = onClick, modifier = modifier.height(52.dp), shape = RoundedCornerShape(14.dp)) { Text(text) }
}
