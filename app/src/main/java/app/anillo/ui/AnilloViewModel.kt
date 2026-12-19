package app.anillo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.anillo.alarm.Alarmas
import app.anillo.core.Pauta
import app.anillo.core.Regla
import app.anillo.core.ReglaTresHoras
import app.anillo.core.Veredicto
import app.anillo.data.AjustesAvisos
import app.anillo.data.AjustesRepo
import app.anillo.data.Anillo
import app.anillo.data.AnilloDb
import app.anillo.data.Incidencia
import app.anillo.sync.Sincronizar
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AnilloViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AnilloDb.get(app).dao()
    private val ajustesRepo = AjustesRepo(app)

    val pauta = Pauta()
    val tresHoras = ReglaTresHoras()

    val anillo: StateFlow<Anillo?> = dao.actual().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val incidenciaAbierta: StateFlow<Incidencia?> =
        dao.incidenciaAbierta().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val incidencias: StateFlow<List<Incidencia>> =
        dao.incidencias().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val ajustes: StateFlow<AjustesAvisos> = ajustesRepo.estado
    val fechasDiario: StateFlow<Set<java.time.LocalDate>> =
        dao.fechasDiario().map { it.toSet() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun entradaDiario(fecha: java.time.LocalDate) = dao.entrada(fecha)

    fun guardarDiario(e: app.anillo.data.EntradaDiario) = viewModelScope.launch { dao.guardar(e) }
    fun borrarDiario(fecha: java.time.LocalDate) = viewModelScope.launch { dao.borrarEntrada(fecha) }

    /** Reloj de la app: se actualiza cada 5 s para la cuenta atrás. */
    private val _ahora = MutableStateFlow(LocalDateTime.now())
    val ahora: StateFlow<LocalDateTime> = _ahora

    private val _veredicto = MutableStateFlow<Veredicto?>(null)
    val ultimoVeredicto: StateFlow<Veredicto?> = _veredicto

    init {
        viewModelScope.launch {
            while (true) { _ahora.value = LocalDateTime.now(); delay(5_000) }
        }
        reprogramar()
        // Cada vez que cambia algo en la base de datos, copia a Google Sheets (si está conectada).
        // Room vuelve a emitir esta consulta con cualquier cambio en las tres tablas.
        viewModelScope.launch {
            dao.cambios().drop(1).collect { Sincronizar.programar(getApplication<Application>()) }
        }
    }

    private fun reprogramar() = viewModelScope.launch { Alarmas.reprogramar(getApplication()) }

    /** Si la fecha es antigua (el ciclo ya iba empezado), se avanza según la pauta hasta hoy. */
    fun ponerAnillo(cuando: LocalDateTime) = viewModelScope.launch {
        pauta.alDia(cuando, LocalDateTime.now()).forEach { (p, q) -> dao.insertarAnillo(Anillo(puestoEl = p, quitadoEl = q)) }
        Alarmas.reprogramar(getApplication())
    }

    /** Cambia la fecha de puesta y recalcula el ciclo desde ahí, como si se hubiera seguido la pauta. */
    fun corregirPuesto(cuando: LocalDateTime) = viewModelScope.launch {
        val a = dao.actualAhora() ?: return@launch
        val anillos = pauta.alDia(cuando, LocalDateTime.now())
        val (p0, q0) = anillos.first()
        dao.actualizarAnillo(a.copy(puestoEl = p0, quitadoEl = q0))
        anillos.drop(1).forEach { (p, q) -> dao.insertarAnillo(Anillo(puestoEl = p, quitadoEl = q)) }
        Alarmas.reprogramar(getApplication())
    }

    fun corregirQuitado(cuando: LocalDateTime) = viewModelScope.launch {
        val a = dao.actualAhora() ?: return@launch
        if (cuando.isBefore(a.puestoEl)) return@launch // no puede quitarse antes de ponerse
        dao.actualizarAnillo(a.copy(quitadoEl = cuando))
        Alarmas.reprogramar(getApplication())
    }

    fun quitarAnillo(cuando: LocalDateTime) = viewModelScope.launch {
        val a = dao.actualAhora() ?: return@launch
        dao.actualizarAnillo(a.copy(quitadoEl = cuando))
        Alarmas.reprogramar(getApplication())
    }

    fun anilloFuera(desde: LocalDateTime) = viewModelScope.launch {
        val a = dao.actualAhora() ?: return@launch
        _veredicto.value = null
        dao.insertarIncidencia(Incidencia(anilloId = a.id, fueraDesde = desde))
        Alarmas.reprogramar(getApplication())
    }

    /** Cierra el episodio abierto y guarda qué regla aplicó. */
    fun vueltoAPoner(huboRelaciones: Boolean, desconocido: Boolean = false) = viewModelScope.launch {
        val a = dao.actualAhora() ?: return@launch
        val ahora = LocalDateTime.now()
        val abierta = dao.incidenciaAbiertaAhora()
        val desde = if (desconocido) null else abierta?.fueraDesde
        val v = tresHoras.evaluar(a.puestoEl, desde, ahora, huboRelaciones)
        val registro = (abierta ?: Incidencia(anilloId = a.id, fueraDesde = null)).copy(
            fueraDesde = desde,
            reinsertadoEl = if (v.regla == Regla.R3 || v.regla == Regla.R4) null else ahora,
            relacionesEnRiesgo = huboRelaciones,
            regla = v.regla.name,
            preservativoHasta = v.preservativoHasta,
        )
        if (abierta == null) dao.insertarIncidencia(registro) else dao.actualizarIncidencia(registro)
        _veredicto.value = v
        Alarmas.reprogramar(getApplication())
    }

    fun guardarAjustes(a: AjustesAvisos) {
        ajustesRepo.guardar(a)
        reprogramar()
    }
}
