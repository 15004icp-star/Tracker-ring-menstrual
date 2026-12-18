package app.anillo.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.anillo.ui.theme.C
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Ruta(val ruta: String, val etiqueta: String, val icono: ImageVector) {
    HOY("hoy", "Hoy", Icons.Outlined.RadioButtonChecked),
    CALENDARIO("calendario", "Calendario", Icons.Outlined.CalendarMonth),
    FUERA("fuera", "Incidencias", Icons.Outlined.WarningAmber),
    AVISOS("avisos", "Avisos", Icons.Outlined.NotificationsNone),
}

@Composable
fun BarraInferior(actual: String, ir: (Ruta) -> Unit) {
    NavigationBar(containerColor = Color.White) {
        Ruta.entries.forEach { r ->
            NavigationBarItem(
                selected = actual == r.ruta,
                onClick = { ir(r) },
                icon = { Icon(r.icono, contentDescription = null) },
                label = { Text(r.etiqueta, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = C.rosa,
                    selectedTextColor = C.rosa,
                    indicatorColor = C.rosaTinte,
                    unselectedIconColor = C.gris,
                    unselectedTextColor = C.gris,
                ),
            )
        }
    }
}

@Composable
fun Tarjeta(
    modifier: Modifier = Modifier,
    fondo: Color = C.tarjeta,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(fondo, RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

@Composable
fun BotonPildora(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fondo: Color = C.rosa,
    textoColor: Color = Color.White,
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = fondo, contentColor = textoColor),
    ) { Text(texto, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold) }
}

val ES: Locale = Locale.forLanguageTag("es-ES")
private val fmtDia = DateTimeFormatter.ofPattern("EEE d MMM", ES)
private val fmtDiaLargo = DateTimeFormatter.ofPattern("EEEE d MMM", ES)
private val fmtHora = DateTimeFormatter.ofPattern("HH:mm", ES)

fun LocalDateTime.dia(): String = format(fmtDia).replaceFirstChar { it.titlecase(ES) }
fun LocalDateTime.diaLargo(): String = format(fmtDiaLargo).replaceFirstChar { it.titlecase(ES) }
fun LocalDateTime.hora(): String = format(fmtHora)
fun LocalTime.hora(): String = format(fmtHora)

/** Pide fecha y luego hora con los diálogos del sistema. */
fun elegirFechaHora(ctx: Context, inicial: LocalDateTime, elegido: (LocalDateTime) -> Unit) {
    DatePickerDialog(ctx, { _, y, m, d ->
        TimePickerDialog(ctx, { _, h, min ->
            elegido(LocalDate.of(y, m + 1, d).atTime(h, min))
        }, inicial.hour, inicial.minute, true).show()
    }, inicial.year, inicial.monthValue - 1, inicial.dayOfMonth).show()
}

fun elegirHora(ctx: Context, inicial: LocalTime, elegido: (LocalTime) -> Unit) {
    TimePickerDialog(ctx, { _, h, m -> elegido(LocalTime.of(h, m)) }, inicial.hour, inicial.minute, true).show()
}
