package com.sobremesa.juegos.cerca

import com.sobremesa.juegos.domino.Accion
import com.sobremesa.juegos.domino.Modo
import com.sobremesa.juegos.domino.ReglasDomino
import com.sobremesa.juegos.domino.TAPADA
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Hasta 4 "teléfonos" de mentira en una mesa de dominó, con conexiones reales dentro de la computadora. */
class DominoCercaTest {
    private val hilo = Executors.newSingleThreadScheduledExecutor()
    private val aire = Aire()

    private inner class Telefono(val nombre: String, semilla: Int = 7) {
        val red = RedPrueba(aire)
        @Volatile var guardada: GuardadaDomino? = null
        val s = SesionDomino(
            red, despachar = { hilo.execute(it) },
            programar = { ms, f -> hilo.schedule(f, ms / 50, TimeUnit.MILLISECONDS) },
            guardar = { g -> guardada = g?.aTexto()?.let { GuardadaDomino.deTexto(it)!! } },
            latido = 100, paciencia = 1_500, azar = Random(semilla),
        )
    }

    private fun <T> en(f: () -> T): T = hilo.submit(Callable { f() }).get(5, TimeUnit.SECONDS)
    private fun espera(que: String, f: () -> Boolean) {
        repeat(2_000) { if (en(f)) return; Thread.sleep(5) }
        throw AssertionError("Nunca pasó: $que")
    }

    @After
    fun cerrar() { hilo.shutdownNow(); aire.cerrar() }

    private fun mesa(gente: Int, parejas: Boolean = false, a100: Boolean = false, compus: Int = 0, semilla: Int = 7): List<Telefono> {
        val l = listOf("José", "Ana", "Luis", "Eva").take(gente).map { Telefono(it, semilla) }
        en { l[0].s.crearMesa("José", parejas, a100, 1) }
        for (t in l.drop(1)) sentar(t)
        repeat(compus) { en { l[0].s.tocarSilla(l[0].s.sala.indexOf(null)) } }
        return l
    }

    private fun sentar(t: Telefono) {
        en { t.s.buscarMesas(t.nombre) }
        espera("ver la mesa") { t.s.mesas.isNotEmpty() }
        en { t.s.sentarme(t.s.mesas[0]) }
        espera("que se siente ${t.nombre}") { t.s.fase == FaseDomino.SALA }
    }

    private fun repartir(l: List<Telefono>) {
        en { l[0].s.repartir() }
        espera("que repartan") { l.all { it.s.vista != null } }
    }

    /** Cada quien juega su turno en su teléfono hasta que acabe la mano. */
    private fun jugarMano(l: List<Telefono>, tope: Int = 4_000) {
        var pasos = 0
        while (!en { l.all { it.s.vista?.resultado != null } }) {
            en { l.firstOrNull { it.s.miTurno }?.let { t -> assertTrue(t.s.hacer(ReglasDomino.decidir(t.s.vista!!))) } }
            Thread.sleep(1)
            assertTrue("la mano no termina", ++pasos < tope)
        }
    }

    /** En lo que recibió por el cable, las fichas ajenas y las del montón siempre van tapadas. */
    private fun sinFichasAjenas(t: Telefono) {
        val estados = synchronized(t.red.oido) { t.red.oido.toString("UTF-8") }.lines().filter { it.startsWith("ESTADO|") }
        assertTrue(estados.isNotEmpty())
        for (linea in estados) {
            val c = linea.split("|").drop(6)
            if (c.size < 14) continue // línea a medias por un corte
            if (c[9].isNotEmpty()) assertTrue(c[9].split(" ").all { it == "xx" })
            if (c[13].isEmpty()) for (m in c[11].split(";").drop(1)) assertTrue(linea, m.split(" ").all { it == "xx" })
            // Tampoco se avisa quién tiene la mula que sale
            if (c[3] != "0") assertEquals("", c[5])
        }
    }

