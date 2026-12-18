package app.anillo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Paleta aprobada por Hans en la propuesta v2 (rosa suave).
object C {
    val fondo = Color(0xFFFFF5F8)
    val tarjeta = Color.White
    val rosa = Color(0xFFC2457A)        // días con el anillo, botones
    val rosaOscuro = Color(0xFF9C2F5E)
    val rosaTinte = Color(0xFFFCE4EC)
    val pastel = Color(0xFFF9CFDD)      // círculo central
    val boton = Color(0xFFF08DAE)       // acción principal (texto oscuro)
    val lila = Color(0xFF7E5BBE)        // quitar / descanso
    val lilaClaro = Color(0xFF9A7BD6)
    val lilaTinte = Color(0xFFEFE8FB)
    val lilaTexto = Color(0xFF5B3E99)
    val ambar = Color(0xFFE39A1E)
    val ambarTinte = Color(0xFFFFF0E6)
    val ambarTexto = Color(0xFF8A5200)
    val tinta = Color(0xFF3A1D2E)       // texto y "hoy"
    val tintaBoton = Color(0xFF3A1024)
    val gris = Color(0xFF7A5566)
    val linea = Color(0xFFF6DCE5)
}

@Composable
fun TemaAnillo(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.rosa,
            onPrimary = Color.White,
            secondary = C.lila,
            background = C.fondo,
            surface = C.tarjeta,
            onBackground = C.tinta,
            onSurface = C.tinta,
            surfaceVariant = C.rosaTinte,
        ),
        content = content,
    )
}
