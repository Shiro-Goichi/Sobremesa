package com.sobremesa.juegos.solitario

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PistaTest {

    // Atajo para escribir cartas: "10C" = 10 de corazones (P picas, C corazones, D diamantes, T tréboles)
    private fun c(t: String, arriba: Boolean = true): Carta {
        val valor = when (val v = t.dropLast(1)) { "A" -> 1; "J" -> 11; "Q" -> 12; "K" -> 13; else -> v.toInt() }
        val palo = when (t.last()) { 'P' -> Palo.PICAS; 'C' -> Palo.CORAZONES; 'D' -> Palo.DIAMANTES; else -> Palo.TREBOLES }
        return Carta(valor, palo, arriba)
    }
    private fun pila(vararg t: String) = t.map { c(it) }
    private fun base(palo: Char, hasta: Int) = (1..hasta).map { c("${it}$palo") }

    /** La partida del video del 2026-12-09: la pista decía "voltea el mazo" sin parar. */
    private fun partidaDelVideo(): Estado = Estado(
        mazo = listOf(c("9T", false)),
        descarte = emptyList(),
        bases = listOf(base('P', 3), base('C', 5), base('D', 3), base('T', 6)),
        columnas = listOf(
            pila("KC", "QT", "JD", "10T", "9D", "8T", "7D", "6P", "5D"),
            pila("KT", "QD", "JP", "10D", "9P", "8D", "7T", "6C", "5P"),
            pila("QC", "JT"),
            pila("8C", "7P"),
            emptyList(),
            pila("KD", "QP", "JC", "10P", "9C"),
            listOf("4P", "8P", "KP", "10C", "4D", "6D").map { c(it, false) } + c("7C"),
        ),
        robar3 = false,
    )

    @Test
    fun laPartidaDelVideoTiene52Cartas() {
        val e = partidaDelVideo()
        val todas = e.mazo + e.descarte + e.bases.flatten() + e.columnas.flatten()
        assertEquals(52, todas.map { it.id }.toSet().size)
    }

    @Test
    fun pistaDelVideoMueve6y5SobreEl7() {
        val e = partidaDelVideo()
        val j = Reglas.pista(e)
        // Mover 6♥ 5♠ (columna 2) sobre el 7♠ (columna 4) libera el 7♣ para su base
        assertEquals(Jugada(Lugar.Columna(1, 7), Lugar.Columna(3)), j)
        assertFalse(Reglas.sinJugadas(e))
    }

    @Test
    fun pistaNoSeAtoraEnPartidasAlAzar() {
        // En partidas recién repartidas la búsqueda debe terminar y dar algo
        repeat(20) { semilla ->
            val e = Reglas.nueva(robar3 = semilla % 2 == 0, azar = Random(semilla))
            val inicio = System.currentTimeMillis()
            Reglas.pista(e)
            val ms = System.currentTimeMillis() - inicio
            assertTrue("semilla $semilla tardó $ms ms", ms < 3000)
        }
    }
}
