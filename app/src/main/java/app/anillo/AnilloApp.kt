package app.anillo

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class AnilloApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val canal = NotificationChannel(
            app.anillo.alarm.CANAL_AVISOS,
            getString(R.string.canal_avisos),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = getString(R.string.canal_avisos_desc) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        app.anillo.sync.Sincronizar.cargar(this)
    }
}
