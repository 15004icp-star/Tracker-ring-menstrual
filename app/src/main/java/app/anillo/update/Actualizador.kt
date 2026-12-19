package app.anillo.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class VersionNueva(val nombre: String, val notas: String, val urlApk: String)

/**
 * Busca la última versión publicada en GitHub Releases y la instala.
 * Funciona mientras el repositorio sea público (no lleva token).
 */
object Actualizador {
    private const val REPO = "15004icp-star/Tracker-ring-menstrual"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    /** null = ya tienes la última versión. Lanza excepción si no hay conexión. */
    suspend fun buscar(versionActual: String): VersionNueva? = withContext(Dispatchers.IO) {
        // La API de GitHub sin cuenta admite 60 consultas por hora y por IP. Con datos móviles
        // la IP se comparte con muchos clientes y responde 403. Entonces miramos la web normal.
        val v = try {
            porApi()
        } catch (e: LimiteGitHub) {
            porWeb()
        } ?: return@withContext null
        if (comparar(v.nombre, versionActual) <= 0) null else v
    }

    private class LimiteGitHub : Exception()

    private fun porApi(): VersionNueva? {
        val con = (URL(API).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Anillo-app")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            if (con.responseCode == 404) return null // aún no hay ninguna versión publicada
            if (con.responseCode == 403 || con.responseCode == 429) throw LimiteGitHub()
            if (con.responseCode != 200) error("GitHub respondió ${con.responseCode}")
            val json = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
            val nombre = json.getString("tag_name").removePrefix("v")
            val assets = json.getJSONArray("assets")
            var url: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) url = a.getString("browser_download_url")
            }
            return VersionNueva(nombre, json.optString("body").trim(), url ?: error("La versión $nombre no trae APK"))
        } finally {
            con.disconnect()
        }
    }

    /** github.com/…/releases/latest redirige a …/tag/vX.Y.Z; la APK sigue el nombre anillo-X.Y.Z.apk. */
    private fun porWeb(): VersionNueva? {
        val con = (URL("https://github.com/$REPO/releases/latest").openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "HEAD"
            setRequestProperty("User-Agent", "Anillo-app")
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        try {
            val destino = con.getHeaderField("Location") ?: error("GitHub respondió ${con.responseCode}")
            val etiqueta = destino.substringAfterLast("/tag/", "")
            if (etiqueta.isEmpty()) return null // aún no hay ninguna versión publicada
            val nombre = etiqueta.removePrefix("v")
            return VersionNueva(nombre, "", "https://github.com/$REPO/releases/download/$etiqueta/anillo-$nombre.apk")
        } finally {
            con.disconnect()
        }
    }

    /** Descarga la APK a la caché de la app. [progreso] va de 0 a 1. */
    suspend fun descargar(ctx: Context, v: VersionNueva, progreso: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "actualizaciones").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val destino = File(dir, "anillo-${v.nombre}.apk")
        val con = (URL(v.urlApk).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Anillo-app")
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (con.responseCode != 200) error("La descarga respondió ${con.responseCode}")
            val total = con.contentLengthLong
            var leidos = 0L
            con.inputStream.use { entrada ->
                destino.outputStream().use { salida ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        salida.write(buf, 0, n)
                        leidos += n
                        if (total > 0) progreso(leidos.toFloat() / total)
                    }
                }
            }
            destino
        } finally {
            con.disconnect()
        }
    }

    /** Android 8+ pide permiso para instalar apps desde esta app la primera vez. */
    fun puedeInstalar(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    fun pedirPermisoInstalar(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun instalar(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.archivos", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Compara "0.10.2" con "0.9.0" número a número. */
    fun comparar(a: String, b: String): Int {
        val x = a.split(".").map { it.toIntOrNull() ?: 0 }
        val y = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d
        }
        return 0
    }
}
