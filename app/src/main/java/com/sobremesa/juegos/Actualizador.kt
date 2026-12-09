package com.sobremesa.juegos

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Actualizaciones de la VERSIÓN DE PRUEBA: revisa la última versión publicada en
 * GitHub Releases, baja el APK y abre el instalador de Android.
 *
 * En la versión para la Play Store no hace nada: ahí el repositorio va vacío y
 * la app ni siquiera tiene permiso de internet (Google no deja que una app se
 * actualice sola fuera de la tienda).
 */
object Actualizador {
    data class Version(val nombre: String, val notas: String, val urlApk: String, val tamano: Long)

    sealed interface Estado {
        data object Nada : Estado
        data class Disponible(val v: Version) : Estado
        data class Bajando(val v: Version, val progreso: Float) : Estado
        data class Lista(val v: Version, val apk: File) : Estado
        data class Fallo(val v: Version, val mensaje: String) : Estado
    }

    var estado by mutableStateOf<Estado>(Estado.Nada)
        private set

    val activo: Boolean get() = BuildConfig.REPO_ACTUALIZACIONES.isNotBlank()

    /** Revisa si hay versión nueva. Devuelve un texto para mostrar si se pidió a mano. */
    suspend fun buscar(): String = withContext(Dispatchers.IO) {
        if (!activo) return@withContext "Esta versión no busca actualizaciones."
        try {
            val con = abrir("https://api.github.com/repos/${BuildConfig.REPO_ACTUALIZACIONES}/releases/latest")
            con.setRequestProperty("Accept", "application/vnd.github+json")
            if (con.responseCode == 404) return@withContext "Todavía no hay versiones publicadas."
            val json = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
            val nombre = json.optString("tag_name").removePrefix("v")
            if (!esMasNueva(nombre, BuildConfig.VERSION_NAME)) {
                if (estado !is Estado.Bajando) estado = Estado.Nada
                return@withContext "Ya tienes la última versión (${BuildConfig.VERSION_NAME})."
            }
            val assets = json.optJSONArray("assets")
            var url: String? = null
            var tamano = 0L
            for (i in 0 until (assets?.length() ?: 0)) {
                val a = assets!!.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    url = a.optString("browser_download_url")
                    tamano = a.optLong("size")
                }
            }
            if (url == null) return@withContext "La versión $nombre no trae APK."
            // Solo se acepta un APK de nuestro propio GitHub, por https
            val permitido = "https://github.com/${BuildConfig.REPO_ACTUALIZACIONES}/releases/download/".lowercase()
            if (!url.lowercase().startsWith(permitido)) return@withContext "La descarga no viene de un lugar seguro."
            val v = Version(nombre, json.optString("body").replace("\r", "").trim(), url, tamano)
            val actual = estado
            if (actual !is Estado.Bajando && !(actual is Estado.Lista && actual.v.nombre == nombre)) {
                estado = Estado.Disponible(v)
            }
            "Hay una versión nueva: $nombre"
        } catch (e: Exception) {
            "No se pudo revisar. ¿Tienes internet?"
        }
    }

    /** Baja el APK, revisa que sea nuestra app con la misma firma y abre el instalador. */
    suspend fun bajar(ctx: Context, v: Version) = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "actualizacion").apply { deleteRecursively(); mkdirs() }
        val apk = File(dir, "Sobremesa-${v.nombre}.apk")
        estado = Estado.Bajando(v, 0f)
        try {
            val con = abrir(v.urlApk)
            val total = con.contentLengthLong.takeIf { it > 0 } ?: v.tamano
            con.inputStream.use { entrada ->
                apk.outputStream().use { salida ->
                    val buf = ByteArray(64 * 1024)
                    var leidos = 0L
                    var ultimo = 0L
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        salida.write(buf, 0, n)
                        leidos += n
                        if (total > 0 && leidos - ultimo > 128 * 1024) {
                            ultimo = leidos
                            estado = Estado.Bajando(v, leidos.toFloat() / total)
                        }
                    }
                }
            }
            if (v.tamano > 0 && apk.length() != v.tamano) throw java.io.IOException("incompleto")
            if (!firmaValida(ctx, apk)) {
                apk.delete()
                estado = Estado.Fallo(v, "El archivo no es de Sobremesa o no tiene la misma firma. No se instaló.")
                return@withContext
            }
            estado = Estado.Lista(v, apk)
            withContext(Dispatchers.Main) { instalar(ctx) }
        } catch (e: Exception) {
            apk.delete()
            estado = Estado.Fallo(v, "Se cortó la descarga. Intenta de nuevo.")
        }
    }

    /** Abre el instalador. Si falta el permiso de "apps desconocidas", lleva a esa pantalla. */
    fun instalar(ctx: Context) {
        val listo = estado as? Estado.Lista ?: return
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.archivos", listo.apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** El APK bajado es esta misma app y tiene la misma firma que la instalada. */
    @Suppress("DEPRECATION")
    private fun firmaValida(ctx: Context, apk: File): Boolean = runCatching {
        val pm = ctx.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val nueva = pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
            if (nueva.packageName != ctx.packageName) return false
            val firmas = nueva.signingInfo?.apkContentsSigners ?: return false
            firmas.isNotEmpty() && firmas.all {
                pm.hasSigningCertificate(ctx.packageName, it.toByteArray(), PackageManager.CERT_INPUT_RAW_X509)
            }
        } else {
            val nueva = pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES) ?: return false
            if (nueva.packageName != ctx.packageName) return false
            val actual = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures ?: return false
            val firmas = nueva.signatures ?: return false
            firmas.isNotEmpty() && firmas.toSet() == actual.toSet()
        }
    }.getOrDefault(false)

    private fun abrir(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Sobremesa/${BuildConfig.VERSION_NAME}")
        }

    /** "1.10" es más nueva que "1.9". */
    fun esMasNueva(nueva: String, actual: String): Boolean {
        val a = nueva.split('.').map { it.toIntOrNull() ?: 0 }
        val b = actual.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
