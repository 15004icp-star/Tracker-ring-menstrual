package app.anillo.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Configuración de la pauta. Valores por defecto según la ficha técnica (hoja CONFIG):
 * 21 días con el anillo, 7 de descanso, 3 h máximo fuera, 28 días de uso máximo.
 */
data class Config(
    val diasConAnillo: Int = 21,
    val diasDescanso: Int = 7,
    val horasMaxFuera: Long = 3,
    val diasMaxUso: Int = 28,
    val horaAviso: LocalTime = LocalTime.of(21, 0),
) {
    val diasCiclo: Int get() = diasConAnillo + diasDescanso
}

enum class Fase { PUESTO, DESCANSO, USO_ALARGADO, DESCANSO_ALARGADO }

enum class TipoEvento { QUITAR, PONER }

data class Evento(val tipo: TipoEvento, val cuando: LocalDateTime)

/** Estado del día para la pantalla Hoy. */
data class EstadoHoy(
    val diaCiclo: Int,
    val semana: Int,
    val fase: Fase,
    val proximoEvento: Evento,
    val diasHastaEvento: Long,
    /** Regla que aplica si la pauta se ha salido de lo normal (R5, R7), o null. */
    val avisoRegla: Regla?,
)

/**
 * Motor de la pauta 21 + 7. No sabe nada de Android: se prueba con tests de JVM.
 *
 * [puestoEl] es cuándo se puso el anillo actual (o el último).
 * [quitadoEl] es cuándo se quitó, si ya se quitó.
 */
class Pauta(private val config: Config = Config()) {

    fun quitarEl(puestoEl: LocalDateTime): LocalDateTime =
        puestoEl.plusDays(config.diasConAnillo.toLong())

    /** El anillo nuevo va el mismo día de la semana y a la misma hora, 28 días después. */
    fun ponerNuevoEl(puestoEl: LocalDateTime): LocalDateTime =
        puestoEl.plusDays(config.diasCiclo.toLong())

    /** Día del ciclo, empezando en 1 el día en que se puso el anillo. */
    fun diaCiclo(puestoEl: LocalDateTime, ahora: LocalDateTime): Int =
        ChronoUnit.DAYS.between(puestoEl.toLocalDate(), ahora.toLocalDate()).toInt() + 1

    fun semana(diaCiclo: Int): Int = ((diaCiclo - 1) / 7) + 1

    fun estado(puestoEl: LocalDateTime, quitadoEl: LocalDateTime?, ahora: LocalDateTime): EstadoHoy {
        val dia = diaCiclo(puestoEl, ahora)
        val quitar = quitarEl(puestoEl)

        if (quitadoEl == null) {
            // El anillo sigue puesto.
            val diasPuesto = Duration.between(puestoEl, ahora).toDays()
            val fase = if (ahora.isBefore(quitar)) Fase.PUESTO else Fase.USO_ALARGADO
            val aviso = when {
                diasPuesto >= config.diasMaxUso -> Regla.R7
                fase == Fase.USO_ALARGADO -> Regla.R6
                else -> null
            }
            val evento = Evento(TipoEvento.QUITAR, quitar)
            return EstadoHoy(dia, semana(dia), fase, evento, diasEntre(ahora, quitar), aviso)
        }

        // Semana de descanso: cuenta desde que se quitó.
        val limite = quitadoEl.plusDays(config.diasDescanso.toLong())
        // R6: tras quitarlo (aunque sea tarde) se hace la semana de descanso completa.
        val ponerReal = limite
        val fase = if (ahora.isAfter(limite)) Fase.DESCANSO_ALARGADO else Fase.DESCANSO
        val aviso = if (fase == Fase.DESCANSO_ALARGADO) Regla.R5 else null
        val evento = Evento(TipoEvento.PONER, ponerReal)
        return EstadoHoy(dia, semana(dia), fase, evento, diasEntre(ahora, ponerReal), aviso)
    }

    /**
     * Días que se ven en el calendario para un mes, con lo que toca cada uno.
     *
     * Usa los datos reales, igual que [estado], para que Calendario y Hoy digan lo mismo:
     * - del día que se puso hasta el día que se quitó (o se debe quitar) va PUESTO;
     * - si ya pasó la fecha y no se ha quitado, sigue PUESTO hasta hoy y QUITAR cae hoy;
     * - después, 7 días de DESCANSO y el anillo siguiente, y desde ahí ciclos de 28 días previstos.
     */
    fun marcasDelMes(
        puestoEl: LocalDateTime,
        quitadoEl: LocalDateTime?,
        hoy: LocalDate,
        anio: Int,
        mes: Int,
    ): Map<LocalDate, MarcaDia> {
        val puesto = puestoEl.toLocalDate()
        val previsto = quitarEl(puestoEl).toLocalDate()
        val quitar = quitadoEl?.toLocalDate() ?: maxOf(previsto, hoy)
        val siguiente = quitar.plusDays(config.diasDescanso.toLong())

        val resultado = mutableMapOf<LocalDate, MarcaDia>()
        var d = LocalDate.of(anio, mes, 1)
        while (d.monthValue == mes) {
            val tipo = when {
                d.isBefore(puesto) -> null
                d == puesto -> MarcaDia.PONER
                d.isBefore(quitar) -> MarcaDia.PUESTO
                d == quitar -> MarcaDia.QUITAR
                d.isBefore(siguiente) -> MarcaDia.DESCANSO
                else -> {
                    val diaCiclo = (ChronoUnit.DAYS.between(siguiente, d) % config.diasCiclo).toInt() + 1
                    when {
                        diaCiclo == 1 -> MarcaDia.PONER
                        diaCiclo == config.diasConAnillo + 1 -> MarcaDia.QUITAR
                        diaCiclo <= config.diasConAnillo -> MarcaDia.PUESTO
                        else -> MarcaDia.DESCANSO
                    }
                }
            }
            if (tipo != null) resultado[d] = tipo
            d = d.plusDays(1)
        }
        return resultado
    }

    private fun diasEntre(desde: LocalDateTime, hasta: LocalDateTime): Long =
        ChronoUnit.DAYS.between(desde.toLocalDate(), hasta.toLocalDate())
}

enum class MarcaDia { PONER, PUESTO, QUITAR, DESCANSO }
