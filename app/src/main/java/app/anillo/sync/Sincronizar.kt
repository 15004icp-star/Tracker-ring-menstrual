package app.anillo.sync

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.room.withTransaction
import app.anillo.data.Anillo
import app.anillo.data.AnilloDb
import app.anillo.data.EntradaDiario
import app.anillo.data.Incidencia
import app.anillo.ui.screens.ANIMO
import app.anillo.ui.screens.DOLOR
import app.anillo.ui.screens.SANGRADO
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Copia de los datos en una hoja de Google Sheets de la cuenta de la usuaria.
 *
 * - Un solo sentido: el móvil manda; la hoja es copia de seguridad y para consultar.
 * - Permiso drive.file: la app solo puede ver y tocar la hoja que ella misma crea.
 * - Cada copia reescribe las tres pestañas enteras (son pocos datos).
 */
object Sincronizar {
    const val PERMISO = "https://www.googleapis.com/auth/drive.file"
    private const val TRABAJO = "copia-sheets"
    private const val API = "https://sheets.googleapis.com/v4/spreadsheets"

    sealed interface Estado {
        data object Desconectada : Estado
        data object Copiando : Estado
        data class AlDia(val cuando: LocalDateTime) : Estado
        data class Error(val mensaje: String) : Estado
        /** El móvil está vacío y la hoja tiene datos: no se copia encima hasta que ella decida. */
        data object HayCopiaParaRestaurar : Estado
        data object Restaurando : Estado
        /** Google pide que vuelva a dar permiso (lo revocó o cambió de cuenta). */
        data object HayQueVolverAEntrar : Estado
    }

    private val _estado = MutableStateFlow<Estado>(Estado.Desconectada)
    val estado: StateFlow<Estado> = _estado

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("sync", Context.MODE_PRIVATE)

    fun conectada(ctx: Context) = prefs(ctx).getBoolean("activa", false)
    fun urlHoja(ctx: Context): String? = prefs(ctx).getString("url", null)

    /** Lee el estado guardado al abrir la app. */
    fun cargar(ctx: Context) {
        val p = prefs(ctx)
        _estado.value = when {
            !p.getBoolean("activa", false) -> Estado.Desconectada
            p.getBoolean("reentrar", false) -> Estado.HayQueVolverAEntrar
            p.getBoolean("restaurable", false) -> Estado.HayCopiaParaRestaurar
            p.getString("error", null) != null -> Estado.Error(p.getString("error", "")!!)
            p.getString("ultima", null) != null -> Estado.AlDia(LocalDateTime.parse(p.getString("ultima", null)))
            else -> Estado.Copiando
        }
    }

