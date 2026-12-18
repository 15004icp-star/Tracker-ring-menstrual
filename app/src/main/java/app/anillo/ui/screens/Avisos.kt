package app.anillo.ui.screens

import android.app.AlarmManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import app.anillo.data.AjustesAvisos
import app.anillo.ui.AnilloViewModel
import app.anillo.ui.BotonPildora
import app.anillo.ui.Tarjeta
import app.anillo.ui.elegirHora
import app.anillo.ui.hora
import app.anillo.ui.theme.C

@Composable
fun PantallaAvisos(vm: AnilloViewModel, abrirAcercaDe: () -> Unit) {
    val aj by vm.ajustes.collectAsState()
    val ctx = LocalContext.current
    val guardar: (AjustesAvisos) -> Unit = { vm.guardarAjustes(it) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Avisos y ajustes", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta, modifier = Modifier.padding(horizontal = 8.dp))

        val notifOk = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        val exactasOk = Build.VERSION.SDK_INT < 31 ||
            ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        if (!notifOk || !exactasOk) {
            Tarjeta(fondo = C.ambarTinte) {
                Text("Los avisos no pueden sonar", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = C.ambarTexto)
                Text(
                    if (!notifOk) "Activa las notificaciones de Anillo en los ajustes del móvil." else "Permite las alarmas exactas para que suenen a su hora.",
                    fontSize = 13.sp,
                )
                BotonPildora("Abrir ajustes del móvil", {
                    val i = if (!notifOk) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    else Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    ctx.startActivity(i)
                }, fondo = C.ambarTexto)
            }
        }

        Seccion("PAUTA")
        Grupo {
            Fila("Días con el anillo", "21 + 7 descanso")
            HorizontalDivider(color = C.linea)
            Fila("Hora de los avisos", aj.horaAviso.hora()) { elegirHora(ctx, aj.horaAviso) { guardar(aj.copy(horaAviso = it)) } }
            HorizontalDivider(color = C.linea)
            Fila("Marca", "NuvaRing")
        }

        Seccion("ALARMAS EN ESTE MÓVIL")
        Grupo {
            Interruptor("Quitar el anillo", "Día 22 del ciclo · ${aj.horaAviso.hora()}", aj.quitar) { guardar(aj.copy(quitar = it)) }
            HorizontalDivider(color = C.linea)
            Interruptor("Poner anillo nuevo", "7 días después de quitarlo · ${aj.horaAviso.hora()}", aj.poner) { guardar(aj.copy(poner = it)) }
            HorizontalDivider(color = C.linea)
            Interruptor("Aviso la víspera", "El día antes de quitar o poner", aj.vispera) { guardar(aj.copy(vispera = it)) }
            HorizontalDivider(color = C.linea)
            Interruptor("Cuenta atrás de 3 h", "A falta de 30 min y al llegar a 3 h", aj.tresHoras) { guardar(aj.copy(tresHoras = it)) }
            HorizontalDivider(color = C.linea)
            Interruptor("Comprobar que sigue puesto", "Cada mañana · 9:00", aj.comprobarCadaManana) { guardar(aj.copy(comprobarCadaManana = it)) }
        }

        Seccion("LA APP")
        Grupo {
            Fila("Acerca de", "Versión ${app.anillo.BuildConfig.VERSION_NAME}  ›", abrirAcercaDe)
        }

        Text(
            "Las alarmas se guardan en el móvil y suenan aunque no haya conexión ni se abra la app. Si reinicias el móvil, se vuelven a programar solas.",
            fontSize = 12.sp, color = C.gris, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun Seccion(t: String) =
    Text(t, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = C.gris, modifier = Modifier.padding(start = 8.dp, top = 10.dp))

@Composable
private fun Grupo(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(22.dp))) { content() }
}

@Composable
private fun Fila(titulo: String, valor: String, onClick: (() -> Unit)? = null) {
    var m = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Row(m.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titulo, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(valor, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = C.rosaOscuro)
    }
}

@Composable
private fun Interruptor(titulo: String, detalle: String, valor: Boolean, cambiar: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(detalle, fontSize = 12.sp, color = C.gris)
        }
        Switch(valor, cambiar, colors = SwitchDefaults.colors(checkedTrackColor = C.rosa, uncheckedTrackColor = C.linea))
    }
}
