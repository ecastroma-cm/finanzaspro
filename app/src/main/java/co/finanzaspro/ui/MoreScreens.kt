package co.finanzaspro.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.finanzaspro.AppViewModel
import co.finanzaspro.data.AccountEntity
import co.finanzaspro.data.AccountType
import co.finanzaspro.data.BackupManager
import co.finanzaspro.data.CategoryEntity
import co.finanzaspro.data.CategoryKind
import co.finanzaspro.data.SettingsStore
import co.finanzaspro.domain.Money
import co.finanzaspro.domain.Periods
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

// ====================== MÁS ======================

@Composable
fun MoreScreen(onNavigate: (String) -> Unit) {
    val entries = listOf(
        Triple("reports", "📊", "Reportes y gráficos"),
        Triple("assistant", "🧠", "Asistente financiero"),
        Triple("accounts", "🏦", "Cuentas"),
        Triple("categories", "🏷️", "Categorías"),
        Triple("recurring", "🔁", "Movimientos recurrentes"),
        Triple("security", "🔒", "Seguridad y privacidad"),
        Triple("backup", "💾", "Copias de seguridad"),
    )
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Más", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        items(entries, key = { it.first }) { (route, icon, title) ->
            SectionCard(Modifier.clickable { onNavigate(route) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(icon, fontSize = 24.sp)
                    Text(title, modifier = Modifier.padding(start = 14.dp), fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            Text("FinanzasPro 1.0 · Tus datos viven solo en este teléfono.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

// ====================== CUENTAS ======================

private fun accountTypeName(t: AccountType) = when (t) {
    AccountType.CASH -> "Efectivo"
    AccountType.BANK -> "Banco"
    AccountType.WALLET -> "Billetera digital"
    AccountType.CREDIT -> "Tarjeta de crédito"
}

@Composable
fun AccountsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val accounts by vm.accounts.collectAsState()
    val balances by vm.balances.collectAsState()
    var editing by remember { mutableStateOf<AccountEntity?>(null) }
    var creating by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { ScreenHeader("Cuentas", onBack) }
        item { PrimaryButton("Nueva cuenta") { creating = true } }
        items(accounts, key = { it.id }) { a ->
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(a.name + if (a.archived) " (archivada)" else "", fontWeight = FontWeight.SemiBold)
                        Text(accountTypeName(a.type), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val b = balances[a.id] ?: a.initialBalance
                    Text(b.cop(), fontWeight = FontWeight.Bold, color = if (b < 0) Fin.expense else MaterialTheme.colorScheme.onSurface)
                }
                Row {
                    TextButton(onClick = { editing = a }) { Text("Editar") }
                    TextButton(onClick = { vm.saveAccount(a.copy(archived = !a.archived)) }) { Text(if (a.archived) "Restaurar" else "Archivar") }
                }
            }
        }
    }
    if (creating || editing != null) {
        AccountDialog(editing, onDismiss = { creating = false; editing = null }) { vm.saveAccount(it); creating = false; editing = null }
    }
}

@Composable
private fun AccountDialog(initial: AccountEntity?, onDismiss: () -> Unit, onSave: (AccountEntity) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: AccountType.BANK) }
    // Para tarjetas de crédito el usuario escribe la deuda inicial como valor positivo.
    var digits by remember { mutableStateOf(initial?.initialBalance?.let { kotlin.math.abs(it).toString() } ?: "") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nueva cuenta" else "Editar cuenta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true, isError = error && name.isBlank())
                Picker("Tipo", AccountType.values().toList(), type, { accountTypeName(it) }) { type = it }
                CopField(if (type == AccountType.CREDIT) "Deuda inicial" else "Saldo inicial", digits, { digits = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) error = true else {
                    val v = Money.parse(digits)
                    onSave(
                        AccountEntity(
                            id = initial?.id ?: 0, name = name.trim(), type = type,
                            initialBalance = if (type == AccountType.CREDIT) -v else v,
                            scope = initial?.scope ?: co.finanzaspro.data.Scope.PERSONAL, archived = initial?.archived ?: false,
                        )
                    )
                }
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ====================== CATEGORÍAS ======================

@Composable
fun CategoriesScreen(vm: AppViewModel, onBack: () -> Unit) {
    val cats by vm.categories.collectAsState()
    var creating by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ScreenHeader("Categorías", onBack) }
        item { PrimaryButton("Nueva categoría") { creating = true } }
        listOf(CategoryKind.EXPENSE to "Gastos", CategoryKind.INCOME to "Ingresos").forEach { (kind, title) ->
            item { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
            items(cats.filter { it.kind == kind }, key = { it.id }) { c ->
                SectionCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${c.icon}  ${c.name}")
                        TextButton(onClick = { vm.deleteCategory(c) }) { Text("Eliminar") }
                    }
                }
            }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        var icon by remember { mutableStateOf("🏷️") }
        var kind by remember { mutableStateOf(CategoryKind.EXPENSE) }
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text("Nueva categoría") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true)
                    OutlinedTextField(value = icon, onValueChange = { icon = it.take(4) }, label = { Text("Emoji") }, singleLine = true)
                    Picker("Tipo", listOf(CategoryKind.EXPENSE, CategoryKind.INCOME), kind, { if (it == CategoryKind.EXPENSE) "Gasto" else "Ingreso" }) { kind = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank()) {
                        vm.saveCategory(CategoryEntity(name = name.trim(), icon = icon.ifBlank { "🏷️" }, kind = kind))
                        creating = false
                    }
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancelar") } },
        )
    }
}

