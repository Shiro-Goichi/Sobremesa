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
    private fun jugarPartida(modo: Modo, nivel: Int, semilla: Int): EstadoDomino {
        val azar = Random(semilla)
        var e = ReglasDomino.nuevaPartida(modo, nivel, 100, azar)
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
