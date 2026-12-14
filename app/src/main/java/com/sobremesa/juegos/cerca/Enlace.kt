package com.sobremesa.juegos.cerca

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Un "tubo" abierto con el otro teléfono (Wi-Fi o Bluetooth, da igual). */
class Canal(val entrada: InputStream, val salida: OutputStream, val porWifi: Boolean, private val cierre: Closeable) {
    fun cerrar() { runCatching { cierre.close() } }
}

private val hilos = ThreadFactory { r -> Thread(r, "cerca").apply { isDaemon = true } }

/**
 * Manda y recibe mensajes de una línea ("TIPO|campo|campo") por un [canal].
 * Cada pocos segundos manda una señal de vida; si la otra persona deja de
 * mandar las suyas, da la conexión por perdida.
 * [despachar] lleva los avisos al hilo de la pantalla.
 */
class Enlace(
    private val canal: Canal,
    private val despachar: (() -> Unit) -> Unit,
    private val latido: Long = 3_000,
    private val paciencia: Long = 10_000,
) {
    val porWifi get() = canal.porWifi
    var alMensaje: (List<String>) -> Unit = {}
    var alCerrar: () -> Unit = {}

    private val cerrado = AtomicBoolean(false)
    /** Lo cerré yo: ya no interesa lo que falte por leer. Si cerró el otro, sus últimos mensajes sí cuentan. */
    @Volatile private var loCerreYo = false
    private val escritor = Executors.newSingleThreadExecutor(hilos)
    private val vigia = Executors.newSingleThreadScheduledExecutor(hilos)
    @Volatile private var ultimoOido = System.nanoTime()

    fun empezar() {
        hilos.newThread(::leer).start()
        vigia.scheduleWithFixedDelay({
            if ((System.nanoTime() - ultimoOido) / 1_000_000 > paciencia) cortar() else enviar(VIVO)
        }, latido, latido, TimeUnit.MILLISECONDS)
    }

    fun enviar(vararg campos: String) {
        val bytes = (campos.joinToString("|") + "\n").toByteArray()
        runCatching {
            escritor.execute {
                try {
                    canal.salida.write(bytes)
                    canal.salida.flush()
                } catch (e: Exception) {
                    cortar()
                }
            }
        }
    }

    private fun leer() {
        try {
            val linea = java.io.ByteArrayOutputStream()
            val bloque = ByteArray(2048)
            while (true) {
                val n = canal.entrada.read(bloque)
                if (n < 0) break
                ultimoOido = System.nanoTime()
                for (i in 0 until n) {
                    if (bloque[i] != '\n'.code.toByte()) {
                        linea.write(bloque[i].toInt())
                        // Nadie legítimo manda líneas tan largas
                        if (linea.size() > MAX_LINEA) return
                        continue
                    }
                    val campos = linea.toString("UTF-8").split("|")
                    linea.reset()
                    if (campos[0] != VIVO) despachar { if (!loCerreYo) alMensaje(campos) }
                }
            }
        } catch (e: Exception) {
            // Se cortó: se avisa abajo
        } finally {
            cortar()
        }
    }

    /** Se perdió la conexión (avisa). */
    private fun cortar() {
        if (terminar()) despachar { if (!loCerreYo) alCerrar() }
    }

    /** Cierre a propósito: ya no avisa. Antes de cerrar termina de mandar lo pendiente. */
    fun cerrar() {
        loCerreYo = true
        if (!cerrado.compareAndSet(false, true)) return
        vigia.shutdownNow()
        runCatching { escritor.execute { canal.cerrar() } }
        escritor.shutdown()
        // Si el envío se quedó trabado, se cierra a la fuerza
        hilos.newThread { if (!escritor.awaitTermination(2, TimeUnit.SECONDS)) canal.cerrar() }.start()
    }

    private fun terminar(): Boolean {
        if (!cerrado.compareAndSet(false, true)) return false
        vigia.shutdownNow()
        escritor.shutdownNow()
        canal.cerrar()
        return true
    }

    private companion object {
        const val VIVO = "VIVO"
        const val MAX_LINEA = 32_000
    }
}