// ====================== RECURRENTES ======================

@Composable
fun RecurringScreen(vm: AppViewModel, onBack: () -> Unit) {
    val rules by vm.rules.collectAsState()
    val cats by vm.categories.collectAsState()
    val catMap = cats.associateBy { it.id }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ScreenHeader("Movimientos recurrentes", onBack) }
        if (rules.isEmpty()) item { EmptyState("No tienes movimientos recurrentes.\nAl registrar un movimiento, elige una frecuencia distinta de \"Único\".") }
        items(rules, key = { it.id }) { r ->
            SectionCard {
                val title = r.description.ifBlank { r.categoryId?.let { catMap[it]?.name } ?: "Movimiento" }
                Text(title, fontWeight = FontWeight.SemiBold)
                Text("${Periods.frequencyName(r.frequency)} · ${r.amount.cop()}", style = MaterialTheme.typography.bodySmall)
                val next = LocalDate.ofEpochDay(r.nextDate)
                Text("Próximo: ${next.dayOfMonth} ${Periods.monthName(next.monthValue)} ${next.year}", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { vm.deleteRule(r) }) { Text("Detener recurrencia") }
            }
        }
    }
}

// ====================== SEGURIDAD ======================

@Composable
fun SecurityScreen(settings: SettingsStore, biometricAvailable: Boolean, onBack: () -> Unit) {
    var pinDialog by remember { mutableStateOf(false) }
    var removeDialog by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Seguridad y privacidad", onBack)
        SectionCard {
            Text("PIN de acceso", fontWeight = FontWeight.Bold)
            Text(if (settings.pinEnabled) "Activado" else "Desactivado", style = MaterialTheme.typography.bodySmall)
            Row {
                TextButton(onClick = { pinDialog = true }) { Text(if (settings.pinEnabled) "Cambiar PIN" else "Crear PIN") }
                if (settings.pinEnabled) TextButton(onClick = { removeDialog = true }) { Text("Quitar PIN") }
            }
        }
        if (settings.pinEnabled) {
            SectionCard {
                SwitchRow("Desbloquear con huella o rostro", settings.biometricOn && biometricAvailable, enabled = biometricAvailable) { settings.setBiometric(it) }
                if (!biometricAvailable) Text("Este teléfono no tiene biometría configurada.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Picker("Bloquear tras", listOf(0, 30, 60, 300), settings.lockTimeoutSec, { if (it == 0) "Inmediato" else if (it < 60) "$it segundos" else "${it / 60} min" }) { settings.setLockTimeout(it) }
            }
        }
        SectionCard {
            SwitchRow("Ocultar valores en pantalla", settings.hideAmounts) { settings.setHide(it) }
            SwitchRow("Bloquear capturas de pantalla", settings.screenshotsBlocked) { settings.setBlockScreenshots(it) }
        }
        Text("FinanzasPro no solicita permiso de internet: tus datos nunca salen del teléfono salvo que tú exportes una copia.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (pinDialog) {
        var a by remember { mutableStateOf("") }
        var b by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { pinDialog = false },
            title = { Text("PIN de 4 a 6 dígitos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(a, { a = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    OutlinedTextField(b, { b = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("Repite el PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    err?.let { Text(it, color = Fin.expense) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        a.length < 4 -> err = "Mínimo 4 dígitos."
                        a != b -> err = "Los PIN no coinciden."
                        else -> { settings.setPin(a); pinDialog = false }
                    }
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { pinDialog = false }) { Text("Cancelar") } },
        )
    }
    if (removeDialog) {
        AlertDialog(
            onDismissRequest = { removeDialog = false },
            title = { Text("¿Quitar el PIN?") },
            text = { Text("La app se abrirá sin pedir PIN ni biometría.") },
            confirmButton = { TextButton(onClick = { settings.clearPin(); removeDialog = false }) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { removeDialog = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

// ====================== COPIAS DE SEGURIDAD ======================

private suspend fun writeText(ctx: Context, uri: Uri, text: String) = withContext(Dispatchers.IO) {
    ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
}

private suspend fun readText(ctx: Context, uri: Uri): String = withContext(Dispatchers.IO) {
    ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
}

@Composable
fun BackupScreen(vm: AppViewModel, onBack: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<BackupManager.Parsed?>(null) }

    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try { writeText(ctx, uri, vm.exportJson()); status = "Copia guardada correctamente." } catch (e: Exception) { status = "No se pudo guardar: ${e.message}" }
        }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            try { writeText(ctx, uri, vm.exportCsv()); status = "CSV guardado correctamente." } catch (e: Exception) { status = "No se pudo guardar: ${e.message}" }
        }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try { pending = vm.parseBackup(readText(ctx, uri)) } catch (e: Exception) { status = e.message ?: "Archivo no válido." }
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("Copias de seguridad", onBack)
        SectionCard {
            Text("Exportar", fontWeight = FontWeight.Bold)
            Text("Guarda toda tu información en un archivo para restaurarla en otro teléfono o por seguridad.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Guardar copia completa (JSON)") { exportJson.launch("finanzaspro-copia-${LocalDate.now()}.json") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { exportCsv.launch("finanzaspro-movimientos-${LocalDate.now()}.csv") }, modifier = Modifier.fillMaxWidth()) { Text("Exportar movimientos (CSV)") }
        }
        SectionCard {
            Text("Restaurar", fontWeight = FontWeight.Bold)
            Text("Reemplaza los datos actuales por los de una copia. Verás un resumen antes de confirmar.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { importJson.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text("Elegir archivo de copia") }
        }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
        Text("Guarda las copias en un lugar seguro: el archivo no está cifrado.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    pending?.let { p ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Restaurar copia") },
            text = {
                Text(
                    "Copia del ${p.exportedAt.take(10)}:\n• ${p.transactions.size} movimientos\n• ${p.accounts.size} cuentas\n• ${p.categories.size} categorías\n• ${p.budgets.size} presupuestos\n• ${p.goals.size} metas\n\nSe reemplazarán TODOS los datos actuales. Esta acción no se puede deshacer.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        try { vm.restoreBackup(p); status = "Copia restaurada correctamente." } catch (e: Exception) { status = "No se pudo restaurar: ${e.message}" }
                        pending = null
                    }
                }) { Text("Reemplazar datos") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancelar") } },
        )
    }
}

