package co.finanzaspro.data

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/** Exporta/importa toda la información en JSON versionado, y exporta movimientos en CSV. */
class BackupManager(private val db: AppDatabase) {

    data class Parsed(
        val exportedAt: String,
        val accounts: List<AccountEntity>,
        val categories: List<CategoryEntity>,
        val transactions: List<TransactionEntity>,
        val budgets: List<BudgetEntity>,
        val goals: List<GoalEntity>,
        val rules: List<RecurringRuleEntity>,
    )

    suspend fun exportJson(): String {
        val root = JSONObject()
        root.put("app", "FinanzasPro")
        root.put("schemaVersion", SCHEMA)
        root.put("exportedAt", LocalDateTime.now().toString())
        root.put("accounts", JSONArray().also { arr ->
            db.accountDao().all().forEach {
                arr.put(JSONObject().put("id", it.id).put("name", it.name).put("type", it.type.name)
                    .put("initialBalance", it.initialBalance).put("scope", it.scope.name).put("archived", it.archived))
            }
        })
        root.put("categories", JSONArray().also { arr ->
            db.categoryDao().all().forEach {
                arr.put(JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("kind", it.kind.name))
            }
        })
        root.put("transactions", JSONArray().also { arr ->
            db.transactionDao().all().forEach {
                arr.put(JSONObject().put("id", it.id).put("type", it.type.name).put("amount", it.amount)
                    .put("date", it.date).put("categoryId", it.categoryId ?: JSONObject.NULL)
                    .put("description", it.description).put("scope", it.scope.name).put("member", it.member)
                    .put("accountId", it.accountId).put("toAccountId", it.toAccountId ?: JSONObject.NULL)
                    .put("goalId", it.goalId ?: JSONObject.NULL).put("frequency", it.frequency.name))
            }
        })
        root.put("budgets", JSONArray().also { arr ->
            db.budgetDao().all().forEach {
                arr.put(JSONObject().put("id", it.id).put("period", it.period.name)
                    .put("categoryId", it.categoryId ?: JSONObject.NULL).put("amount", it.amount))
            }
        })
        root.put("goals", JSONArray().also { arr ->
            db.goalDao().all().forEach {
                arr.put(JSONObject().put("id", it.id).put("name", it.name).put("target", it.target)
                    .put("initial", it.initial).put("deadline", it.deadline).put("monthly", it.monthly).put("paused", it.paused))
            }
        })
        root.put("rules", JSONArray().also { arr ->
            db.ruleDao().all().forEach {
                arr.put(JSONObject().put("id", it.id).put("type", it.type.name).put("amount", it.amount)
                    .put("categoryId", it.categoryId ?: JSONObject.NULL).put("description", it.description)
                    .put("scope", it.scope.name).put("member", it.member).put("accountId", it.accountId)
                    .put("toAccountId", it.toAccountId ?: JSONObject.NULL).put("goalId", it.goalId ?: JSONObject.NULL)
                    .put("frequency", it.frequency.name).put("nextDate", it.nextDate).put("anchorDay", it.anchorDay))
            }
        })
        return root.toString(2)
    }

    private fun JSONObject.longOrNull(k: String): Long? = if (isNull(k)) null else getLong(k)

    private fun <T> JSONArray.mapObjects(f: (JSONObject) -> T): List<T> =
        (0 until length()).map { f(getJSONObject(it)) }

