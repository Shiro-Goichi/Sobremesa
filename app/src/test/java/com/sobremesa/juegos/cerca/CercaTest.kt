package com.sobremesa.juegos.cerca

import com.sobremesa.juegos.ajedrez.Ayuda
import com.sobremesa.juegos.ajedrez.Final
import com.sobremesa.juegos.ajedrez.Mov
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Dos "teléfonos" de mentira que sí se hablan por conexiones reales dentro de la computadora. */
class CercaTest {

    /** Hace las veces del aire: las mesas abiertas y quién las busca. */
    private class Aire {
        class Mesa(val a: Anuncio, val servidor: ServerSocket)
        val mesas = CopyOnWriteArrayList<Mesa>()
        val buscando = CopyOnWriteArrayList<RedPrueba>()
        /** Todas las conexiones abiertas, para poder cortarlas. */
        val cables = CopyOnWriteArrayList<Socket>()
        @Volatile var hayRed = true
        fun avisar() = buscando.forEach { it.publicar() }
        fun cortar() { hayRed = false; avisar(); cables.forEach { it.close() }; cables.clear() }
        fun volver() { hayRed = true; avisar() }
    }

    private class RedPrueba(val aire: Aire) : Red {
        private var mia: Aire.Mesa? = null
        private var oye: ((List<MesaVista>) -> Unit)? = null

