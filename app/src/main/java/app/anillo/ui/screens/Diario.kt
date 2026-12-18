package app.anillo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.anillo.data.EntradaDiario
import app.anillo.ui.AnilloViewModel
import app.anillo.ui.BotonPildora
import app.anillo.ui.ES
import app.anillo.ui.Tarjeta
import app.anillo.ui.theme.C
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Mismas columnas que la hoja DIARIO: sangrado, dolor, ánimo (0 = sin anotar), síntomas, relaciones, notas.
internal val SANGRADO = listOf("Nada", "Manchado", "Leve", "Normal", "Abundante")
internal val DOLOR = listOf("Nada", "Leve", "Moderado", "Fuerte")
internal val ANIMO = listOf("Muy mal", "Mal", "Normal", "Bien", "Muy bien")
internal val SINTOMAS = listOf(
    "Dolor de cabeza", "Náuseas", "Pecho sensible", "Hinchazón", "Cansancio",
    "Flujo", "Molestia del anillo", "Acné", "Cambios de humor",
)

@Composable
fun PantallaDiario(vm: AnilloViewModel, fecha: LocalDate, volver: () -> Unit) {
    val guardada by vm.entradaDiario(fecha).collectAsState(initial = null)

    // Valores en edición. Se rellenan con lo guardado cuando llega de la base de datos.
    var sangrado by rememberSaveable { mutableStateOf(0) }
    var dolor by rememberSaveable { mutableStateOf(0) }
    var animo by rememberSaveable { mutableStateOf(0) }
    var sintomas by rememberSaveable { mutableStateOf(setOf<String>()) }
    var relaciones by rememberSaveable { mutableStateOf(false) }
    var notas by rememberSaveable { mutableStateOf("") }
    var cargado by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(guardada) {
        val g = guardada
        if (g != null && !cargado) {
            sangrado = g.sangrado; dolor = g.dolor; animo = g.animo
            sintomas = g.sintomas.split(";").filter { it.isNotBlank() }.toSet()
            relaciones = g.relaciones; notas = g.notas
            cargado = true
        }
    }

    val titulo = fecha.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)).replaceFirstChar { it.titlecase(ES) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = volver) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver") }
            Column {
                Text("Diario", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = C.tinta)
                Text(titulo, fontSize = 13.sp, color = C.gris, fontWeight = FontWeight.SemiBold)
            }
        }

        Tarjeta {
            Etiqueta("Sangrado")
            Opciones(SANGRADO, sangrado) { sangrado = it }
        }
        Tarjeta {
            Etiqueta("Dolor")
            Opciones(DOLOR, dolor) { dolor = it }
        }
        Tarjeta {
            Etiqueta("Ánimo")
            // 0 = sin anotar; 1..5 = de "Muy mal" a "Muy bien".
            Opciones(ANIMO, animo - 1) { animo = if (animo == it + 1) 0 else it + 1 }
        }
        Tarjeta {
            Etiqueta("Síntomas")
            Multiple(SINTOMAS, sintomas) { s -> sintomas = if (s in sintomas) sintomas - s else sintomas + s }
        }
        Tarjeta {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Relaciones", Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                Switch(relaciones, { relaciones = it }, colors = SwitchDefaults.colors(checkedTrackColor = C.rosa, uncheckedTrackColor = C.linea))
            }
        }
        OutlinedTextField(
            value = notas,
            onValueChange = { notas = it },
            label = { Text("Notas") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = C.rosa, unfocusedBorderColor = C.linea,
                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                focusedLabelColor = C.rosaOscuro,
            ),
        )

        BotonPildora("Guardar", {
            vm.guardarDiario(
                EntradaDiario(
                    fecha = fecha, sangrado = sangrado, dolor = dolor, animo = animo,
                    sintomas = SINTOMAS.filter { it in sintomas }.joinToString(";"),
                    relaciones = relaciones, notas = notas.trim(),
                ),
            )
            volver()
        })
        if (guardada != null) {
            TextButton(onClick = { vm.borrarDiario(fecha); volver() }, modifier = Modifier.fillMaxWidth()) {
                Text("Borrar la entrada de este día", color = C.lilaTexto, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Etiqueta(t: String) = Text(t, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(bottom = 4.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Opciones(opciones: List<String>, elegida: Int, elegir: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEachIndexed { i, o ->
            Ficha(o, i == elegida, Modifier.selectable(selected = i == elegida, role = Role.RadioButton) { elegir(i) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Multiple(opciones: List<String>, elegidas: Set<String>, cambiar: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        opciones.forEach { o ->
            Ficha(o, o in elegidas, Modifier.toggleable(value = o in elegidas, role = Role.Checkbox) { cambiar(o) })
        }
    }
}

@Composable
private fun Ficha(texto: String, activa: Boolean, mod: Modifier) {
    val forma = RoundedCornerShape(50)
    val base = Modifier.heightIn(min = 40.dp)
        .background(if (activa) C.rosa else C.rosaTinte, forma)
        .then(if (activa) Modifier else Modifier.border(1.dp, C.linea, forma))
    Row(base.then(mod).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(texto, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (activa) Color.White else C.rosaOscuro)
    }
}
