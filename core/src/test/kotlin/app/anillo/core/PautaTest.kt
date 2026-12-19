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
    fun quitadoTardeMantieneElDiaFijo() {
        // Se lo quitó el día 24: el nuevo sigue yendo el día 29 (descanso más corto).
        val quitado = LocalDateTime.of(2026, 12, 24, 21, 0)
        val e = pauta.estado(puesto, quitado, LocalDateTime.of(2026, 12, 25, 9, 0))
        assertEquals(LocalDateTime.of(2026, 12, 29, 21, 0), e.proximoEvento.cuando)
        assertEquals(24, e.diaQuitar)
        assertEquals(28, e.diasDelCiclo)
    }

    @Test
    fun conDescansoCompletoVaSieteDiasDespues() {
        val p = Pauta(Config(diaFijo = false))
        val quitado = LocalDateTime.of(2026, 12, 24, 21, 0)
        val e = p.estado(puesto, quitado, LocalDateTime.of(2026, 12, 25, 9, 0))
        assertEquals(LocalDateTime.of(2026, 12, 31, 21, 0), e.proximoEvento.cuando)
        assertEquals(30, e.diasDelCiclo)
    }

    @Test
    fun nuncaMasDeSieteDiasSinAnillo() {
        // Quitado pronto (día 15 por la mañana): el nuevo no puede esperar al día 29.
        val quitado = LocalDateTime.of(2026, 12, 15, 8, 0)
        val poner = pauta.ponerTrasQuitar(puesto, quitado)
        assertEquals(LocalDateTime.of(2026, 12, 22, 8, 0), poner)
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
        assertEquals(MarcaDia.PONER, m[java.time.LocalDate.of(2026, 12, 25)])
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

    // Caso exacto de la captura de Hans: puesto vie 27 nov 21:00, quitado sáb 19 dic 08:33.
    @Test
    fun casoHansAnilloNuevoElViernes25() {
        val p = LocalDateTime.of(2026, 11, 27, 21, 0)
        val quitado = LocalDateTime.of(2026, 12, 19, 8, 33)
        val hoy = LocalDateTime.of(2026, 12, 19, 15, 44)
        val e = pauta.estado(p, quitado, hoy)
        assertEquals(LocalDateTime.of(2026, 12, 25, 21, 0), e.proximoEvento.cuando)
        assertEquals(6, e.diasHastaEvento)
        assertEquals(23, e.diaQuitar)
        assertEquals(28, e.diasDelCiclo)
        val m = pauta.marcasDelMes(p, quitado, hoy.toLocalDate(), 2026, 12)
        assertEquals(MarcaDia.PUESTO, m[java.time.LocalDate.of(2026, 12, 18)])
        assertEquals(MarcaDia.QUITAR, m[java.time.LocalDate.of(2026, 12, 19)])
        assertEquals(MarcaDia.DESCANSO, m[java.time.LocalDate.of(2026, 12, 24)])
        assertEquals(MarcaDia.PONER, m[java.time.LocalDate.of(2026, 12, 25)])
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

class AlDiaTest {
    private val pauta = Pauta()

    // Hans: el ciclo ya iba empezado y se anotó hoy que se puso el 27 nov.
    @Test
    fun cicloEmpezadoAvanzaConLasFechasAnotadas() {
        val p = LocalDateTime.of(2026, 11, 27, 21, 0)
        val hoy = LocalDateTime.of(2026, 12, 19, 15, 55)
        val anillos = pauta.alDia(p, hoy)
        assertEquals(listOf(p to LocalDateTime.of(2026, 12, 18, 21, 0)), anillos)
        val e = pauta.estado(p, anillos.last().second, hoy)
        assertEquals(Fase.DESCANSO, e.fase)
        assertEquals(LocalDateTime.of(2026, 12, 25, 21, 0), e.proximoEvento.cuando)
        assertEquals(22, e.diaQuitar)
        assertEquals(28, e.diasDelCiclo)
    }

    @Test
    fun cicloEmpezadoHaceVariosMeses() {
        val p = LocalDateTime.of(2026, 10, 2, 21, 0)
        val anillos = pauta.alDia(p, LocalDateTime.of(2026, 12, 19, 15, 55))
        // 2 oct, 30 oct, 27 nov: el actual es el del 27 nov, ya quitado el 18 dic.
        assertEquals(3, anillos.size)
        assertEquals(LocalDateTime.of(2026, 11, 27, 21, 0), anillos.last().first)
        assertEquals(LocalDateTime.of(2026, 12, 18, 21, 0), anillos.last().second)
    }

    @Test
    fun anilloRecienteSiguePuesto() {
        val p = LocalDateTime.of(2026, 12, 10, 21, 0)
        assertEquals(listOf(p to null), pauta.alDia(p, LocalDateTime.of(2026, 12, 19, 15, 55)))
    }
}
