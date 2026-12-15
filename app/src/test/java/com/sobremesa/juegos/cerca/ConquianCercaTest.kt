package com.sobremesa.juegos.cerca

import com.sobremesa.juegos.conquian.EstadoConquian
import com.sobremesa.juegos.conquian.FaseConquian
import com.sobremesa.juegos.conquian.Jugada
import com.sobremesa.juegos.conquian.OCULTA
import com.sobremesa.juegos.conquian.ReglasConquian
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/** Hasta 4 "teléfonos" de mentira en una mesa de Conquián, con conexiones reales dentro de la computadora. */
class ConquianCercaTest {
    private val hilo = Executors.newSingleThreadScheduledExecutor()
    private val aire = Aire()

    private inner class Telefono(val nombre: String, semilla: Int = 7) {
        val red = RedPrueba(aire)
        @Volatile var guardada: GuardadaConquian? = null
        val s = SesionConquian(
            red, despachar = { hilo.execute(it) },
            programar = { ms, f -> hilo.schedule(f, ms / 50, TimeUnit.MILLISECONDS) },
            guardar = { g -> guardada = g?.aTexto()?.let { GuardadaConquian.deTexto(it)!! } },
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

    private fun mesa(gente: Int, compus: Int = 0, meta: Int = 1, cambio: Boolean = true, reloj: Boolean = false, semilla: Int = 7): List<Telefono> {
        val l = listOf("José", "Ana", "Luis", "Eva").take(gente).map { Telefono(it, semilla) }
        en { l[0].s.crearMesa("José", meta, cambio, reloj) }
        for (t in l.drop(1)) {
            en { t.s.buscarMesas(t.nombre) }
            espera("ver la mesa") { t.s.mesas.isNotEmpty() }
            en { t.s.sentarme(t.s.mesas[0]) }
            espera("que se siente ${t.nombre}") { t.s.fase == FaseDomino.SALA }
        }
        repeat(compus) { en { l[0].s.tocarSilla(l[0].s.sala.indexOf(null)) } }
        en { l[0].s.repartir() }
        espera("que repartan") { l.all { it.s.vista != null } }
        return l
    }

    /** Lo que haría una persona sencilla con lo que ve en su teléfono. */
    private fun decidir(t: Telefono): Jugada? {
        val v = t.s.vista ?: return null
        if (!t.s.puedoJugar || v.leToca != 0) return null
        val r = Random(v.tiradas.size + v.mazo.size)
        return when (v.fase) {
            FaseConquian.CAMBIO -> if (0 in t.s.cambiaron) null else Jugada.Cambio(ReglasConquian.peor(v, 0, r))
            FaseConquian.SACAR -> Jugada.Sacar
            FaseConquian.MIRAR -> ReglasConquian.mejor(v, 0, v.abierta!!.carta)?.let { Jugada.Bajar(it.deMano) } ?: Jugada.NoSirve
            FaseConquian.RECLAMO -> Jugada.Reclamo(ReglasConquian.mejor(v, 0, v.abierta!!.carta) != null)
            FaseConquian.DECIDIR -> ReglasConquian.mejor(v, 0, v.abierta!!.carta)?.let { Jugada.Bajar(it.deMano) } ?: Jugada.Soltar
            FaseConquian.TIRAR -> Jugada.Tirar(ReglasConquian.peor(v, 0, r))
            FaseConquian.PAGAR -> Jugada.Pagar(ReglasConquian.peor(v, 0, r))
            FaseConquian.FIN -> null
        }
    }

    /** Cada quien juega en su teléfono hasta que acabe la mano. [mudos]: no tocan nada. */
    private fun jugarMano(l: List<Telefono>, mudos: Set<Telefono> = emptySet(), tope: Int = 20_000) {
        var pasos = 0
        while (!en { l.all { it.s.vista?.fase == FaseConquian.FIN } }) {
            en { for (t in l - mudos) decidir(t)?.let { assertTrue("${t.nombre}: $it", t.s.hacer(it)) } }
            Thread.sleep(1)
            assertTrue("la mano no termina", ++pasos < tope)
        }
    }

    private fun cartas(e: EstadoConquian) =
        e.manos.sumOf { it.size } + e.bajadas.sumOf { j -> j.sumOf { it.size } } + e.mazo.size + e.tiradas.size + (if (e.abierta != null) 1 else 0)

    /** En lo que recibió por el cable, las manos ajenas y el mazo siempre van tapados. */
    private fun sinCartasAjenas(t: Telefono) {
        val estados = synchronized(t.red.oido) { t.red.oido.toString("UTF-8") }.lines().filter { it.startsWith("ESTADO|") }
        assertTrue(estados.isNotEmpty())
        for (linea in estados) {
            val p = linea.split("|").drop(6)
            if (p.size < 20) continue // línea a medias por un corte
            val tapada = { s: String -> s.isBlank() || s.split(" ").all { it == "$OCULTA" } }
            assertTrue(linea, tapada(p[7]))
            if (p[10] != "FIN") for (m in p[5].split(";").drop(1)) assertTrue(linea, tapada(m))
            // La carta que otro está mirando tampoco viaja
            if (p[10] == "MIRAR" && p[9] != "0") assertTrue(linea, p[11].startsWith("$OCULTA "))
        }
    }

    @Test
    fun manosCompletasCon2Con3Con4() {
        for ((gente, compus) in listOf(2 to 0, 3 to 0, 2 to 1, 4 to 0, 3 to 1)) {
            val l = mesa(gente, compus, semilla = gente * 10 + compus)
            val n = gente + compus
            assertEquals(n, en { l[1].s.vista!!.jugadores })
            jugarMano(l)
            en {
                val g = l[0].s.vista!!.ganador
                for (t in l) {
                    val v = t.s.vista!!
                    assertEquals(40, cartas(v))
                    assertTrue(t.s.sentados.none { it.falta != 0 })
                }
                // El ganador es el mismo visto desde cada lugar
                if (g >= 0) {
                    val quien = l.map { t -> t.s.vista!!.ganador.let { if (it == 0) t.nombre else t.s.sentados[it].nombre } }
                    assertEquals(1, quien.toSet().size)
                }
            }
            l.drop(1).forEach(::sinCartasAjenas)
            assertTrue(l.all { it.guardada == null }) // a una mano, ya se acabó
            en { l.forEach { it.s.salir() } }
        }
    }

    @Test
    fun aTresManosSeReparteOtraYSeGuarda() {
        val l = mesa(2, meta = 3)
        jugarMano(l)
        assertNotNull(l[0].guardada)
        assertNotNull(l[1].guardada)
        val antes = en { l[0].s.vista!!.numMano }
        en { l[1].s.siguienteMano() } // el invitado no reparte
        en { l[0].s.siguienteMano() }
        espera("la segunda mano") { l.all { it.s.vista!!.numMano == antes + 1 && it.s.vista!!.fase != FaseConquian.FIN } }
    }

    @Test
    fun conRelojLaMesaNoSeAtoraSiAlguienNoContesta() {
        val l = mesa(2, reloj = true, semilla = 3)
        jugarMano(l, mudos = setOf(l[1]))
        en { assertEquals(FaseConquian.FIN, l[1].s.vista!!.fase) }
    }

    @Test
    fun noSeValeJugarFueraDeTurnoNiDosVecesElCambio() {
        val l = mesa(2)
        en {
            val v = l[1].s.vista!!
            assertEquals(FaseConquian.CAMBIO, v.fase)
            assertFalse(l[1].s.hacer(Jugada.Sacar))
            assertTrue(l[1].s.hacer(Jugada.Cambio(v.manos[0][0])))
        }
        espera("que el anfitrión sepa que ya pasó") { l[0].s.cambiaron.size == 1 && !l[1].s.esperando }
        en {
            assertTrue(0 in l[1].s.cambiaron)
            assertFalse(l[1].s.hacer(Jugada.Cambio(l[1].s.vista!!.manos[0][1])))
            assertEquals(FaseConquian.CAMBIO, l[0].s.vista!!.fase)
        }
        en { assertTrue(l[0].s.hacer(Jugada.Cambio(l[0].s.vista!!.manos[0][0]))) }
        espera("que se pasen las cartas") { l.all { it.s.vista!!.fase == FaseConquian.SACAR } }
    }

    @Test
    fun siSeCortaRecuperaSuLugarYSusCartas() {
        val l = mesa(2, cambio = false)
        val mano = en { l[1].s.vista!!.manos[0].sorted() }
        l[1].red.cable!!.close()
        espera("que el anfitrión note que falta") { l[0].s.faltaAlguien }
        en { assertNull(decidir(l[0])) }
        espera("que vuelva solo") { l[1].s.conectado && !l[0].s.faltaAlguien }
        en { assertEquals(mano, l[1].s.vista!!.manos[0].sorted()) }
        jugarMano(l)
    }

    @Test
    fun guardadaSeLee() {
        val g = GuardadaConquian("a".repeat(32), false, "Ana", "b".repeat(32))
        assertEquals(g, GuardadaConquian.deTexto(g.aTexto()))
        assertNull(GuardadaConquian.deTexto("basura"))
    }
}
