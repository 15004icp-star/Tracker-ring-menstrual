package app.anillo.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.anillo.core.Regla
import app.anillo.ui.AnilloViewModel
import app.anillo.ui.BotonPildora
import app.anillo.ui.Tarjeta
import app.anillo.ui.dia
import app.anillo.ui.elegirFechaHora
import app.anillo.ui.hora
import app.anillo.ui.theme.C
import java.time.Duration
import java.time.LocalDateTime

@Composable
fun PantallaFuera(vm: AnilloViewModel) {
    val anillo by vm.anillo.collectAsState()
    val abierta by vm.incidenciaAbierta.collectAsState()
    val ahora by vm.ahora.collectAsState()
    val veredicto by vm.ultimoVeredicto.collectAsState()
    val historial by vm.incidencias.collectAsState()
    var relaciones by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Anillo fuera", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta, modifier = Modifier.padding(horizontal = 8.dp))

        val a = anillo
        if (a == null) {
            Tarjeta { Text("Primero indica en Hoy cuándo te pusiste el anillo.", fontSize = 14.sp) }
            return@Column
        }

        val desde = abierta?.fueraDesde
        if (desde != null) {
            val limite = vm.tresHoras.limiteEl(desde)
            val queda = vm.tresHoras.restante(desde, ahora)
            val fraccion = 1f - (queda.toMinutes().toFloat() / vm.tresHoras.limite.toMinutes())
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(210.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(210.dp)) {
                        val grosor = 16.dp.toPx()
                        val s = Size(size.width - grosor, size.height - grosor)
                        val o = Offset(grosor / 2, grosor / 2)
                        drawArc(C.rosaTinte, 0f, 360f, false, o, s, style = Stroke(grosor))
                        drawArc(C.ambar, -90f, 360f * fraccion, false, o, s, style = Stroke(grosor, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (queda.isZero) "Han pasado" else "Te quedan", fontSize = 12.sp, color = C.gris, fontWeight = FontWeight.Bold)
                        Text(if (queda.isZero) "3 h" else formato(queda), fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
                        Text("límite ${limite.hora()}", fontSize = 12.sp, color = C.ambarTexto, fontWeight = FontWeight.Bold)
                    }
                }
            }
            val semana = vm.pauta.semana(vm.pauta.diaCiclo(a.puestoEl, desde))
            Text(
                "Fuera desde las ${desde.hora()} · semana $semana. Te avisaré 30 min antes y a las ${limite.hora()}.",
                fontSize = 13.sp, color = C.gris, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Tarjeta {
                Text(Regla.R1.titulo.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = C.rosaOscuro)
                Text(Regla.R1.accion, fontSize = 14.sp, lineHeight = 20.sp)
            }
            val siPasa = if (semana <= 2) Regla.R2 else Regla.R3
            Tarjeta(fondo = C.lilaTinte) {
                Text("SI PASAN LAS 3 H (estás en semana $semana)", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = C.lilaTexto)
                Text(siPasa.accion, fontSize = 13.sp, lineHeight = 19.sp, color = C.tinta)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(relaciones, { relaciones = it }, colors = CheckboxDefaults.colors(checkedColor = C.rosa))
                Text("Hubo relaciones mientras estaba fuera", fontSize = 14.sp)
            }
            BotonPildora("Ya me lo he vuelto a poner", { vm.vueltoAPoner(relaciones); relaciones = false })
            TextButton(onClick = { vm.vueltoAPoner(relaciones, desconocido = true) }, modifier = Modifier.fillMaxWidth()) {
                Text("No sé cuánto tiempo ha estado fuera", color = C.gris, textDecoration = TextDecoration.Underline)
            }
        } else {
            veredicto?.let { v ->
                val fondo = if (v.regla == Regla.R1) C.rosaTinte else C.lilaTinte
                Tarjeta(fondo = fondo) {
                    Text(v.regla.titulo, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text(v.regla.accion, fontSize = 14.sp, lineHeight = 20.sp)
                    v.preservativoHasta?.let { Text("Preservativo hasta el ${it.dia()} a las ${it.hora()}.", fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    if (v.riesgo) Text("Hubo relaciones sin protección: si tienes dudas, consulta con tu médico o farmacia.", fontSize = 13.sp, color = C.lilaTexto)
                }
            }
            BotonPildora("Se me ha salido ahora", { vm.anilloFuera(LocalDateTime.now().withSecond(0).withNano(0)) },
                fondo = C.boton, textoColor = C.tintaBoton)
            TextButton(onClick = { elegirFechaHora(ctx, LocalDateTime.now()) { vm.anilloFuera(it) } }, modifier = Modifier.fillMaxWidth()) {
                Text("Salió antes: elegir la hora", color = C.rosaOscuro, fontWeight = FontWeight.ExtraBold)
            }
            if (historial.isNotEmpty()) {
                Text("Historial", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = C.gris, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
                historial.take(10).forEach { i ->
                    Tarjeta {
                        val cuando = i.fueraDesde?.let { "${it.dia()} · ${it.hora()}" } ?: "Hora desconocida"
                        val dur = if (i.fueraDesde != null && i.reinsertadoEl != null) " · " + formato(Duration.between(i.fueraDesde, i.reinsertadoEl)) + " fuera" else ""
                        Text(cuando + dur, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(i.regla?.let { r -> Regla.valueOf(r).titulo } ?: "En curso", fontSize = 12.sp, color = C.gris)
                    }
                }
            }
        }
    }
}

private fun formato(d: Duration): String {
    val h = d.toHours()
    val m = d.toMinutes() % 60
    return "%d:%02d".format(h, m)
}
