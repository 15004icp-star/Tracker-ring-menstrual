package app.anillo.ui.screens

import android.app.AlarmManager
import android.content.Intent
import android.os.Build
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import app.anillo.data.AjustesAvisos
import app.anillo.sync.Sincronizar
import kotlinx.coroutines.launch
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

        Seccion("COPIA EN GOOGLE SHEETS")
        CopiaSheets()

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
private fun CopiaSheets() {
    val ctx = LocalContext.current
    val estado by Sincronizar.estado.collectAsState()
    val alcance = rememberCoroutineScope()
    var aviso by remember { mutableStateOf<String?>(null) }
    var confirmar by remember { mutableStateOf(false) }
    val restaurar: () -> Unit = {
        confirmar = false
        alcance.launch { aviso = Sincronizar.restaurar(ctx) ?: "Datos restaurados desde la hoja." }
    }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("¿Restaurar desde la hoja?") },
            text = { Text("Los anillos, incidencias y diario de este móvil se sustituyen por los de tu hoja de Google. Lo que no esté en la hoja se pierde.") },
            confirmButton = { TextButton(restaurar) { Text("Restaurar", color = C.rosaOscuro, fontWeight = FontWeight.ExtraBold) } },
            dismissButton = { TextButton({ confirmar = false }) { Text("Cancelar", color = C.gris) } },
            containerColor = Color.White,
        )
    }
    val pantallaGoogle = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        aviso = if (Sincronizar.permisoConcedido(ctx, r.data)) null else "No se dio permiso. Puedes intentarlo otra vez."
    }
    val conectar: () -> Unit = {
        aviso = null
        alcance.launch {
            try {
                val pi = Sincronizar.pedirPermiso(ctx)
                if (pi != null) pantallaGoogle.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } catch (e: Exception) {
                aviso = "No se pudo abrir Google: ${e.message}"
            }
        }
    }

    Grupo {
        when (val e = estado) {
            Sincronizar.Estado.Desconectada -> {
                Fila("Conectar con Google", "›", conectar)
            }
            Sincronizar.Estado.HayQueVolverAEntrar -> {
                Fila("Volver a conectar con Google", "›", conectar)
            }
            else -> {
                val texto = when (e) {
                    Sincronizar.Estado.Copiando -> "Copiando…"
                    Sincronizar.Estado.Restaurando -> "Restaurando…"
                    Sincronizar.Estado.HayCopiaParaRestaurar -> "En pausa"
                    is Sincronizar.Estado.AlDia -> "Al día · ${e.cuando.format(java.time.format.DateTimeFormatter.ofPattern("d MMM HH:mm", app.anillo.ui.ES))}"
                    is Sincronizar.Estado.Error -> "Pendiente"
                    else -> ""
                }
                Fila("Última copia", texto)
                Sincronizar.urlHoja(ctx)?.let { url ->
                    HorizontalDivider(color = C.linea)
                    Fila("Abrir la hoja", "›") { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                }
                HorizontalDivider(color = C.linea)
                if (e == Sincronizar.Estado.HayCopiaParaRestaurar) {
                    Fila("Restaurar mis datos de la hoja", "›") { confirmar = true }
                } else {
                    Fila("Copiar ahora", "›") { Sincronizar.programar(ctx, inmediata = true) }
                    HorizontalDivider(color = C.linea)
                    Fila("Restaurar desde la hoja", "›") { confirmar = true }
                }
                HorizontalDivider(color = C.linea)
                Fila("Dejar de copiar", "›") { Sincronizar.desconectar(ctx) }
            }
        }
    }
    val pie = aviso ?: when (val e = estado) {
        Sincronizar.Estado.Desconectada -> "Guarda una copia de anillos, incidencias y diario en una hoja de cálculo de tu Google Drive. La app solo puede ver esa hoja."
        Sincronizar.Estado.HayCopiaParaRestaurar -> "Tu hoja de Google tiene datos y este móvil está vacío. Restáuralos para seguir; mientras tanto la copia está en pausa para no borrar nada."
        Sincronizar.Estado.HayQueVolverAEntrar -> "Google pide que vuelvas a dar permiso para seguir copiando."
        is Sincronizar.Estado.Error -> "${e.mensaje}. Se reintentará sola cuando haya conexión."
        else -> "Cada cambio se copia solo en tu hoja de Google en unos segundos. Lo que manda es el móvil: lo que edites en la hoja se sobrescribe."
    }
    Text(pie, fontSize = 12.sp, color = C.gris, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 8.dp))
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
