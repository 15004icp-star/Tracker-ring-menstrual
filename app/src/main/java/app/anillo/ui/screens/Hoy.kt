package app.anillo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.anillo.core.Fase
import app.anillo.core.TipoEvento
import app.anillo.ui.AnilloViewModel
import app.anillo.ui.BotonPildora
import app.anillo.ui.Ruta
import app.anillo.ui.Tarjeta
import app.anillo.ui.dia
import app.anillo.ui.diaLargo
import app.anillo.ui.elegirFechaHora
import app.anillo.ui.hora
import app.anillo.ui.theme.C
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PantallaHoy(vm: AnilloViewModel, ir: (Ruta) -> Unit, abrirDiario: (java.time.LocalDate) -> Unit) {
    val anillo by vm.anillo.collectAsState()
    val ahora by vm.ahora.collectAsState()
    val abierta by vm.incidenciaAbierta.collectAsState()
    val ajustes by vm.ajustes.collectAsState()
    val ctx = LocalContext.current

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val a = anillo
        if (a == null) {
            Text("Hoy", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
            Tarjeta {
                Text("Empecemos", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Dime cuándo te pusiste el anillo. Con eso calculo cuándo quitarlo, cuándo poner el siguiente y programo las alarmas en el móvil.",
                    fontSize = 14.sp, color = C.gris, lineHeight = 20.sp,
                )
            }
            BotonPildora("Me lo he puesto ahora", { vm.ponerAnillo(LocalDateTime.now().withSecond(0).withNano(0)) })
            TextButton(onClick = { elegirFechaHora(ctx, LocalDateTime.now()) { vm.ponerAnillo(it) } }, modifier = Modifier.fillMaxWidth()) {
                Text("Me lo puse otro día", color = C.rosaOscuro, fontWeight = FontWeight.ExtraBold)
            }
            return@Column
        }

        val estado = vm.pauta.estado(a.puestoEl, a.quitadoEl, ahora, ajustes.horaAviso)
        // El aviso de quitar suena a la hora de los avisos; el de poner, a la hora calculada (nunca más de 7 días sin anillo).
        val horaEvento = if (estado.proximoEvento.tipo == TipoEvento.PONER) estado.proximoEvento.cuando.hora() else ajustes.horaAviso.hora()
        val enDescanso = estado.fase == Fase.DESCANSO || estado.fase == Fase.DESCANSO_ALARGADO

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("NuvaRing", fontSize = 13.sp, color = C.gris, fontWeight = FontWeight.SemiBold)
                Text("Hoy", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
            }
            val (txt, fondo, color) = when {
                abierta != null -> Triple("Anillo fuera", C.ambarTinte, C.ambarTexto)
                estado.avisoRegla != null -> Triple("Revisa", C.lilaTinte, C.lilaTexto)
                enDescanso -> Triple("Descanso", C.lilaTinte, C.lilaTexto)
                else -> Triple("Protegida", C.rosaTinte, C.rosaOscuro)
            }
            Text(txt, color = color, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.background(fondo, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp))
        }

        AnilloDeDias(diaHoy = estado.diaCiclo, diaQuitar = estado.diaQuitar, total = estado.diasDelCiclo) {
            Text(ahora.diaLargo(), fontSize = 13.sp, color = C.tinta, fontWeight = FontWeight.SemiBold)
            val accion = if (estado.proximoEvento.tipo == TipoEvento.QUITAR) "Quitar el anillo" else "Poner anillo nuevo"
            val cuando = when {
                estado.diasHastaEvento > 1 -> "en ${estado.diasHastaEvento} días"
                estado.diasHastaEvento == 1L -> "mañana"
                estado.diasHastaEvento == 0L -> "hoy"
                else -> "ya"
            }
            Text(accion, fontSize = 13.sp, color = C.tinta, fontWeight = FontWeight.Bold)
            Text(cuando, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta, textAlign = TextAlign.Center)
            Text(estado.proximoEvento.cuando.dia() + " · " + horaEvento, fontSize = 12.sp, color = C.tinta)
            val etiqueta = if (enDescanso) "Descanso" else "Día ${estado.diaCiclo} de 21"
            Text(etiqueta, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta,
                modifier = Modifier.padding(top = 4.dp).background(Color.White.copy(alpha = 0.7f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp))
        }

        estado.avisoRegla?.let { r ->
            Tarjeta(fondo = C.lilaTinte) {
                Text(r.titulo, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = C.lilaTexto)
                Text(r.accion, fontSize = 14.sp, color = C.tinta, lineHeight = 20.sp)
            }
        }

        if (enDescanso) {
            BotonPildora("He puesto el anillo nuevo", { vm.ponerAnillo(LocalDateTime.now().withSecond(0).withNano(0)) },
                fondo = C.boton, textoColor = C.tintaBoton)
        } else {
            BotonPildora("Se me ha salido el anillo", {
                if (abierta == null) vm.anilloFuera(LocalDateTime.now().withSecond(0).withNano(0))
                ir(Ruta.FUERA)
            }, fondo = C.boton, textoColor = C.tintaBoton)
            if (estado.diaCiclo >= 21 || estado.fase == Fase.USO_ALARGADO) {
                BotonPildora("Ya me lo he quitado", { vm.quitarAnillo(LocalDateTime.now().withSecond(0).withNano(0)) },
                    fondo = C.lila)
            }
        }

        val hayDiarioHoy = ahora.toLocalDate() in vm.fechasDiario.collectAsState().value
        TextButton(onClick = { abrirDiario(ahora.toLocalDate()) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (hayDiarioHoy) "VER EL DIARIO DE HOY" else "+  AÑADIR AL DIARIO", color = C.rosaOscuro, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
        }

        Tarjeta {
            Text("Próximo aviso · alarma del móvil", fontSize = 12.sp, color = C.gris, fontWeight = FontWeight.SemiBold)
            val accion = if (estado.proximoEvento.tipo == TipoEvento.QUITAR) "Quitar anillo" else "Poner anillo nuevo"
            Text("${estado.proximoEvento.cuando.dia()}, $horaEvento · $accion", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** El anillo de 28 días: rosa con el anillo puesto, lila en descanso, ciruela hoy. */
@Composable
fun AnilloDeDias(diaHoy: Int, diaQuitar: Int, total: Int, centro: @Composable () -> Unit) {
    // Un círculo por día del ciclo real: puesto hasta el día de quitar, descanso hasta el anillo nuevo.
    val dias = total.coerceIn(diaQuitar.coerceAtLeast(1), 42)
    val lado = 310
    val radio = 133.0
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(lado.dp)) {
            for (n in 1..dias) {
                val angulo = (n - 1) / dias.toDouble() * 2 * Math.PI
                val esHoy = n == diaHoy
                val tam = if (esHoy) 40 else 30
                val (fondo, texto) = when {
                    esHoy -> C.tinta to Color.White
                    n < diaQuitar && n < diaHoy -> C.rosa to Color.White
                    n < diaQuitar -> C.rosaTinte to C.rosaOscuro
                    n < diaHoy -> C.lilaClaro to Color.White
                    else -> C.lilaTinte to C.lilaTexto
                }
                val x = (lado / 2 + radio * sin(angulo) - tam / 2.0).roundToInt()
                val y = (lado / 2 - radio * cos(angulo) - tam / 2.0).roundToInt()
                Box(
                    Modifier.offset(x.dp, y.dp).size(tam.dp).background(fondo, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("$n", color = texto, fontSize = if (esHoy) 15.sp else 12.sp, fontWeight = FontWeight.Bold) }
            }
            Column(
                Modifier.align(Alignment.Center).size(196.dp).background(C.pastel, CircleShape).padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) { centro() }
        }
    }
}