    @Test
    fun manosCompletasCon2Con3Con4YEnParejas() {
        for ((gente, parejas) in listOf(2 to false, 3 to false, 4 to false, 4 to true)) {
            val l = mesa(gente, parejas)
            repartir(l)
            assertEquals(if (parejas) Modo.PAREJAS else Modo.LIBRE, en { l[1 % gente].s.vista!!.modo })
            jugarMano(l)
            en {
                val ref = l[0].s.vista!!
                for (t in l) {
                    val v = t.s.vista!!
                    assertEquals(ref.cadena, v.cadena)
                    assertEquals(ref.puntos.sorted(), v.puntos.sorted())
                    assertEquals(28, v.manos.sumOf { it.size } + v.monton.size + v.cadena.size)
                    assertTrue(t.s.sentados.none { it.falta != 0 })
                }
                // El ganador es el mismo visto desde cada lugar
                if (!parejas && ref.resultado!!.ganador >= 0) {
                    val quien = l.map { t -> t.s.vista!!.resultado!!.ganador.let { if (it == 0) t.nombre else t.s.sentados[it].nombre } }
                    assertEquals(1, quien.toSet().size)
                }
                if (parejas && ref.resultado!!.ganador >= 0) assertEquals(2, l.count { it.s.vista!!.resultado!!.ganador == 0 })
            }
            l.drop(1).forEach(::sinFichasAjenas)
            assertTrue(l.all { it.guardada == null }) // a una mano, ya se acabó
            en { l.forEach { it.s.salir() } }
        }
    }

    @Test
    fun partidaA100ConVariasManosYLuegoOtra() {
        val l = mesa(3, a100 = true)
        repartir(l)
        var manos = 0
        while (true) {
            jugarMano(l)
            assertTrue(++manos < 40)
            if (en { l[0].s.vista!!.ganadorPartida != null }) break
            espera("que guarden") { l.all { it.guardada != null } }
            // Un invitado no puede repartir
            en { l[1].s.siguienteMano(); assertNotNull(l[1].s.vista!!.resultado) }
            en { l[0].s.siguienteMano() }
            espera("otra mano") { l.all { it.s.vista!!.resultado == null } }
            assertTrue(en { l.all { it.s.vista!!.numMano == manos + 1 } })
        }
        espera("que se borre lo guardado") { l.all { it.guardada == null } }
        en { l[0].s.otraPartida() }
        espera("partida nueva") { l.all { t -> t.s.vista!!.let { it.resultado == null && it.puntos == listOf(0, 0, 0) } } }
        jugarMano(l)
    }

    @Test
    fun laSalaSeLlenaYLaCompuCompletaLasParejas() {
        val l = mesa(2)
        val (a, b) = l
        assertEquals(2, en { b.s.miSilla }) // el primero que llega, enfrente
        assertTrue(en { a.s.puedeRepartir })
        en { a.s.cambiarParejas(true) }
        assertFalse(en { a.s.puedeRepartir })
        en { a.s.tocarSilla(1); a.s.tocarSilla(3); a.s.tocarSilla(2) } // la 2 es de una persona: no se quita así
        espera("que lo vea el invitado") { b.s.parejas && b.s.sala.all { it != null } }
        assertEquals(listOf("Compu", "Compu 2"), en { b.s.sala.filter { it!!.compu }.map { it!!.nombre } })
        // Ya no cabe nadie
        val c = Telefono("Colado")
        en { c.s.buscarMesas("Colado") }
        espera("mesa llena") { c.s.mesas.firstOrNull()?.let { MesaDomino.deNumero(it.color) } == MesaDomino(true, false, 4, false) }
        en { c.s.sentarme(c.s.mesas[0]) }
        espera("que lo rechacen") { c.s.fase == FaseDomino.BUSCANDO && c.s.aviso != null }
        // Cambiar de compañero mueve a todos un lugar
        en { a.s.cambiarCompa() }
        espera("otro lugar") { b.s.miSilla == 1 }
        repartir(l)
        jugarMano(l)
        sinFichasAjenas(b)
    }

    @Test
    fun quitarALevantarseEnLaSala() {
        val l = mesa(3)
        en { l[2].s.salir() }
        espera("que se levante") { l[0].s.sala.count { it != null } == 2 && l[1].s.sala.count { it != null } == 2 }
        en { l[0].s.levantar(l[1].s.miSilla) }
        espera("que lo quiten") { l[1].s.fase == FaseDomino.BUSCANDO && l[1].s.aviso != null }
        assertEquals(1, en { l[0].s.sala.count { it != null } })
        sentar(l[1])
        en { l[0].s.salir() }
        espera("que se quede sin mesa") { l[1].s.fase == FaseDomino.BUSCANDO }
    }

