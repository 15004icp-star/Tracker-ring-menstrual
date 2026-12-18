package app.anillo.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.anillo.BuildConfig
import app.anillo.ui.BotonPildora
import app.anillo.ui.Tarjeta
import app.anillo.ui.theme.C
import app.anillo.update.Actualizador
import app.anillo.update.VersionNueva
import java.io.File
import kotlinx.coroutines.launch

private sealed interface EstadoAct {
    data object Nada : EstadoAct
    data object Buscando : EstadoAct
    data object AlDia : EstadoAct
    data class Hay(val v: VersionNueva) : EstadoAct
    data class Descargando(val v: VersionNueva, val p: Float) : EstadoAct
    data class Lista(val v: VersionNueva, val apk: File) : EstadoAct
    data class Fallo(val msg: String) : EstadoAct
}

@Composable
fun PantallaAcercaDe(volver: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var estado by remember { mutableStateOf<EstadoAct>(EstadoAct.Nada) }

    fun instalar(apk: File) {
        if (Actualizador.puedeInstalar(ctx)) Actualizador.instalar(ctx, apk) else Actualizador.pedirPermisoInstalar(ctx)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = volver) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
            Text("Acerca de", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
        }

        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(96.dp).background(C.pastel, CircleShape), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(52.dp)) { drawCircle(C.rosa, style = Stroke(10.dp.toPx())) }
            }
            Text("Anillo", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta, modifier = Modifier.padding(top = 12.dp))
            Text("Versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 14.sp, color = C.gris, fontWeight = FontWeight.SemiBold)
        }

        Tarjeta {
            Text("Actualizaciones", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            when (val e = estado) {
                EstadoAct.Nada -> Text("Busca si hay una versión nueva publicada.", fontSize = 13.sp, color = C.gris)
                EstadoAct.Buscando -> Text("Buscando…", fontSize = 13.sp, color = C.gris)
                EstadoAct.AlDia -> Text("Tienes la última versión.", fontSize = 13.sp, color = C.rosaOscuro, fontWeight = FontWeight.Bold)
                is EstadoAct.Hay -> {
                    Text("Hay una versión nueva: ${e.v.nombre}", fontSize = 14.sp, color = C.rosaOscuro, fontWeight = FontWeight.ExtraBold)
                    if (e.v.notas.isNotBlank()) Text(e.v.notas, fontSize = 13.sp, color = C.tinta, lineHeight = 18.sp)
                }
                is EstadoAct.Descargando -> {
                    Text("Descargando ${e.v.nombre}…", fontSize = 13.sp, color = C.gris)
                    LinearProgressIndicator(progress = { e.p }, modifier = Modifier.fillMaxWidth(), color = C.rosa, trackColor = C.rosaTinte)
                }
                is EstadoAct.Lista -> Text("Descargada. Si Android pide permiso para instalar, actívalo y vuelve a pulsar Instalar.", fontSize = 13.sp, color = C.tinta)
                is EstadoAct.Fallo -> Text("No se pudo comprobar: ${e.msg}", fontSize = 13.sp, color = C.lilaTexto)
            }
        }

        when (val e = estado) {
            is EstadoAct.Hay -> BotonPildora("Descargar e instalar", {
                scope.launch {
                    try {
                        estado = EstadoAct.Descargando(e.v, 0f)
                        val apk = Actualizador.descargar(ctx, e.v) { p -> estado = EstadoAct.Descargando(e.v, p) }
                        estado = EstadoAct.Lista(e.v, apk)
                        instalar(apk)
                    } catch (t: Throwable) {
                        estado = EstadoAct.Fallo(t.message ?: "error de descarga")
                    }
                }
            })
            is EstadoAct.Lista -> BotonPildora("Instalar", { instalar(e.apk) })
            is EstadoAct.Buscando, is EstadoAct.Descargando -> {}
            else -> BotonPildora("Buscar actualización", {
                scope.launch {
                    estado = EstadoAct.Buscando
                    estado = try {
                        Actualizador.buscar(BuildConfig.VERSION_NAME)?.let { EstadoAct.Hay(it) } ?: EstadoAct.AlDia
                    } catch (t: Throwable) {
                        EstadoAct.Fallo(t.message ?: "sin conexión")
                    }
                }
            })
        }

        Text(
            "Las reglas salen de la ficha técnica de NuvaRing (AEMPS). Esta app ayuda a recordar; no sustituye el consejo de tu médico o farmacia.",
            fontSize = 12.sp, color = C.gris, lineHeight = 17.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        )
        Column(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Desarrollado por Hansc.FR", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = C.rosaOscuro)
            Text("© 2026", fontSize = 12.sp, color = C.gris, fontWeight = FontWeight.SemiBold)
        }
    }
}
