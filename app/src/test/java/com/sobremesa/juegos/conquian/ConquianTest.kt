package com.sobremesa.juegos.conquian

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ConquianTest {

    /** Las 40 cartas siguen ahí, sin repetirse, y todo lo bajado son juegos válidos. */
    private fun revisar(e: EstadoConquian) {
        val todas = e.manos.flatten() + e.bajadas.flatten().flatten() + e.mazo + e.tiradas + listOfNotNull(e.abierta?.carta)
        assertEquals(40, todas.size)
        assertEquals(40, todas.toSet().size)
        e.bajadas.flatten().forEach { assertNotNull("juego malo $it", ReglasConquian.agrupar(it)) }
        e.manos.indices.forEach { j -> assertTrue(e.manos[j].size + e.bajadas[j].sumOf { it.size } <= 9) }
    }

    /** Juega una partida entera con la computadora en todos los lugares. */
    private fun jugar(op: OpcionesConquian, semilla: Int): Pair<EstadoConquian, Int> {
        val azar = Random(semilla)
        var e = ReglasConquian.nuevaPartida(op, semilla % 4, azar)
        var pasos = 0
        var manos = 0
        while (!e.terminada) {
            revisar(e)
            // Guardar y leer da lo mismo (sin los globos, que no se guardan)
            assertEquals(e.copy(avisos = List(e.jugadores) { "" }), GuardadoConquian.deTexto(GuardadoConquian.aTexto(e)))
            e = if (e.fase == FaseConquian.FIN) { manos++; ReglasConquian.siguienteMano(e, azar) } else ReglasConquian.avanzar(e, azar)!!
            assertTrue("no termina", ++pasos < 20_000)
        }
        if (e.ganador >= 0) assertEquals(9, e.bajadas[e.ganador].sumOf { it.size })
        return e to manos
    }

    @Test
    fun partidasCompletasCon2Con3YConLaBasura() {
        for (n in 2..4) for (meta in listOf(1, 3)) repeat(40) { s ->
            val (e, _) = jugar(OpcionesConquian(n, meta, s % 2 == 0, s % 3 != 0), s)
            if (meta == 3) assertEquals(3, e.victorias.max())
        }
    }

    @Test
    fun laBasuraEntraConLas8PrimerasTiradas() {
        var entro = 0
        repeat(60) { s ->
            val azar = Random(s)
            var e = ReglasConquian.nuevaPartida(OpcionesConquian(4, 1, true, true), s % 4, azar)
            val quien = e.espera
            assertTrue(e.manos[quien].isEmpty())
            assertEquals(40 - 24, e.mazo.size)
            while (e.fase != FaseConquian.FIN && e.espera >= 0) {
                val antes = e.tiradas
                e = ReglasConquian.avanzar(e, azar)!!
                if (e.espera < 0) {
                    entro++
                    assertEquals((antes + e.manos[quien]).toSet().size, antes.size + 1)
                    assertEquals(8, e.manos[quien].size)
                    assertTrue(e.manos[quien].toSet().containsAll(antes))
                }
            }
        }
        assertTrue(entro > 20)
    }

    @Test
    fun juegosValidosYNoValidos() {
        fun c(n: Int, palo: Int) = palo * 10 + n
        assertNotNull(ReglasConquian.agrupar(listOf(c(4, 0), c(4, 1), c(4, 3))))           // tres cincos
        assertNotNull(ReglasConquian.agrupar(listOf(c(5, 2), c(6, 2), c(7, 2))))           // 6, 7 y sota de espadas
        assertNull(ReglasConquian.agrupar(listOf(c(9, 0), c(0, 1), c(1, 1))))              // rey y as no se unen
        assertNull(ReglasConquian.agrupar(listOf(c(1, 0), c(2, 0), c(4, 0))))              // salteadas
        assertNull(ReglasConquian.agrupar(listOf(c(1, 0), c(1, 1))))                        // solo dos
        // Siete cartas que solo se parten de una forma: corrida de 4 y tercia que usa la que sobra
        val l = listOf(c(0, 0), c(1, 0), c(2, 0), c(3, 0), c(3, 1), c(3, 2), c(3, 3))
        assertEquals(2, ReglasConquian.agrupar(l)!!.size)
    }

    @Test
    fun laCartaObligadaNoSePuedePasarYLaMesaNoVaALaMano() {
        val op = OpcionesConquian(2, 1, false, true)
        val e = EstadoConquian(
            op, listOf(listOf(15, 25, 36, 37, 38), (16..22).toList() - 17), listOf(listOf(listOf(0, 1, 2)), emptyList()),
            (23..35).toList() + (39..39).toList() + listOf(17, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14), emptyList(), 0, FaseConquian.OFERTA,
            abierta = Abierta(3, 1, false), fila = listOf(0), victorias = listOf(0, 0),
        )
        assertTrue(ReglasConquian.esObligada(e, 0))
        assertNull(ReglasConquian.pasar(e))
        val b = ReglasConquian.bajar(e, emptyList())!!
        assertEquals(listOf(listOf(0, 1, 2, 3)), b.bajadas[0])
        assertEquals(e.manos[0], b.manos[0])
        assertEquals(FaseConquian.TIRAR, b.fase)
        // No se puede bajar con cartas que no forman juego
        assertNull(ReglasConquian.bajar(e, listOf(36)))
        // Sin la regla, sí se puede pasar
        assertNotNull(ReglasConquian.pasar(e.copy(op = op.copy(obligada = false))))
    }

    @Test
    fun juegoAvisaUnaVezAlTerminar() {
        repeat(20) { s ->
            val azar = Random(s)
            val avisos = mutableListOf<Int>()
            var guardado: EstadoConquian? = null
            val j = JuegoConquian(ReglasConquian.nuevaPartida(OpcionesConquian(3, 3, true, true), 0, azar), { guardado = it }, { avisos += it })
            var pasos = 0
            while (!j.estado.terminada) {
                if (j.estado.fase == FaseConquian.FIN) j.siguienteMano() else assertTrue(j.poner(ReglasConquian.avanzar(j.estado, azar)))
                assertTrue(++pasos < 20_000)
            }
            assertEquals(listOf(j.estado.ganador), avisos)
            assertNull(guardado)
        }
    }
}
