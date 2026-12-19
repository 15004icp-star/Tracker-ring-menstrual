package app.anillo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.anillo.core.MarcaDia
import app.anillo.ui.AnilloViewModel
import app.anillo.ui.BotonPildora
import app.anillo.ui.ES
import app.anillo.ui.Tarjeta
import app.anillo.ui.dia
import app.anillo.ui.elegirFechaHora
import app.anillo.ui.hora
import app.anillo.ui.theme.C
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun PantallaCalendario(vm: AnilloViewModel, abrirDiario: (java.time.LocalDate) -> Unit) {
    val anillo by vm.anillo.collectAsState()
    val incidencias by vm.incidencias.collectAsState()
    val ahora by vm.ahora.collectAsState()
    val ajustes by vm.ajustes.collectAsState()
    val conDiario by vm.fechasDiario.collectAsState()
    var mes by remember { mutableStateOf(YearMonth.now()) }
    val ctx = LocalContext.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Calendario", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta, modifier = Modifier.padding(horizontal = 8.dp))
        Text("Toca un día para anotar en el diario.", fontSize = 13.sp, color = C.gris, modifier = Modifier.padding(horizontal = 8.dp))

        val a = anillo
        val marcas = if (a != null) vm.pauta.marcasDelMes(a.puestoEl, a.quitadoEl, ahora.toLocalDate(), mes.year, mes.monthValue) else emptyMap()
        val conIncidencia = incidencias.mapNotNull { it.fueraDesde?.toLocalDate() }.toSet()
        val hoy = ahora.toLocalDate()

        Column(Modifier.fillMaxWidth().background(C.tarjeta, RoundedCornerShape(22.dp)).padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { mes = mes.minusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mes anterior")
                }
                val titulo = mes.format(DateTimeFormatter.ofPattern("LLLL yyyy", ES)).replaceFirstChar { it.titlecase(ES) }
                Text(titulo, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                IconButton(onClick = { mes = mes.plusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mes siguiente")
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                listOf("L", "M", "X", "J", "V", "S", "D").forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, color = C.gris, fontWeight = FontWeight.Bold)
                }
            }
            val primero = mes.atDay(1)
            val hueco = primero.dayOfWeek.value - 1
            val celdas = (List(hueco) { null } + (1..mes.lengthOfMonth()).map { mes.atDay(it) })
            celdas.chunked(7).forEach { semana ->
                Row(Modifier.fillMaxWidth()) {
                    for (i in 0 until 7) {
                        val d = semana.getOrNull(i)
                        var celda = Modifier.weight(1f).height(60.dp)
                        if (d != null) celda = celda.clickable(onClickLabel = "Abrir el diario") { abrirDiario(d) }
                        Box(celda, contentAlignment = Alignment.TopCenter) {
                            if (d != null) {
                                val marca = marcas[d]
                                val pasado = d.isBefore(hoy)
                                var (fondo, texto) = when (marca) {
                                    MarcaDia.PONER, MarcaDia.PUESTO -> if (pasado) C.rosa to Color.White else C.rosaTinte to C.rosaOscuro
                                    MarcaDia.QUITAR -> C.lila to Color.White
                                    MarcaDia.DESCANSO -> if (pasado) C.lilaClaro to Color.White else C.lilaTinte to C.lilaTexto
                                    null -> Color.Transparent to C.tinta
                                }
                                if (d == hoy) { fondo = C.tinta; texto = Color.White }
                                var m = Modifier.size(36.dp).background(fondo, CircleShape)
                                if (d in conIncidencia) m = m.border(3.dp, C.ambar, CircleShape)
                                else if (marca == MarcaDia.PONER) m = m.border(2.dp, C.tinta, CircleShape)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(m, contentAlignment = Alignment.Center) {
                                        Text("${d.dayOfMonth}", color = texto, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }
                                    val etiqueta = when {
                                        d == hoy -> "HOY"
                                        marca == MarcaDia.PONER -> "PONER"
                                        marca == MarcaDia.QUITAR -> "QUITAR"
                                        else -> ""
                                    }
                                    if (etiqueta.isNotEmpty()) Text(etiqueta, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
                                    else if (d in conDiario) Box(Modifier.padding(top = 4.dp).size(6.dp).background(C.rosaOscuro, CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Leyenda(C.rosa, "Puesto"); Leyenda(C.lilaClaro, "Descanso"); Leyenda(C.ambar, "Incidencia"); Leyenda(C.rosaOscuro, "Diario")
        }

        if (a != null) {
            val estado = vm.pauta.estado(a.puestoEl, a.quitadoEl, ahora, ajustes.horaAviso)
            Tarjeta {
                Text("Puesto el ${a.puestoEl.dia()} a las ${a.puestoEl.hora()}", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                a.quitadoEl?.let { q ->
                    Text("Quitado el ${q.dia()} a las ${q.hora()}", fontSize = 13.sp, color = C.gris)
                }
                val que = if (a.quitadoEl == null) "Quitar" else "Poner anillo nuevo"
                Text("$que: ${estado.proximoEvento.cuando.dia()}, ${if (a.quitadoEl == null) ajustes.horaAviso.hora() else estado.proximoEvento.cuando.hora()}", fontSize = 13.sp, color = C.gris)
            }
            BotonPildora("Corregir fecha de inserción", { elegirFechaHora(ctx, a.puestoEl) { vm.corregirPuesto(it) } })
            a.quitadoEl?.let { q ->
                TextButton(onClick = { elegirFechaHora(ctx, q) { vm.corregirQuitado(it) } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Corregir fecha de quitar", color = C.rosaOscuro, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun Leyenda(color: Color, texto: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Box(Modifier.width(6.dp))
        Text(texto, fontSize = 12.sp, color = C.gris, fontWeight = FontWeight.SemiBold)
    }
}
