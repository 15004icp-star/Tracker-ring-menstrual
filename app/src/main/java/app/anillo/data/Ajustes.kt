package app.anillo.data

import android.content.Context
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class AjustesAvisos(
    val horaAviso: LocalTime = LocalTime.of(21, 0),
    val quitar: Boolean = true,
    val poner: Boolean = true,
    val vispera: Boolean = true,
    val tresHoras: Boolean = true,
    val comprobarCadaManana: Boolean = false,
)

/** Ajustes guardados en el móvil (SharedPreferences). */
class AjustesRepo(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val _estado = MutableStateFlow(leer())
    val estado: StateFlow<AjustesAvisos> = _estado

    private fun leer() = AjustesAvisos(
        horaAviso = LocalTime.parse(prefs.getString("hora", "21:00")),
        quitar = prefs.getBoolean("quitar", true),
        poner = prefs.getBoolean("poner", true),
        vispera = prefs.getBoolean("vispera", true),
        tresHoras = prefs.getBoolean("tresHoras", true),
        comprobarCadaManana = prefs.getBoolean("manana", false),
    )

    fun guardar(a: AjustesAvisos) {
        prefs.edit()
            .putString("hora", a.horaAviso.toString())
            .putBoolean("quitar", a.quitar)
            .putBoolean("poner", a.poner)
            .putBoolean("vispera", a.vispera)
            .putBoolean("tresHoras", a.tresHoras)
            .putBoolean("manana", a.comprobarCadaManana)
            .apply()
        _estado.value = a
    }
}
