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
    /**
     * true: el anillo nuevo va siempre el mismo día de la semana (4 semanas después del anterior);
     * si se quitó tarde, el descanso se acorta. false: 7 días después de quitarlo de verdad.
     * En los dos casos, nunca más de [diasDescanso] días sin anillo.
     */
    val diaFijo: Boolean = true,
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
    /** Día del ciclo en que se quitó (o toca quitarlo): desde ahí, descanso. */
    val diaQuitar: Int = 22,
    /** Días que dura este ciclo, del día de poner al día del anillo siguiente (normalmente 28). */
    val diasDelCiclo: Int = 28,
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

    /**
     * Cuándo va el anillo nuevo una vez quitado el actual, a la [hora] de los avisos.
     * Nunca deja más de [Config.diasDescanso] días sin anillo.
     */
    fun ponerTrasQuitar(puestoEl: LocalDateTime, quitadoEl: LocalDateTime, hora: LocalTime = config.horaAviso): LocalDateTime {
        val limite = quitadoEl.plusDays(config.diasDescanso.toLong())
        val dia = if (config.diaFijo) minOf(ponerNuevoEl(puestoEl).toLocalDate(), limite.toLocalDate()) else limite.toLocalDate()
        val propuesto = dia.atTime(hora)
        return when {
            propuesto.isAfter(limite) -> limite
            propuesto.isBefore(quitadoEl) -> quitadoEl // se quitó pasado el día 28 (R7): el nuevo, ya
            else -> propuesto
        }
    }

    /**
     * Anillo puesto en el pasado (el ciclo ya iba empezado cuando se anotó): se supone que se
     * siguió la pauta y se avanza hasta [ahora]. Devuelve cada anillo (puesto, quitado o null si
     * sigue puesto), el último es el actual.
     */
    fun alDia(puestoEl: LocalDateTime, ahora: LocalDateTime): List<Pair<LocalDateTime, LocalDateTime?>> {
        val anillos = mutableListOf<Pair<LocalDateTime, LocalDateTime?>>()
        var p = puestoEl
        repeat(120) {
            val q = quitarEl(p)
            if (ahora.isBefore(q)) return anillos.apply { add(p to null) }
            val siguiente = ponerNuevoEl(p)
            anillos += p to q
            if (ahora.isBefore(siguiente)) return anillos
            p = siguiente
        }
        return anillos
    }

    /** Día del ciclo, empezando en 1 el día en que se puso el anillo. */
    fun diaCiclo(puestoEl: LocalDateTime, ahora: LocalDateTime): Int =
        ChronoUnit.DAYS.between(puestoEl.toLocalDate(), ahora.toLocalDate()).toInt() + 1

    fun semana(diaCiclo: Int): Int = ((diaCiclo - 1) / 7) + 1

    fun estado(
        puestoEl: LocalDateTime,
        quitadoEl: LocalDateTime?,
        ahora: LocalDateTime,
        hora: LocalTime = config.horaAviso,
    ): EstadoHoy {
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
            // Si ya se pasó la fecha, se cuenta como si se quitara ahora.
            val quitarPrevisto = maxOf(quitar, ahora)
            val poner = ponerTrasQuitar(puestoEl, quitarPrevisto, hora)
            val evento = Evento(TipoEvento.QUITAR, quitar)
            return EstadoHoy(dia, semana(dia), fase, evento, diasEntre(ahora, quitar), aviso,
                diaQuitar = diaCiclo(puestoEl, quitarPrevisto), diasDelCiclo = diaCiclo(puestoEl, poner) - 1)
        }

        // Semana de descanso.
        val limite = quitadoEl.plusDays(config.diasDescanso.toLong())
        val ponerReal = ponerTrasQuitar(puestoEl, quitadoEl, hora)
        val fase = if (ahora.isAfter(limite)) Fase.DESCANSO_ALARGADO else Fase.DESCANSO
        val aviso = if (fase == Fase.DESCANSO_ALARGADO) Regla.R5 else null
        val evento = Evento(TipoEvento.PONER, ponerReal)
        return EstadoHoy(dia, semana(dia), fase, evento, diasEntre(ahora, ponerReal), aviso,
            diaQuitar = diaCiclo(puestoEl, quitadoEl), diasDelCiclo = diaCiclo(puestoEl, ponerReal) - 1)
    }

    /**
     * Días que se ven en el calendario para un mes, con lo que toca cada uno.
     *
     * Usa los datos reales, igual que [estado], para que Calendario y Hoy digan lo mismo:
     * - del día que se puso hasta el día que se quitó (o se debe quitar) va PUESTO;
     * - si ya pasó la fecha y no se ha quitado, sigue PUESTO hasta hoy y QUITAR cae hoy;
     * - después DESCANSO hasta el anillo siguiente ([ponerTrasQuitar]), y desde ahí ciclos de 28 días previstos.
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
        val quitarHora = quitadoEl ?: maxOf(quitarEl(puestoEl), hoy.atTime(puestoEl.toLocalTime()))
        val siguiente = ponerTrasQuitar(puestoEl, quitarHora).toLocalDate()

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
