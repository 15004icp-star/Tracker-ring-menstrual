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
import app.anillo.data.AnilloDb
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

    /** Deja de copiar. La hoja sigue en su Drive; si vuelve a conectar, se crea una nueva. */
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
            withContext(Dispatchers.IO) {
                var id = p.getString("hoja", null)
                if (id == null || !existe(token, id)) {
                    val (nuevo, url) = crearHoja(token)
                    p.edit().putString("hoja", nuevo).putString("url", url).apply()
                    id = nuevo
                }
                volcar(ctx, token, id)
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
