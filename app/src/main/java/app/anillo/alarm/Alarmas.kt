package app.anillo.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import app.anillo.MainActivity
import app.anillo.R
import app.anillo.core.Pauta
import app.anillo.core.ReglaTresHoras
import app.anillo.data.AjustesRepo
import app.anillo.data.AnilloDb
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

const val CANAL_AVISOS = "avisos"

/** Cada aviso tiene un id fijo: así reprogramar sustituye en vez de duplicar. */
enum class TipoAlarma(val id: Int, val titulo: String) {
    VISPERA_QUITAR(1, "Mañana toca quitar el anillo"),
    QUITAR(2, "Hoy toca quitar el anillo"),
    VISPERA_PONER(3, "Mañana toca poner un anillo nuevo"),
    PONER(4, "Hoy toca poner un anillo nuevo"),
    TRES_H_AVISO(5, "Quedan 30 min para las 3 h"),
    TRES_H_LIMITE(6, "Se han cumplido 3 h con el anillo fuera"),
    MANANA(7, "¿Sigue puesto el anillo?"),
}

object Alarmas {

    /** Recalcula todos los avisos a partir de los datos guardados. Se llama tras cualquier cambio. */
    suspend fun reprogramar(ctx: Context) {
        val dao = AnilloDb.get(ctx).dao()
        val ajustes = AjustesRepo(ctx).estado.value
        val pauta = Pauta()
        val ahora = LocalDateTime.now()

        TipoAlarma.entries.forEach { cancelar(ctx, it) }

        val anillo = dao.actualAhora() ?: return
        val hora = ajustes.horaAviso

        if (anillo.quitadoEl == null) {
            val quitar = pauta.quitarEl(anillo.puestoEl).toLocalDate().atTime(hora)
            if (ajustes.quitar) programar(ctx, TipoAlarma.QUITAR, quitar, "Quítalo hoy a las $hora y empieza la semana de descanso.", ahora)
            if (ajustes.vispera) programar(ctx, TipoAlarma.VISPERA_QUITAR, quitar.minusDays(1), "Mañana a las $hora toca quitarlo.", ahora)
            if (ajustes.comprobarCadaManana) {
                var manana = ahora.toLocalDate().atTime(LocalTime.of(9, 0))
                if (!manana.isAfter(ahora)) manana = manana.plusDays(1)
                programar(ctx, TipoAlarma.MANANA, manana, "Comprueba que sigue en su sitio.", ahora)
            }
        } else {
            val poner = pauta.ponerTrasQuitar(anillo.puestoEl, anillo.quitadoEl, hora)
            if (ajustes.poner) programar(ctx, TipoAlarma.PONER, poner, "Pon el anillo nuevo hoy a las ${poner.toLocalTime()}, aunque sigas con la regla.", ahora)
            if (ajustes.vispera) programar(ctx, TipoAlarma.VISPERA_PONER, poner.minusDays(1), "Mañana a las ${poner.toLocalTime()} toca el anillo nuevo.", ahora)
        }

        val abierta = dao.incidenciaAbiertaAhora()
        val fuera = abierta?.fueraDesde
        if (ajustes.tresHoras && fuera != null) {
            val limite = ReglaTresHoras().limiteEl(fuera)
            programar(ctx, TipoAlarma.TRES_H_AVISO, limite.minusMinutes(30), "Vuelve a ponerlo antes de las ${limite.toLocalTime().withSecond(0).withNano(0)}.", ahora)
            programar(ctx, TipoAlarma.TRES_H_LIMITE, limite, "Abre la app para ver qué hacer ahora.", ahora)
        }
    }

    private fun programar(ctx: Context, tipo: TipoAlarma, cuando: LocalDateTime, texto: String, ahora: LocalDateTime) {
        if (!cuando.isAfter(ahora)) return
        val am = ctx.getSystemService(AlarmManager::class.java)
        val millis = cuando.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = pendiente(ctx, tipo, texto)
        val puedeExacta = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (puedeExacta) {
            val abrir = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, abrir), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    private fun cancelar(ctx: Context, tipo: TipoAlarma) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pendiente(ctx, tipo, ""))
    }

    private fun pendiente(ctx: Context, tipo: TipoAlarma, texto: String): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java)
            .setAction("app.anillo.ALARMA_${tipo.name}")
            .putExtra("tipo", tipo.name)
            .putExtra("texto", texto)
        return PendingIntent.getBroadcast(
            ctx, tipo.id, i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    fun notificar(ctx: Context, tipo: TipoAlarma, texto: String) {
        val abrir = PendingIntent.getActivity(
            ctx, tipo.id, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CANAL_AVISOS)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(tipo.titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.areNotificationsEnabled()) nm.notify(tipo.id, n)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val tipo = intent.getStringExtra("tipo")?.let { runCatching { TipoAlarma.valueOf(it) }.getOrNull() } ?: return
        Alarmas.notificar(ctx, tipo, intent.getStringExtra("texto").orEmpty())
        val pr = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { Alarmas.reprogramar(ctx) } finally { pr.finish() }
        }
    }
}

/** Tras reiniciar el móvil o cambiar la hora, Android borra las alarmas: se vuelven a poner. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pr = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { Alarmas.reprogramar(ctx) } finally { pr.finish() }
        }
    }
}