    private fun peticion() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(PERMISO))).build()

    /**
     * Pide permiso a Google. Devuelve el PendingIntent de la pantalla de Google si hace falta
     * que la usuaria elija cuenta y acepte; null si ya había permiso (y deja la copia en marcha).
     */
    suspend fun pedirPermiso(ctx: Context): PendingIntent? {
        val r = Identity.getAuthorizationClient(ctx).authorize(peticion()).await()
        if (r.hasResolution()) return r.pendingIntent
        activar(ctx)
        return null
    }

    /** Resultado de la pantalla de Google. */
    fun permisoConcedido(ctx: Context, data: Intent?): Boolean {
        val r: AuthorizationResult = try {
            Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(data)
        } catch (e: Exception) {
            return false
        }
        if (r.accessToken == null) return false
        activar(ctx)
        return true
    }

    private fun activar(ctx: Context) {
        prefs(ctx).edit().putBoolean("activa", true).putBoolean("reentrar", false).remove("error").apply()
        _estado.value = Estado.Copiando
        programar(ctx, inmediata = true)
    }

    /** Deja de copiar. La hoja sigue en su Drive; si vuelve a conectar, se reutiliza. */
    fun desconectar(ctx: Context) {
        prefs(ctx).edit().clear().apply()
        WorkManager.getInstance(ctx).cancelUniqueWork(TRABAJO)
        _estado.value = Estado.Desconectada
    }

    /** Programa una copia en cuanto haya conexión. Varios cambios seguidos se juntan en una sola. */
    fun programar(ctx: Context, inmediata: Boolean = false) {
        if (!conectada(ctx)) return
        val trabajo = OneTimeWorkRequestBuilder<TrabajoCopia>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(if (inmediata) 0 else 20, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(TRABAJO, ExistingWorkPolicy.REPLACE, trabajo)
    }

    /** Hace la copia. Devuelve true si salió bien o si no hay que reintentar. */
    internal suspend fun copiar(ctx: Context): Boolean {
        if (!conectada(ctx)) return true
        val p = prefs(ctx)
        _estado.value = Estado.Copiando
        val r = try {
            Identity.getAuthorizationClient(ctx).authorize(peticion()).await()
        } catch (e: Exception) {
            return fallo(ctx, "No se pudo hablar con Google: ${e.message}")
        }
        val token = r.accessToken
        if (r.hasResolution() || token == null) {
            p.edit().putBoolean("reentrar", true).apply()
            _estado.value = Estado.HayQueVolverAEntrar
            return true
        }
        return try {
            val protegida = withContext(Dispatchers.IO) {
                val id = hojaDeTrabajo(ctx, token)
                // Móvil recién instalado (vacío) y hoja con datos: no la pisamos.
                if (vacio(ctx) && tieneDatos(token, id)) {
                    p.edit().putBoolean("restaurable", true).apply()
                    true
                } else {
                    p.edit().putBoolean("restaurable", false).apply()
                    volcar(ctx, token, id)
                    false
                }
            }
            if (protegida) {
                _estado.value = Estado.HayCopiaParaRestaurar
                return true
            }
            val ahora = LocalDateTime.now().withNano(0)
            p.edit().putString("ultima", ahora.toString()).remove("error").apply()
            _estado.value = Estado.AlDia(ahora)
            true
        } catch (e: HttpError) {
            fallo(ctx, "Google respondió ${e.codigo}")
        } catch (e: IOException) {
            fallo(ctx, "Sin conexión con Google")
        }
    }

    private fun fallo(ctx: Context, msg: String): Boolean {
        prefs(ctx).edit().putString("error", msg).apply()
        _estado.value = Estado.Error(msg)
        return false
    }

    /** Hoja guardada; si no, la última "Anillo - mis datos" que creó la app en su Drive; si no, una nueva. */
    private fun hojaDeTrabajo(ctx: Context, token: String): String {
        val p = prefs(ctx)
        p.getString("hoja", null)?.let { if (existe(token, it)) return it }
        val encontrada = buscarHoja(token)
        val (id, url) = encontrada ?: crearHoja(token)
        p.edit().putString("hoja", id).putString("url", url).apply()
        return id
    }

    private suspend fun vacio(ctx: Context): Boolean {
        val dao = AnilloDb.get(ctx).dao()
        return dao.todosAnillos().isEmpty() && dao.todasIncidencias().isEmpty() && dao.todoDiario().isEmpty()
    }

    /**
     * Sustituye los datos del móvil por los de la hoja. Devuelve null si salió bien, o el motivo del fallo.
     */
    suspend fun restaurar(ctx: Context): String? {
        val p = prefs(ctx)
        if (!conectada(ctx)) return "Primero conecta con Google."
        _estado.value = Estado.Restaurando
        val token = try {
            val r = Identity.getAuthorizationClient(ctx).authorize(peticion()).await()
            if (r.hasResolution()) null else r.accessToken
        } catch (e: Exception) { null }
        if (token == null) {
            cargar(ctx)
            return "Google pide volver a conectar."
        }
        return try {
            val datos = withContext(Dispatchers.IO) { leer(token, hojaDeTrabajo(ctx, token)) }
            val db = AnilloDb.get(ctx)
            val dao = db.dao()
            db.withTransaction {
                dao.borrarIncidencias(); dao.borrarAnillos(); dao.borrarDiario()
                dao.insertarAnillos(datos.anillos)
                dao.insertarIncidencias(datos.incidencias)
                dao.insertarDiario(datos.diario)
            }
            p.edit().putBoolean("restaurable", false).apply()
            app.anillo.alarm.Alarmas.reprogramar(ctx)
            val ahora = LocalDateTime.now().withNano(0)
            p.edit().putString("ultima", ahora.toString()).remove("error").apply()
            _estado.value = Estado.AlDia(ahora)
            null
        } catch (e: Exception) {
            cargar(ctx)
            "No se pudo leer la hoja: ${e.message}"
        }
    }

    private class Datos(val anillos: List<Anillo>, val incidencias: List<Incidencia>, val diario: List<EntradaDiario>)

    private fun leer(token: String, id: String): Datos {
        val r = llamar(token, "GET", "$API/$id/values:batchGet?ranges=ANILLOS&ranges=INCIDENCIAS&ranges=DIARIO" +
            "&valueRenderOption=UNFORMATTED_VALUE")
        val rangos = r.getJSONArray("valueRanges")
        fun filas(i: Int): List<List<String>> {
            val v = rangos.getJSONObject(i).optJSONArray("values") ?: return emptyList()
            return (1 until v.length()).map { f ->
                val fila = v.getJSONArray(f)
                (0 until fila.length()).map { c -> fila.get(c).toString().trim() }
            }.filter { fila -> fila.any { it.isNotEmpty() } }
        }
        fun List<String>.at(i: Int) = getOrNull(i) ?: ""
        fun num(t: String) = t.toDouble().toLong()
        fun fechaHora(t: String): LocalDateTime? =
            if (t.isEmpty() || t == "No se sabe") null else LocalDateTime.parse(t.replace(' ', 'T'))
        fun si(t: String) = t.equals("Sí", true) || t.equals("Si", true) || t.equals("true", true)
        fun indice(lista: List<String>, t: String) = lista.indexOf(t).coerceAtLeast(0)

        val anillos = filas(0).map {
            Anillo(id = num(it.at(0)), puestoEl = fechaHora(it.at(1))!!, quitadoEl = fechaHora(it.at(2)), notas = it.at(3))
        }
        val incidencias = filas(1).map {
            Incidencia(
                id = num(it.at(0)), anilloId = num(it.at(1)), tipo = it.at(2).ifEmpty { "ANILLO_FUERA" },
                fueraDesde = fechaHora(it.at(3)), reinsertadoEl = fechaHora(it.at(4)),
                relacionesEnRiesgo = si(it.at(5)), regla = it.at(6).ifEmpty { null },
                preservativoHasta = fechaHora(it.at(7)), notas = it.at(8),
            )
        }
        val diario = filas(2).map {
            val animo = ANIMO.indexOf(it.at(3))
            EntradaDiario(
                fecha = LocalDate.parse(it.at(0)), sangrado = indice(SANGRADO, it.at(1)), dolor = indice(DOLOR, it.at(2)),
                animo = if (animo < 0) 0 else animo + 1,
                sintomas = it.at(4).split(",").map { s -> s.trim() }.filter { s -> s.isNotEmpty() }.joinToString(";"),
                relaciones = si(it.at(5)), notas = it.at(6),
            )
        }
        return Datos(anillos, incidencias, diario)
    }

    private fun tieneDatos(token: String, id: String): Boolean {
        val r = llamar(token, "GET", "$API/$id/values:batchGet?ranges=ANILLOS!A2:A3&ranges=DIARIO!A2:A3")
        val rangos = r.getJSONArray("valueRanges")
        return (0 until rangos.length()).any { rangos.getJSONObject(it).has("values") }
    }

    private fun buscarHoja(token: String): Pair<String, String>? {
        val q = java.net.URLEncoder.encode(
            "name = 'Anillo - mis datos' and mimeType = 'application/vnd.google-apps.spreadsheet' and trashed = false", "UTF-8")
        val r = llamar(token, "GET",
            "https://www.googleapis.com/drive/v3/files?q=$q&orderBy=modifiedTime%20desc&pageSize=1&fields=files(id,webViewLink)")
        val f = r.optJSONArray("files")?.optJSONObject(0) ?: return null
        return f.getString("id") to f.optString("webViewLink", "https://docs.google.com/spreadsheets/d/${f.getString("id")}")
    }

    // ---- Google Sheets (API REST, sin librerías extra) ----

    private class HttpError(val codigo: Int, cuerpo: String) : IOException("HTTP $codigo: $cuerpo")

    private fun llamar(token: String, metodo: String, url: String, cuerpo: JSONObject? = null): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = metodo
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("Authorization", "Bearer $token")
            if (cuerpo != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(cuerpo.toString().toByteArray()) }
            }
            val codigo = c.responseCode
            val texto = (if (codigo in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (codigo !in 200..299) throw HttpError(codigo, texto.take(300))
            return if (texto.isBlank()) JSONObject() else JSONObject(texto)
        } finally {
            c.disconnect()
        }
    }

    private fun existe(token: String, id: String): Boolean = try {
        llamar(token, "GET", "$API/$id?fields=spreadsheetId")
        true
    } catch (e: HttpError) {
        if (e.codigo == 404) false else throw e
    }

    private val PESTANAS = listOf("ANILLOS", "INCIDENCIAS", "DIARIO")

    private fun crearHoja(token: String): Pair<String, String> {
        val cuerpo = JSONObject()
            .put("properties", JSONObject().put("title", "Anillo - mis datos").put("locale", "es_ES"))
            .put("sheets", JSONArray(PESTANAS.map { JSONObject().put("properties", JSONObject().put("title", it)) }))
        val r = llamar(token, "POST", API, cuerpo)
        return r.getString("spreadsheetId") to r.getString("spreadsheetUrl")
    }

    private suspend fun volcar(ctx: Context, token: String, id: String) {
        val dao = AnilloDb.get(ctx).dao()
        val anillos = listOf(listOf("id", "puesto_at", "quitado_at", "notas")) +
            dao.todosAnillos().map { listOf(it.id, it.puestoEl, it.quitadoEl, it.notas) }
        val incidencias = listOf(listOf("id", "anillo_id", "tipo", "fuera_desde", "reinsertado_at",
            "relaciones_en_riesgo", "regla", "preservativo_hasta", "notas")) +
            dao.todasIncidencias().map {
                listOf(it.id, it.anilloId, it.tipo, it.fueraDesde ?: "No se sabe", it.reinsertadoEl,
                    if (it.relacionesEnRiesgo) "Sí" else "No", it.regla, it.preservativoHasta, it.notas)
            }
        val diario = listOf(listOf("fecha", "sangrado", "dolor", "animo", "sintomas", "relaciones", "notas")) +
            dao.todoDiario().map {
                listOf(it.fecha, SANGRADO.getOrNull(it.sangrado), DOLOR.getOrNull(it.dolor),
                    if (it.animo == 0) "" else ANIMO.getOrNull(it.animo - 1),
                    it.sintomas.replace(";", ", "), if (it.relaciones) "Sí" else "No", it.notas)
            }

        llamar(token, "POST", "$API/$id/values:batchClear",
            JSONObject().put("ranges", JSONArray(PESTANAS)))
        val datos = JSONArray()
        for ((nombre, filas) in listOf("ANILLOS" to anillos, "INCIDENCIAS" to incidencias, "DIARIO" to diario)) {
            datos.put(JSONObject().put("range", "$nombre!A1").put("values",
                JSONArray(filas.map { fila -> JSONArray(fila.map { celda(it) }) })))
        }
        llamar(token, "POST", "$API/$id/values:batchUpdate",
            JSONObject().put("valueInputOption", "RAW").put("data", datos))
    }

    private fun celda(v: Any?): Any = when (v) {
        null -> ""
        is LocalDateTime -> v.withNano(0).toString().replace('T', ' ')
        is Number -> v
        else -> v.toString()
    }
}

class TrabajoCopia(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ok = Sincronizar.copiar(applicationContext)
        return if (ok || runAttemptCount >= 5) Result.success() else Result.retry()
    }
}
