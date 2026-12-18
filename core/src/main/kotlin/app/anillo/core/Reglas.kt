package app.anillo.core

import java.time.Duration
import java.time.LocalDateTime

/**
 * Reglas de la ficha técnica (hoja REGLAS, AEMPS NuvaRing 4.2 / 4.4 / 6.6).
 * Los textos son los que ve la usuaria: no cambiarlos sin revisar la fuente.
 */
enum class Regla(val titulo: String, val accion: String) {
    R1(
        "Menos de 3 h · sigues protegida",
        "Lávalo con agua fría o tibia (nunca caliente) y vuelve a ponértelo. No pierde eficacia.",
    ),
    R2(
        "Más de 3 h en semana 1 o 2",
        "Ponlo en cuanto te acuerdes y usa preservativo hasta que lleve 7 días seguidos puesto.",
    ),
    R3(
        "Más de 3 h en semana 3",
        "Tira ese anillo. Opción A: pon uno nuevo ya (empieza un ciclo nuevo). Opción B (solo si llevaba 7 días seguidos puesto): espera el sangrado y pon uno nuevo antes de 7 días desde que salió.",
    ),
    R4(
        "Tiempo fuera desconocido",
        "Considera un posible embarazo: haz un test antes de poner uno nuevo.",
    ),
    R5(
        "Descanso de más de 7 días",
        "Pon uno nuevo en cuanto te acuerdes y usa preservativo 7 días. Si hubo relaciones en el descanso, considera un posible embarazo.",
    ),
    R6(
        "Uso alargado (hasta 4 semanas)",
        "Sigue siendo eficaz. Quítalo, haz la semana de descanso y pon uno nuevo.",
    ),
    R7(
        "Más de 4 semanas puesto",
        "Puede haber perdido eficacia: descarta un embarazo antes de poner uno nuevo.",
    ),
}

data class Veredicto(
    val regla: Regla,
    /** Hasta cuándo usar preservativo, si aplica. */
    val preservativoHasta: LocalDateTime?,
    /** true si hubo relaciones fuera de protección y conviene descartar embarazo. */
    val riesgo: Boolean,
)

class ReglaTresHoras(private val config: Config = Config()) {

    val limite: Duration get() = Duration.ofHours(config.horasMaxFuera)

    fun limiteEl(fueraDesde: LocalDateTime): LocalDateTime = fueraDesde.plus(limite)

    fun restante(fueraDesde: LocalDateTime, ahora: LocalDateTime): Duration {
        val r = Duration.between(ahora, limiteEl(fueraDesde))
        return if (r.isNegative) Duration.ZERO else r
    }

    /**
     * Decide qué regla aplica a un episodio de anillo fuera.
     *
     * @param puestoEl cuándo se puso el anillo de este ciclo
     * @param fueraDesde cuándo salió (null si no se sabe)
     * @param vueltoAPonerEl cuándo se volvió a poner (o "ahora" si aún está fuera)
     * @param huboRelaciones si hubo relaciones mientras estaba fuera
     */
    fun evaluar(
        puestoEl: LocalDateTime,
        fueraDesde: LocalDateTime?,
        vueltoAPonerEl: LocalDateTime,
        huboRelaciones: Boolean,
    ): Veredicto {
        if (fueraDesde == null) return Veredicto(Regla.R4, null, true)

        val fuera = Duration.between(fueraDesde, vueltoAPonerEl)
        if (fuera <= limite) return Veredicto(Regla.R1, null, false)

        val diasPuesto = Duration.between(puestoEl, fueraDesde).toDays()
        val semana = (diasPuesto / 7).toInt() + 1
        return if (semana <= 2) {
            Veredicto(Regla.R2, vueltoAPonerEl.plusDays(7), huboRelaciones)
        } else {
            Veredicto(Regla.R3, null, huboRelaciones)
        }
    }
}