        override fun abrirMesa(a: Anuncio, alLlegar: (Canal) -> Unit) {
            val s = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
            mia = Aire.Mesa(a, s).also { aire.mesas += it }
            Thread { runCatching { while (true) { val c = s.accept(); aire.cables += c; alLlegar(canal(c)) } } }.apply { isDaemon = true }.start()
            aire.avisar()
        }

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
                    Socket(InetAddress.getLoopbackAddress(), m.destino as Int).also { aire.cables += it }.let(::canal)
                }.getOrNull())
            }.start()
        }

        private fun canal(s: Socket) = Canal(s.getInputStream(), s.getOutputStream(), true, s)
    }

    /** Todo corre en un solo hilo, como la pantalla del teléfono. */
    private val hilo = Executors.newSingleThreadScheduledExecutor()
    private val aire = Aire()

    private inner class Telefono {
        @Volatile var guardada: GuardadaCerca? = null
        val s = SesionCerca(
            RedPrueba(aire), despachar = { hilo.execute(it) },
            programar = { ms, f -> hilo.schedule(f, ms / 20, TimeUnit.MILLISECONDS) },
            // Se guarda como texto, igual que en el teléfono
            guardar = { g -> guardada = g?.aTexto()?.let { GuardadaCerca.deTexto(it)!! } },
            latido = 100, paciencia = 1_500,
        )
        fun mueve(j: String) = en { s.jugar(Ayuda.mov(s.juego!!.pos, j)!!) }
        val jugadas get() = en { s.juego?.partida?.movs?.size ?: -1 }
        val final get() = en { s.juego?.partida?.final }
    }

    private fun <T> en(f: () -> T): T = hilo.submit(Callable { f() }).get(5, TimeUnit.SECONDS)

    private fun espera(que: String, f: () -> Boolean) {
        repeat(500) { if (en(f)) return; Thread.sleep(10) }
        throw AssertionError("Nunca pasó: $que")
    }

    @After
    fun cerrar() { hilo.shutdownNow(); aire.mesas.forEach { it.servidor.close() }; aire.cables.forEach { it.close() } }

    private fun sentar(color: Int = 0): Pair<Telefono, Telefono> {
        val a = Telefono(); val b = Telefono()
        en { a.s.crearMesa("José", color) }
        en { b.s.buscarMesas("Ana") }
        espera("ver la mesa") { b.s.mesas.size == 1 }
        assertEquals("José", en { b.s.mesas[0].nombre })
        en { b.s.unirme(b.s.mesas[0]) }
        espera("que pida sentarse") { a.s.fase == Fase.SOLICITUD }
        assertEquals("Ana", en { a.s.rival })
        en { a.s.aceptar() }
        espera("que empiece") { b.s.fase == Fase.JUGANDO && b.s.conectado }
        return a to b
    }

    private fun jugarTodo(blancas: Telefono, negras: Telefono, jugadas: String) {
        val inicio = blancas.jugadas
        jugadas.split(" ").forEachIndexed { i, j ->
            val quien = if ((inicio + i) % 2 == 0) blancas else negras
            quien.mueve(j)
            espera("que llegue $j") { blancas.s.juego!!.partida.movs.size == inicio + i + 1 && negras.s.juego!!.partida.movs.size == inicio + i + 1 }
        }
    }

    @Test
    fun partidaCompletaHastaElMate() {
        val (a, b) = sentar()
        assertTrue(en { a.s.juego!!.partida.jugadorBlancas }); assertFalse(en { b.s.juego!!.partida.jugadorBlancas })
        jugarTodo(a, b, "f2f3 e7e5 g2g4 d8h4")
        assertEquals(Final(-1, "Jaque mate"), a.final)
        assertEquals(a.final, b.final)
        assertNull(a.guardada); assertNull(b.guardada)
    }

    @Test
    fun otraPartidaCambiaLosColores() {
        val (a, b) = sentar()
        jugarTodo(a, b, "f2f3 e7e5 g2g4 d8h4")
        en { b.s.otraPartida() }
        espera("que avise") { a.s.rivalQuiereOtra }
        en { a.s.otraPartida() }
        espera("partida nueva") { b.s.juego!!.partida.let { it.final == null && it.jugadorBlancas } && a.s.juego!!.partida.final == null }
        jugarTodo(b, a, "e2e4 e7e5")
    }

    @Test
    fun elQueSeUnePuedeLlevarBlancas() {
        val (a, b) = sentar(color = 1)
        jugarTodo(b, a, "e2e4 c7c5 g1f3")
    }

    @Test
    fun siSeCortaSeReconectanYSiguen() {
        val (a, b) = sentar()
        jugarTodo(a, b, "e2e4 e7e5")
        repeat(3) { v ->
            aire.cortar()
            espera("que noten el corte") { !a.s.conectado && !b.s.conectado }
            // Sin conexión no se puede mover
            en { a.s.jugar(Mov(62, 45)) }
            assertEquals(2 + v * 2, a.jugadas)
            aire.volver()
            espera("que vuelvan") { a.s.conectado && b.s.conectado }
            jugarTodo(a, b, listOf("g1f3 b8c6", "f1c4 f8c5", "e1g1 g8f6")[v])
        }
    }

    @Test
    fun laJugadaQueSePerdioEnElCorteLlegaAlVolver() {
        val (a, b) = sentar()
        jugarTodo(a, b, "e2e4")
        // Mueve en el mismo instante en que se va la red
        en { aire.hayRed = false; aire.cables.forEach { it.close() }; b.s.jugar(Ayuda.mov(b.s.juego!!.pos, "e7e5")!!) }
        assertEquals(2, b.jugadas)
        espera("corte") { !a.s.conectado && !b.s.conectado }
        assertEquals(1, a.jugadas)
        aire.volver()
        espera("que llegue la jugada") { a.s.conectado && a.s.juego!!.partida.movs.size == 2 }
        jugarTodo(a, b, "g1f3")
    }

    @Test
    fun guardarSalirYSeguirOtroDia() {
        val (a, b) = sentar()
        jugarTodo(a, b, "d2d4 d7d5 c2c4")
        en { a.s.salir() }
        espera("que avise que salió") { !b.s.conectado && b.s.rivalSalio }
        en { b.s.salir() }
        // Otro día: sesiones nuevas, y primero entra quien se había unido
        val a2 = Telefono(); val b2 = Telefono()
        en { b2.s.seguirGuardada("Ana", b.guardada!!) }
        en { a2.s.seguirGuardada("José", a.guardada!!) }
        espera("que se encuentren") { a2.s.conectado && b2.s.conectado }
        assertEquals(3, a2.jugadas)
        jugarTodo(a2, b2, "e7e6")
    }

    @Test
    fun rendirseYTablas() {
        val (a, b) = sentar()
        jugarTodo(a, b, "e2e4")
        en { a.s.ofrecerTablas() }
        espera("oferta") { b.s.meOfrecenTablas }
        en { b.s.responderTablas(false) }
        espera("que sepa que no") { !a.s.ofreciTablas }
        // No se puede insistir en la misma jugada
        assertFalse(en { a.s.puedeOfrecer })
        jugarTodo(a, b, "e7e5")
        en { b.s.ofrecerTablas() }
        espera("oferta 2") { a.s.meOfrecenTablas }
        en { a.s.responderTablas(true) }
        espera("tablas") { a.s.juego!!.partida.final?.ganador == 0 && b.s.juego!!.partida.final?.ganador == 0 }

        val (c, d) = Telefono() to Telefono()
        en { a.s.salir(); b.s.salir(); c.s.crearMesa("C", 0); d.s.buscarMesas("D") }
        espera("mesa") { d.s.mesas.isNotEmpty() }
        en { d.s.unirme(d.s.mesas[0]) }
        espera("pide") { c.s.fase == Fase.SOLICITUD }
        en { c.s.aceptar() }
        espera("juega") { d.s.fase == Fase.JUGANDO }
        en { d.s.rendirse() }
        espera("rendición") { c.s.juego!!.partida.final == Final(1, SesionCerca.RENDICION) }
        assertEquals(c.final, d.final)
    }

    @Test
    fun siNoTeAceptanVuelvesABuscar() {
        val a = Telefono(); val b = Telefono()
        en { a.s.crearMesa("José", 2); b.s.buscarMesas("Ana") }
        espera("mesa") { b.s.mesas.isNotEmpty() }
        en { b.s.unirme(b.s.mesas[0]) }
        espera("pide") { a.s.fase == Fase.SOLICITUD }
        en { a.s.rechazar() }
        espera("de vuelta") { b.s.fase == Fase.BUSCANDO && b.s.aviso != null && a.s.fase == Fase.ESPERANDO }
        // Y si quien pidió se arrepiente, la mesa vuelve a esperar
        espera("mesa otra vez") { b.s.mesas.isNotEmpty() }
        en { b.s.unirme(b.s.mesas[0]) }
        espera("pide") { a.s.fase == Fase.SOLICITUD }
        en { b.s.cancelarUnion() }
        espera("esperando") { a.s.fase == Fase.ESPERANDO }
    }

    @Test
    fun nadieMasEntraAUnaPartidaEmpezada() {
        val (a, b) = sentar()
        val c = Telefono()
        en { c.s.buscarMesas("Colado") }
        espera("mesa") { c.s.mesas.isNotEmpty() }
        en { c.s.unirme(c.s.mesas[0]) }
        espera("que lo rechacen") { c.s.fase == Fase.BUSCANDO && c.s.aviso != null }
        jugarTodo(a, b, "e2e4 e7e5")
    }

    @Test
    fun unTelefonoTramposoNoPuedeMoverMalNiMoverPiezasAjenas() {
        val a = Telefono()
        en { a.s.crearMesa("José", 0) }
        val s = Socket(InetAddress.getLoopbackAddress(), aire.mesas[0].servidor.localPort)
        fun manda(t: String) { s.getOutputStream().write((t + "\n").toByteArray()); s.getOutputStream().flush() }
        manda("HOLA|$VERSION_CERCA|Tram;po|||||")
        espera("pide") { a.s.fase == Fase.SOLICITUD }
        assertEquals("Trampo", en { a.s.rival })
        en { a.s.aceptar() }
        manda("TABLAS_SI")  // nadie ofreció
        manda("JUEGA|0|${Ayuda.mov(a.s.juego!!.pos, "e2e4")!!.aTexto()}")  // mueve las blancas, que no son suyas
        espera("que lo corte") { !a.s.conectado }
        assertEquals(0, a.jugadas); assertNull(a.final)
        s.close()
    }

    @Test
    fun basuraYLineasEnormesNoTumbanLaMesa() {
        val a = Telefono()
        en { a.s.crearMesa("José", 0) }
        repeat(3) { v ->
            val s = Socket(InetAddress.getLoopbackAddress(), aire.mesas[0].servidor.localPort)
            runCatching {
                s.getOutputStream().write(when (v) { 0 -> ByteArray(100_000) { 'x'.code.toByte() }; 1 -> "\n\n|||\nHOLA\n".toByteArray(); else -> "HOLA|99|Viejo||||\n".toByteArray() })
            }
            Thread.sleep(50); s.close()
        }
        val b = Telefono()
        en { b.s.buscarMesas("Ana") }
        espera("mesa") { b.s.mesas.isNotEmpty() }
        en { b.s.unirme(b.s.mesas[0]) }
        espera("pide") { a.s.fase == Fase.SOLICITUD }
    }

    @Test
    fun fusionarSoloAceptaLaUltimaJugadaDeQuienLaTrae() {
        val e4 = Mov(52, 36); val e5 = Mov(12, 28); val d5 = Mov(11, 27)
        assertEquals(listOf(e4, e5), SesionCerca.fusionar(listOf(e4), listOf(e4, e5), true))
        assertNull(SesionCerca.fusionar(listOf(e4), listOf(e4, e5), false))          // sería mi jugada, no suya
        assertNull(SesionCerca.fusionar(listOf(e4, e5), listOf(e4, d5), true))       // partidas distintas
        assertNull(SesionCerca.fusionar(listOf(e4), listOf(e4, Mov(12, 60)), true))  // ilegal
        assertNull(SesionCerca.fusionar(emptyList(), listOf(e4, e5), false))         // dos de más
    }

    @Test
    fun nombreYDatosDeBluetooth() {
        assertEquals("José Luis", limpiarNombre("  José|  Luis;\n "))
        assertTrue(limpiarNombre("abcdefghijklmnopqrstuvwxyz").length <= LARGO_NOMBRE)
        for (n in listOf("Ana", "Ñañañañañañaña", "😀😀😀😀😀😀😀", "")) {
            val d = DatosBt(1, 0xC1, 2, "a0ff09", n)
            assertTrue(d.aBytes().size <= 27)
            val v = DatosBt.deBytes(d.aBytes())!!
            assertEquals(d.copy(nombre = v.nombre), v)
            assertTrue(n.startsWith(v.nombre))
        }
        assertNull(DatosBt.deBytes(byteArrayOf(1, 2)))
        assertNotNull(GuardadaCerca.deTexto("abc;1;1;Ana;0;2|1|1|1|0||"))
    }
}