    /** Valida y lee el archivo sin tocar la base de datos. Lanza IllegalArgumentException si no es válido. */
    fun parse(text: String): Parsed {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw IllegalArgumentException("El archivo no es una copia válida de FinanzasPro.")
        }
        if (root.optString("app") != "FinanzasPro") throw IllegalArgumentException("El archivo no pertenece a FinanzasPro.")
        if (root.optInt("schemaVersion", 0) !in 1..SCHEMA) throw IllegalArgumentException("Versión de copia no compatible.")
        try {
            return Parsed(
                exportedAt = root.optString("exportedAt"),
                accounts = root.getJSONArray("accounts").mapObjects {
                    AccountEntity(it.getLong("id"), it.getString("name"), AccountType.valueOf(it.getString("type")),
                        it.getLong("initialBalance"), Scope.valueOf(it.getString("scope")), it.getBoolean("archived"))
                },
                categories = root.getJSONArray("categories").mapObjects {
                    CategoryEntity(it.getLong("id"), it.getString("name"), it.getString("icon"), CategoryKind.valueOf(it.getString("kind")))
                },
                transactions = root.getJSONArray("transactions").mapObjects {
                    TransactionEntity(
                        it.getLong("id"), TxType.valueOf(it.getString("type")), it.getLong("amount"), it.getLong("date"),
                        it.longOrNull("categoryId"), it.getString("description"), Scope.valueOf(it.getString("scope")),
                        it.getString("member"), it.getLong("accountId"), it.longOrNull("toAccountId"),
                        it.longOrNull("goalId"), Frequency.valueOf(it.getString("frequency")),
                    )
                },
                budgets = root.getJSONArray("budgets").mapObjects {
                    BudgetEntity(it.getLong("id"), BudgetPeriod.valueOf(it.getString("period")), it.longOrNull("categoryId"), it.getLong("amount"))
                },
                goals = root.getJSONArray("goals").mapObjects {
                    GoalEntity(it.getLong("id"), it.getString("name"), it.getLong("target"), it.getLong("initial"),
                        it.getLong("deadline"), it.getLong("monthly"), it.getBoolean("paused"))
                },
                rules = root.getJSONArray("rules").mapObjects {
                    RecurringRuleEntity(
                        it.getLong("id"), TxType.valueOf(it.getString("type")), it.getLong("amount"), it.longOrNull("categoryId"),
                        it.getString("description"), Scope.valueOf(it.getString("scope")), it.getString("member"),
                        it.getLong("accountId"), it.longOrNull("toAccountId"), it.longOrNull("goalId"),
                        Frequency.valueOf(it.getString("frequency")), it.getLong("nextDate"), it.getInt("anchorDay"),
                    )
                },
            )
        } catch (e: Exception) {
            throw IllegalArgumentException("La copia está dañada o incompleta: ${e.message}")
        }
    }

    /** Reemplaza todos los datos por los de la copia, en una sola transacción (si algo falla, no cambia nada). */
    suspend fun restore(p: Parsed) {
        db.withTransaction {
            db.alertDao().deleteAll()
            db.ruleDao().deleteAll()
            db.transactionDao().deleteAll()
            db.budgetDao().deleteAll()
            db.goalDao().deleteAll()
            db.categoryDao().deleteAll()
            db.accountDao().deleteAll()
            db.accountDao().insertAll(p.accounts)
            db.categoryDao().insertAll(p.categories)
            db.goalDao().insertAll(p.goals)
            db.budgetDao().insertAll(p.budgets)
            db.transactionDao().insertAll(p.transactions)
            db.ruleDao().insertAll(p.rules)
        }
    }

    suspend fun exportCsv(): String {
        val cats = db.categoryDao().all().associateBy { it.id }
        val accs = db.accountDao().all().associateBy { it.id }
        val goals = db.goalDao().all().associateBy { it.id }
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("Fecha,Tipo,Valor,Categoria,Descripcion,Ambito,Miembro,Cuenta,Cuenta destino,Meta,Frecuencia\n")
        db.transactionDao().all().forEach { t ->
            sb.append(LocalDate.ofEpochDay(t.date)).append(',')
                .append(t.type.name).append(',')
                .append(t.amount).append(',')
                .append(q(t.categoryId?.let { cats[it]?.name } ?: "")).append(',')
                .append(q(t.description)).append(',')
                .append(t.scope.name).append(',')
                .append(q(t.member)).append(',')
                .append(q(accs[t.accountId]?.name ?: "")).append(',')
                .append(q(t.toAccountId?.let { accs[it]?.name } ?: "")).append(',')
                .append(q(t.goalId?.let { goals[it]?.name } ?: "")).append(',')
                .append(t.frequency.name).append('\n')
        }
        return sb.toString()
    }

    companion object {
        const val SCHEMA = 1
    }
}