    @Test
    fun siUnoPierdeLaSenialLosDemasEsperanYRecuperaSusFichas() {
        val l = mesa(3)
        repartir(l)
        val antes = en { l[1].s.vista!!.manos[0].toSet() }
        aire.hayRed = false
        l[1].red.cable!!.close()
        espera("que noten que falta") { l[0].s.faltaAlguien && l[2].s.faltaAlguien && !l[1].s.conectado }
        // Nadie puede jugar mientras falta, pero los otros dos siguen conectados
        assertTrue(en { l.none { it.s.miTurno } }); assertTrue(en { l[2].s.conectado })
        aire.volver()
        espera("que vuelva") { l[1].s.conectado && l.none { it.s.faltaAlguien } }
        assertEquals(antes, en { l[1].s.vista!!.manos[0].toSet() })
        jugarMano(l)
        l.drop(1).forEach(::sinFichasAjenas)
    }

    @Test
    fun laCompuJuegaPorElQueFaltaYAlVolverSigueEl() {
        val l = mesa(3)
        repartir(l)
        en { l[1].s.salir() }
        espera("que se levante") { l[0].s.sentados.any { it.falta == 2 } }
        en { l[0].s.ponerCompu() }
        espera("que siga") { !l[2].s.faltaAlguien && l[2].s.sentados.count { it.compu } == 1 }
        val guardada = l[1].guardada!!
        assertFalse(guardada.anfitrion); assertNull(guardada.estado)
        // Juegan un par de turnos sin Ana
        repeat(60) { en { listOf(l[0], l[2]).firstOrNull { it.s.miTurno && l[0].s.vista!!.cadena.size < 4 }?.let { t -> t.s.hacer(ReglasDomino.decidir(t.s.vista!!)) } }; Thread.sleep(3) }
        assertNull(en { l[0].s.vista!!.resultado })
        // Ana vuelve a su lugar desde otra sesión
        val ana = Telefono("Ana")
        en { ana.s.seguirGuardada("Ana", guardada) }
        espera("que vuelva Ana") { ana.s.conectado && l[0].s.sentados.none { it.compu } }
        jugarMano(listOf(l[0], ana, l[2]))
        sinFichasAjenas(ana)
    }

    @Test
    fun guardarYSeguirOtroDiaTodos() {
        val l = mesa(3, a100 = true, compus = 1)
        repartir(l)
        espera("que guarden") { l.all { it.guardada != null } }
        en { l[0].s.salir() }
        espera("que avise") { l[1].s.duenioSalio && l[2].s.duenioSalio }
        val manos = l.map { t -> t.guardada!! }
        en { l.forEach { it.s.salir() } }
        val otros = l.map { Telefono(it.nombre) }
        // Primero regresan los invitados y al final quien puso la mesa
        en { otros[1].s.seguirGuardada("Ana", manos[1]); otros[2].s.seguirGuardada("Luis", manos[2]) }
        en { otros[0].s.seguirGuardada("José", manos[0]) }
        assertTrue(en { otros[0].s.faltaAlguien })
        espera("que estén todos") { otros.drop(1).all { it.s.conectado } && otros.none { it.s.faltaAlguien } }
        assertEquals(4, en { otros[1].s.sentados.size })
        jugarMano(otros)
    }

