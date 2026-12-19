package app.anillo.core

import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PautaTest {
    private val pauta = Pauta()
    private val puesto = LocalDateTime.of(2026, 12, 1, 21, 0) // martes

    @Test
    fun quitarYPonerMismoDiaDeLaSemana() {
        assertEquals(LocalDateTime.of(2026, 12, 22, 21, 0), pauta.quitarEl(puesto))
        assertEquals(LocalDateTime.of(2026, 12, 29, 21, 0), pauta.ponerNuevoEl(puesto))
    }

    @Test
    fun estadoDia18() {
        val e = pauta.estado(puesto, null, LocalDateTime.of(2026, 12, 18, 10, 0))
        assertEquals(18, e.diaCiclo)
        assertEquals(3, e.semana)
        assertEquals(Fase.PUESTO, e.fase)
        assertEquals(TipoEvento.QUITAR, e.proximoEvento.tipo)
        assertEquals(4, e.diasHastaEvento)
        assertNull(e.avisoRegla)
    }

    @Test
    fun usoAlargadoYMasDe4Semanas() {
        val e1 = pauta.estado(puesto, null, LocalDateTime.of(2026, 12, 24, 10, 0))
        assertEquals(Fase.USO_ALARGADO, e1.fase)
        assertEquals(Regla.R6, e1.avisoRegla)
        val e2 = pauta.estado(puesto, null, LocalDateTime.of(2026, 12, 30, 10, 0))
        assertEquals(Regla.R7, e2.avisoRegla)
    }

    @Test
    fun descansoYDescansoAlargado() {
        val quitado = LocalDateTime.of(2026, 12, 22, 21, 0)
        val e = pauta.estado(puesto, quitado, LocalDateTime.of(2026, 12, 25, 9, 0))
        assertEquals(Fase.DESCANSO, e.fase)
        assertEquals(TipoEvento.PONER, e.proximoEvento.tipo)
        assertEquals(LocalDateTime.of(2026, 12, 29, 21, 0), e.proximoEvento.cuando)
        val tarde = pauta.estado(puesto, quitado, LocalDateTime.of(2026, 12, 30, 9, 0))
        assertEquals(Fase.DESCANSO_ALARGADO, tarde.fase)
        assertEquals(Regla.R5, tarde.avisoRegla)
    }

    @Test
    fun quitadoTardeHaceDescansoCompleto() {
        // R6: se lo quitó el día 24, así que el nuevo va 7 días después de quitarlo.
        val quitado = LocalDateTime.of(2026, 12, 24, 21, 0)
        val e = pauta.estado(puesto, quitado, LocalDateTime.of(2026, 12, 25, 9, 0))
        assertEquals(LocalDateTime.of(2026, 12, 31, 21, 0), e.proximoEvento.cuando)
    }

    @Test
    fun marcasDiciembre() {
        val m = pauta.marcasDelMes(puesto, null, puesto.toLocalDate(), 2026, 12)
        assertEquals(MarcaDia.PONER, m[puesto.toLocalDate()])
        assertEquals(MarcaDia.PUESTO, m[puesto.toLocalDate().plusDays(17)])
        assertEquals(MarcaDia.QUITAR, m[puesto.toLocalDate().plusDays(21)])
        assertEquals(MarcaDia.DESCANSO, m[puesto.toLocalDate().plusDays(25)])
        assertEquals(MarcaDia.PONER, m[puesto.toLocalDate().plusDays(28)])
    }

    // Caso de Hans: anillo puesto el 27 nov, hoy 19 dic, sin quitar todavía.
    @Test
    fun calendarioYHoyCoincidenSiNoSeHaQuitado() {
        val p = LocalDateTime.of(2026, 11, 27, 21, 0)
        val hoy = LocalDateTime.of(2026, 12, 19, 14, 48)
        val e = pauta.estado(p, null, hoy)
        assertEquals(Fase.USO_ALARGADO, e.fase)
        val m = pauta.marcasDelMes(p, null, hoy.toLocalDate(), 2026, 12)
        // Antes, el calendario lo pintaba como descanso aunque siguiera puesto.
        assertEquals(MarcaDia.PUESTO, m[java.time.LocalDate.of(2026, 12, 18)])
        assertEquals(MarcaDia.QUITAR, m[hoy.toLocalDate()])
        assertEquals(MarcaDia.DESCANSO, m[java.time.LocalDate.of(2026, 12, 20)])
        assertEquals(MarcaDia.PONER, m[java.time.LocalDate.of(2026, 12, 26)])
    }

    @Test
    fun calendarioUsaLaFechaRealDeQuitar() {
        val p = LocalDateTime.of(2026, 11, 27, 21, 0)
        val quitado = LocalDateTime.of(2026, 12, 18, 21, 0)
        val hoy = LocalDateTime.of(2026, 12, 19, 14, 48)
        val e = pauta.estado(p, quitado, hoy)
        assertEquals(Fase.DESCANSO, e.fase)
        val m = pauta.marcasDelMes(p, quitado, hoy.toLocalDate(), 2026, 12)
        assertEquals(MarcaDia.QUITAR, m[quitado.toLocalDate()])
        assertEquals(MarcaDia.DESCANSO, m[hoy.toLocalDate()])
        assertEquals(MarcaDia.PONER, m[e.proximoEvento.cuando.toLocalDate()])
    }
}

class ReglaTresHorasTest {
    private val regla = ReglaTresHoras()
    private val puesto = LocalDateTime.of(2026, 12, 1, 21, 0)

    @Test
    fun menosDe3Horas() {
        val fuera = LocalDateTime.of(2026, 12, 18, 19, 40)
        val v = regla.evaluar(puesto, fuera, fuera.plusHours(2).plusMinutes(59), true)
        assertEquals(Regla.R1, v.regla)
    }

    @Test
    fun justo3HorasSigueSiendoR1() {
        val fuera = LocalDateTime.of(2026, 12, 18, 19, 40)
        assertEquals(Regla.R1, regla.evaluar(puesto, fuera, fuera.plusHours(3), false).regla)
    }

    @Test
    fun masDe3HorasSemana2() {
        val fuera = LocalDateTime.of(2026, 12, 10, 8, 0)
        val vuelta = fuera.plusHours(5)
        val v = regla.evaluar(puesto, fuera, vuelta, false)
        assertEquals(Regla.R2, v.regla)
        assertEquals(vuelta.plusDays(7), v.preservativoHasta)
    }

    @Test
    fun masDe3HorasSemana3() {
        val fuera = LocalDateTime.of(2026, 12, 18, 8, 0)
        assertEquals(Regla.R3, regla.evaluar(puesto, fuera, fuera.plusHours(4), false).regla)
    }

    @Test
    fun tiempoDesconocido() {
        assertEquals(Regla.R4, regla.evaluar(puesto, null, LocalDateTime.now(), false).regla)
    }

    @Test
    fun restanteNoNegativo() {
        val fuera = LocalDateTime.of(2026, 12, 18, 19, 40)
        assertEquals(78L, regla.restante(fuera, fuera.plusMinutes(102)).toMinutes())
        assertEquals(0L, regla.restante(fuera, fuera.plusHours(4)).toMinutes())
    }
}
