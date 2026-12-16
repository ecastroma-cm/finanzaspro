package co.finanzaspro

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import co.finanzaspro.data.AlertNotifier
import co.finanzaspro.data.AppDatabase
import co.finanzaspro.data.BackupManager
import co.finanzaspro.data.Repo
import co.finanzaspro.data.SettingsStore
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class FinanzasApp : Application() {
    lateinit var db: AppDatabase
    lateinit var repo: Repo
    lateinit var settings: SettingsStore
    lateinit var backup: BackupManager

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        db = AppDatabase.build(this)
        repo = Repo(db, AlertNotifier(this))
        backup = BackupManager(db)

        val channel = NotificationChannel(AlertNotifier.CHANNEL, "Alertas de presupuesto", NotificationManager.IMPORTANCE_DEFAULT)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "recurring",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RecurringWorker>(1, TimeUnit.DAYS).build(),
        )
    }
}

/** Una vez al día genera los movimientos recurrentes vencidos. */
class RecurringWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinanzasApp
        app.repo.runRecurring(LocalDate.now())
        return Result.success()
    }
}
