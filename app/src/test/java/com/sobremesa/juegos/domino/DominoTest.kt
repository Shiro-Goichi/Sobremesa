package com.sobremesa.juegos.domino

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DominoTest {

    /** Todas las fichas siguen ahí: en manos, montón y mesa, sin repetirse. */
    private fun revisarFichas(e: EstadoDomino) {
        val todas = e.manos.flatten() + e.monton + e.cadena.map { it.f }
        assertEquals(28, todas.size)
        assertEquals(28, todas.toSet().size)
        // La cadena está bien unida
        e.cadena.zipWithNext().forEach { (a, b) -> assertEquals(a.der, b.izq) }
    }

    /** Juega una partida completa con la computadora en todos los lugares. */
    private fun jugarPartida(modo: Modo, nivel: Int, semilla: Int, jugadores: Int = 3): EstadoDomino {
        val azar = Random(semilla)
        var e = ReglasDomino.nuevaPartida(modo, nivel, 100, azar, jugadores)
        var pasos = 0
        while (e.ganadorPartida == null) {
            revisarFichas(e)
            // Guardar y leer debe dar lo mismo (sin los globos, que no se guardan)
            val leido = GuardadoDomino.deTexto(GuardadoDomino.aTexto(e))
            assertEquals(e.copy(avisos = List(e.jugadores) { "" }), leido)
            e = if (e.resultado != null) ReglasDomino.siguienteMano(e, azar)
            else ReglasDomino.aplicar(e, ReglasDomino.decidir(e, azar = azar))
                ?: error("La computadora eligió algo que no se puede")
            pasos++
            assertTrue("la partida no termina", pasos < 5000)
        }
        return e
    }

    @Test
    fun partidasCompletasUnoContraUno() {
        repeat(30) { s -> jugarPartida(Modo.UNO, s % 3, s) }
    }

    @Test
    fun partidasCompletasEnParejas() {
        repeat(30) { s -> jugarPartida(Modo.PAREJAS, s % 3, s) }
    }

    @Test
    fun partidasCompletasCadaQuienParaSi() {
        for (n in 2..4) repeat(20) { s ->
            val e = jugarPartida(Modo.LIBRE, s % 3, s, n)
            assertEquals(n, e.puntos.size)
            assertTrue(e.puntos[e.ganadorPartida!!] >= 100)
        }
    }

    @Test
    fun conTresElGanadorSeLlevaLoDeLosOtrosDosYElTranqueEmpatadoNoSuma() {
        val base = EstadoDomino(
            modo = Modo.LIBRE, nivel = 1, meta = 100,
            manos = listOf(listOf(Ficha(2, 3)), listOf(Ficha(5, 6)), listOf(Ficha(4, 4))), monton = emptyList(),
            cadena = listOf(Puesta(Ficha(1, 2), 1, 2)), turno = 0, noTiene = List(3) { emptySet() },
            puntos = listOf(5, 0, 0), manosGanadas = listOf(0, 0, 0),
        )
        assertEquals(listOf(24, 0, 0), ReglasDomino.jugar(base, Ficha(2, 3), Lado.DER)!!.puntos)
        // Nadie puede: los dos de menos puntos están iguales
        var e = base.copy(manos = listOf(listOf(Ficha(3, 5)), listOf(Ficha(5, 6)), listOf(Ficha(4, 4))))
        repeat(3) { e = ReglasDomino.aplicar(e, Accion.Pasar)!! }
        assertEquals(-1, e.resultado!!.ganador)
        assertEquals(listOf(5, 0, 0), e.puntos)
    }

    /** Igual que la pantalla: JuegoDomino debe avisar UNA vez al terminar cada partida. */
    @Test
    fun juegoAvisaAlTerminarLaPartida() {
        for (meta in listOf(0, 100)) for (modo in Modo.values()) repeat(10) { s ->
            val azar = Random(s)
            val avisos = mutableListOf<Int>()
            var guardado: EstadoDomino? = null
            val juego = JuegoDomino(ReglasDomino.nuevaPartida(modo, s % 3, meta, azar), { guardado = it }, { avisos += it })
            var pasos = 0
            while (juego.estado.ganadorPartida == null) {
                val e = juego.estado
                if (e.resultado != null) juego.siguienteMano()
                else assertTrue(juego.hacer(ReglasDomino.decidir(e, azar = azar)))
                assertTrue(++pasos < 5000)
            }
            assertEquals("meta=$meta modo=$modo s=$s", listOf(juego.estado.ganadorPartida), avisos)
            assertNull(guardado)
        }
    }

    @Test
    fun laPrimeraManoSaleConLaMulaMasAlta() {
        repeat(20) { s ->
            val e = ReglasDomino.nuevaPartida(Modo.PAREJAS, 1, 100, Random(s))
            // En parejas se reparten las 28: alguien tiene la mula de seis
            assertEquals(Ficha(6, 6), e.salida)
            assertTrue(Ficha(6, 6) in e.manos[e.turno])
        }
    }

    @Test
    fun noSePuedeJugarUnaFichaQueNoCabe() {
        val e = ReglasDomino.nuevaPartida(Modo.UNO, 1, 100, Random(1))
        val otra = e.manos[e.turno].first { it != e.salida }
        assertNull(ReglasDomino.jugar(e, otra, Lado.DER))
        assertNotNull(ReglasDomino.jugar(e, e.salida!!, Lado.DER))
    }

    @Test
    fun alDominarSeSumanLosPuntosDelRival() {
        // Mano armada: tú tienes una sola ficha que cabe; la compu se queda con 6|5 y 4|4
        val e = EstadoDomino(
            modo = Modo.UNO, nivel = 1, meta = 100,
            manos = listOf(listOf(Ficha(2, 3)), listOf(Ficha(5, 6), Ficha(4, 4))),
            monton = emptyList(),
            cadena = listOf(Puesta(Ficha(1, 2), 1, 2)),
            turno = 0, noTiene = listOf(emptySet(), emptySet()),
        )
        val fin = ReglasDomino.jugar(e, Ficha(2, 3), Lado.DER)!!
        assertEquals(ResultadoMano(0, 19, false, 0), fin.resultado)
        assertEquals(listOf(19, 0), fin.puntos)
    }
}