    @Test
    fun unTramposoNoPuedeJugarPorOtroNiQuitarleElLugar() {
        val a = Telefono("José")
        en { a.s.crearMesa("José", false, false, 1) }
        val b = Telefono("Ana")
        sentar(b)
        val puerto = aire.mesas[0].servidor.localPort
        val x = Socket(InetAddress.getLoopbackAddress(), puerto)
        fun manda(s: Socket, t: String) { s.getOutputStream().write((t + "\n").toByteArray()); s.getOutputStream().flush() }
        manda(x, "HOLA|$VERSION_DOMINO|Tram;po|${"a".repeat(32)}|")
        espera("se sienta") { a.s.sala.count { it != null } == 3 }
        en { a.s.repartir() }
        espera("reparten") { b.s.vista != null }
        val cadena = en { a.s.vista!!.cadena }
        val turno = en { a.s.vista!!.turno }
        // Prueba todas las fichas, y robar o pasar, sin que le toque o sin tenerlas
        for (p in 0..3) { manda(x, "HACE|$p|ROBA"); manda(x, "HACE|$p|PASA") }
        manda(x, "HACE|1|99D"); manda(x, "HACE|1|"); manda(x, "SALUDO|999"); manda(x, "HACE"); manda(x, "|||")
        Thread.sleep(80)
        assertEquals(cadena, en { a.s.vista!!.cadena }); assertEquals(turno, en { a.s.vista!!.turno })
        // Alguien que sabe de la mesa, pero no la llave de Ana, no puede tomar su lugar
        val y = Socket(InetAddress.getLoopbackAddress(), puerto)
        val id = a.guardada!!.id
        manda(y, "HOLA|$VERSION_DOMINO|Ana|${"b".repeat(32)}|$id")
        // Se salta los "sigo aquí" que la mesa manda cada rato
        val lector = y.getInputStream().bufferedReader()
        var r = lector.readLine()
        while (r == "VIVO") r = lector.readLine()
        assertEquals("NO|distinta", r)
        assertTrue(en { b.s.conectado })
        // La llave de los demás no se le manda a nadie
        val llave = b.guardada!!.llave
        assertFalse(synchronized(b.red.oido) { b.red.oido.toString("UTF-8") }.contains(llave))
        x.close(); y.close()
    }

    @Test
    fun unAnfitrionConDatosRarosNoTumbaAlInvitado() {
        val a = Telefono("José")
        en { a.s.crearMesa("José", false, false, 1) }
        val b = Telefono("Ana")
        sentar(b)
        repartir(listOf(a, b))
        val buena = synchronized(b.red.oido) { b.red.oido.toString("UTF-8") }.lines().last { it.startsWith("ESTADO|") }.split("|")
        // Un anfitrión de mentira que contesta cosas mal hechas
        val s = java.net.ServerSocket(0, 5, InetAddress.getLoopbackAddress())
        val malas = listOf(
            "ESTADO", "ESTADO|||||", "SALA|x|9", "SALA|${"c".repeat(32)}|2|0|0|;;;;;;", "DICE|99|99", "DICE|a|b", "NADA", "",
            buena.mapIndexed { i, c -> if (i == 3) "Solo~0~0" else c }.joinToString("|"),
            buena.mapIndexed { i, c -> if (i == 9) "77" else c }.joinToString("|"),
            buena.mapIndexed { i, c -> if (i == 16) "6666 6666" else c }.joinToString("|"),
            buena.mapIndexed { i, c -> if (i == 17) "99 01;xx" else c }.joinToString("|"),
        )
        Thread {
            val c = s.accept()
            c.getOutputStream().write((malas.joinToString("\n") + "\n").toByteArray()); c.getOutputStream().flush()
        }.start()
        val c = Telefono("Eva")
        en { c.s.buscarMesas("Eva"); c.s.sentarme(MesaVista("abcdef", "Malo", 8, VERSION_DOMINO, true, s.localPort)) }
        Thread.sleep(200)
        assertNull(en { c.s.vista })
        assertNotEquals(FaseDomino.JUGANDO, en { c.s.fase })
        en { c.s.cancelar() }
        s.close()
    }

    @Test
    fun laMesaCabeEnUnNumeroYLasFichasDeLaVistaVanTapadas() {
        for (n in 1..4) for (p in listOf(true, false)) for (m in listOf(true, false)) for (j in listOf(true, false)) {
            val d = MesaDomino(p, m, n, j)
            assertTrue(d.aNumero() in 0..127)
            assertEquals(d, MesaDomino.deNumero(d.aNumero()))
        }
        val e = ReglasDomino.nuevaPartida(Modo.LIBRE, 1, 100, Random(3), 3)
        for (k in 0..2) {
            val v = e.vistaDe(k)
            assertEquals(e.manos[k], v.manos[0])
            assertTrue((v.manos.drop(1).flatten() + v.monton).all { it == TAPADA })
            assertEquals(e.turno == k, v.turno == 0)
        }
        assertNull(ReglasDomino.aplicar(e.vistaDe((e.turno + 1) % 3), Accion.Pasar))
    }
}