// ====================== BLOQUEO Y BIENVENIDA ======================

@Composable
fun LockScreen(settings: SettingsStore, biometricAvailable: Boolean, onBiometric: () -> Unit, onUnlock: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val len = settings.pinLength

    LaunchedEffect(Unit) { if (settings.biometricOn && biometricAvailable) onBiometric() }

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("🔒", fontSize = 44.sp)
        Text("FinanzasPro", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("Ingresa tu PIN", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(len) { i ->
                Box(
                    Modifier.size(16.dp).background(
                        if (i < pin.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, CircleShape,
                    )
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(if (wrong) "PIN incorrecto" else " ", color = Fin.expense)
        Spacer(Modifier.height(12.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(if (biometricAvailable && settings.biometricOn) "👆" else "", "0", "⌫"))
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { key ->
                    if (key.isEmpty()) {
                        Spacer(Modifier.size(72.dp))
                    } else {
                        TextButton(
                            onClick = {
                                wrong = false
                                when (key) {
                                    "⌫" -> pin = pin.dropLast(1)
                                    "👆" -> onBiometric()
                                    else -> if (pin.length < len) {
                                        pin += key
                                        if (pin.length == len) {
                                            if (settings.verifyPin(pin)) onUnlock() else { wrong = true; pin = "" }
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.size(72.dp),
                        ) { Text(key, fontSize = 26.sp) }
                    }
                }
            }
        }
    }
}

@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("💚", fontSize = 56.sp)
        Text("Bienvenido a FinanzasPro", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(
            "Controla tus ingresos y gastos, fija presupuestos y cumple tus metas de ahorro en pesos colombianos.\n\n" +
                "• Tus datos se guardan solo en este teléfono.\n" +
                "• Ya creamos cuentas y categorías típicas de Colombia; puedes cambiarlas cuando quieras.\n" +
                "• Recomendamos activar un PIN en Más → Seguridad.\n" +
                "• Te avisaremos al llegar al 70 %, 85 % y 100 % de tus presupuestos (te pediremos permiso para notificaciones).",
            textAlign = TextAlign.Start,
        )
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Comenzar", onClick = onStart)
    }
}
