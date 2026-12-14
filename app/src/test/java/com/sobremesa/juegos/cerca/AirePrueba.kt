package com.sobremesa.juegos.cerca

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList

/** Hace las veces del aire: las mesas abiertas y quién las busca. */
internal class Aire {
    class Mesa(@Volatile var a: Anuncio, val servidor: ServerSocket)
    val mesas = CopyOnWriteArrayList<Mesa>()
    val buscando = CopyOnWriteArrayList<RedPrueba>()
    /** Todas las conexiones abiertas, para poder cortarlas. */
    val cables = CopyOnWriteArrayList<Socket>()
    @Volatile var hayRed = true
    fun avisar() = buscando.forEach { it.publicar() }
    fun cortar() { hayRed = false; avisar(); cables.forEach { it.close() }; cables.clear() }
    fun volver() { hayRed = true; avisar() }
    fun cerrar() { mesas.forEach { it.servidor.close() }; cables.forEach { it.close() } }
}

internal class RedPrueba(val aire: Aire) : Red {
    private var mia: Aire.Mesa? = null
    private var oye: ((List<MesaVista>) -> Unit)? = null
    /** La conexión que abrió este teléfono, para cortarle solo a él. */
    @Volatile var cable: Socket? = null
    /** Todo lo que le ha llegado a este teléfono, para revisar que no traiga fichas ajenas. */
    val oido = java.io.ByteArrayOutputStream()

    override fun abrirMesa(a: Anuncio, alLlegar: (Canal) -> Unit) {
        val s = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
        mia = Aire.Mesa(a, s).also { aire.mesas += it }
        Thread { runCatching { while (true) { val c = s.accept(); aire.cables += c; alLlegar(canal(c)) } } }.apply { isDaemon = true }.start()
        aire.avisar()
    }

    override fun cambiarAnuncio(a: Anuncio) { mia?.a = a; aire.avisar() }
    override fun cerrarMesa() { mia?.let { aire.mesas -= it; it.servidor.close() }; mia = null; aire.avisar() }
    override fun buscar(alCambiar: (List<MesaVista>) -> Unit) { oye = alCambiar; aire.buscando += this; publicar() }
    override fun dejarDeBuscar() { oye = null; aire.buscando -= this }

    fun publicar() {
        val l = if (aire.hayRed) aire.mesas.map { MesaVista(it.a.etiqueta, it.a.nombre, it.a.color, VERSION_CERCA, true, it.servidor.localPort) } else emptyList()
        oye?.invoke(l)
    }

    override fun conectar(m: MesaVista, alListo: (Canal?) -> Unit) {
        Thread {
            alListo(runCatching {
                check(aire.hayRed)
                val s = Socket(InetAddress.getLoopbackAddress(), m.destino as Int).also { aire.cables += it; cable = it }
                val entra = object : java.io.FilterInputStream(s.getInputStream()) {
                    override fun read(b: ByteArray, de: Int, cuantos: Int) =
                        super.read(b, de, cuantos).also { if (it > 0) synchronized(oido) { oido.write(b, de, it) } }
                }
                Canal(entra, s.getOutputStream(), true, s)
            }.getOrNull())
        }.start()
    }

    private fun canal(s: Socket) = Canal(s.getInputStream(), s.getOutputStream(), true, s)
}
