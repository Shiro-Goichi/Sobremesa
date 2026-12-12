package com.sobremesa.juegos.ajedrez

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AjedrezTest {

    /** Lee una posición en notación FEN (solo para las pruebas). */
    private fun fen(s: String): Pos {
        val c = s.split(" ")
        val t = IntArray(64)
        var i = 0
        val tipos = mapOf('p' to PEON, 'n' to CABALLO, 'b' to ALFIL, 'r' to TORRE, 'q' to DAMA, 'k' to REY)
        for (ch in c[0]) when {
            ch == '/' -> {}
            ch.isDigit() -> i += ch - '0'
            else -> { val v = tipos.getValue(ch.lowercaseChar()); t[i++] = if (ch.isUpperCase()) v else -v }
        }
        var enr = 0
        if ('K' in c[2]) enr = enr or 1
        if ('Q' in c[2]) enr = enr or 2
        if ('k' in c[2]) enr = enr or 4
        if ('q' in c[2]) enr = enr or 8
        val alPaso = if (c[3] == "-") -1 else (8 - (c[3][1] - '0')) * 8 + (c[3][0] - 'a')
        return Pos(t, c[1] == "w", enr, alPaso, 0, 1)
    }

    /** Cuenta todas las partidas posibles hasta cierta profundidad (prueba clásica de reglas). */
    private fun perft(p: Pos, prof: Int): Long {
        if (prof == 0) return 1
        val l = ReglasAjedrez.legales(p)
        if (prof == 1) return l.size.toLong()
        return l.sumOf { perft(ReglasAjedrez.hacer(p, it), prof - 1) }
    }

    @Test
    fun perftPosicionInicial() {
        val p = Pos.inicial()
        assertEquals(20L, perft(p, 1))
        assertEquals(400L, perft(p, 2))
        assertEquals(8902L, perft(p, 3))
        assertEquals(197281L, perft(p, 4))
    }

    @Test
    fun perftKiwipete() {
        // Posición famosa con enroques, al paso y coronaciones
        val p = fen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq -")
        assertEquals(48L, perft(p, 1))
        assertEquals(2039L, perft(p, 2))
        assertEquals(97862L, perft(p, 3))
    }

    @Test
    fun perftFinalDeTorre() {
        val p = fen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - -")
        assertEquals(14L, perft(p, 1))
        assertEquals(191L, perft(p, 2))
        assertEquals(2812L, perft(p, 3))
        assertEquals(43238L, perft(p, 4))
    }

    @Test
    fun perftCoronaciones() {
        val p = fen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq -")
        assertEquals(6L, perft(p, 1))
        assertEquals(264L, perft(p, 2))
        assertEquals(9467L, perft(p, 3))
    }

    @Test
    fun mateDelPastor() {
        var p = Pos.inicial()
        val juego = listOf("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7")
        val claves = mutableListOf(p.clave)
        for (j in juego) {
            val de = (8 - (j[1] - '0')) * 8 + (j[0] - 'a')
            val a = (8 - (j[3] - '0')) * 8 + (j[2] - 'a')
            val m = ReglasAjedrez.legales(p).first { it.de == de && it.a == a }
            if (j == "h5f7") assertEquals("Dxf7#", ReglasAjedrez.notacion(p, m))
            p = ReglasAjedrez.hacer(p, m)
            claves += p.clave
        }
        assertEquals(Final(1, "Jaque mate"), ReglasAjedrez.final(p, claves))
    }

    @Test
    fun reyAhogadoEsTablas() {
        val p = fen("7k/5Q2/6K1/8/8/8/8/8 b - -")
        assertEquals(0, ReglasAjedrez.final(p, listOf(p.clave))!!.ganador)
    }

    @Test
    fun laCompuVeElMateEnUno() {
        // Las blancas dan mate con la torre en la 8ª
        val p = fen("6k1/5ppp/8/8/8/8/8/R5K1 w - -")
        val m = CompuAjedrez.elegir(p, 2)!!
        assertEquals(Mov(56, 0), m)
        // El nivel medio también lo ve
        assertEquals(Mov(56, 0), CompuAjedrez.elegir(p, 1, Random(1)))
    }

    @Test
    fun guardarYLeer() {
        var p = Pos.inicial()
        val movs = mutableListOf<Mov>()
        val azar = Random(5)
        repeat(30) {
            val m = ReglasAjedrez.legales(p).random(azar)
            movs += m
            p = ReglasAjedrez.hacer(p, m)
        }
        val partida = PartidaAjedrez(CONTRA_COMPU, 2, false, true, movs, 321, null)
        assertEquals(partida, GuardadoAjedrez.deTexto(GuardadoAjedrez.aTexto(partida)))
        val fin = partida.copy(final = Final(-1, "Rendición"))
        assertEquals(fin, GuardadoAjedrez.deTexto(GuardadoAjedrez.aTexto(fin)))
    }

    /** Juega compu contra compu usando JuegoAjedrez, igual que la pantalla, hasta que termine. */
    @Test
    fun partidasCompletasEntreCompus() {
        repeat(4) { s ->
            val azar = Random(s)
            var guardada: PartidaAjedrez? = null
            var terminada: PartidaAjedrez? = null
            val juego = JuegoAjedrez(PartidaAjedrez(DOS_JUGADORES), { guardada = it }, { terminada = it })
            var jugadas = 0
            while (!juego.terminada && jugadas < 400) {
                val m = CompuAjedrez.elegir(juego.pos, 0, azar)
                assertNotNull(m)
                assertTrue(m in ReglasAjedrez.legales(juego.pos))
                juego.jugar(m!!)
                jugadas++
            }
            if (!juego.terminada) juego.tablas()
            assertNotNull(terminada)
            assertNull(guardada)
        }
    }

    @Test
    fun laCompuDificilNoTardaDemasiado() {
        var p = fen("r1bqkb1r/pppp1ppp/2n2n2/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq -")
        val inicio = System.currentTimeMillis()
        val m = CompuAjedrez.elegir(p, 2)
        assertNotNull(m)
        assertTrue("tardó ${System.currentTimeMillis() - inicio} ms", System.currentTimeMillis() - inicio < 4000)
    }

    @Test
    fun noAceptaJugadasIlegales() {
        val juego = JuegoAjedrez(PartidaAjedrez(DOS_JUGADORES), {}, {})
        // La torre de a1 no puede comerse a su propio caballo de b1
        juego.jugar(Mov(56, 57))
        assertEquals(0, juego.partida.movs.size)
        // Después de otra partida, la posición es la nueva
        juego.jugar(ReglasAjedrez.legales(juego.pos).first { it.de == 57 })
        juego.otra()
        juego.jugar(Mov(56, 57))
        assertEquals(0, juego.partida.movs.size)
    }

    @Test
    fun deshacerContraLaCompu() {
        val juego = JuegoAjedrez(PartidaAjedrez(CONTRA_COMPU, 0, true), {}, {})
        val e4 = ReglasAjedrez.legales(juego.pos).first { it.de == 52 && it.a == 36 }
        juego.jugar(e4)
        juego.jugar(ReglasAjedrez.legales(juego.pos).first())
        juego.deshacer()
        assertEquals(0, juego.partida.movs.size)
        assertEquals(Pos.inicial().clave, juego.pos.clave)
    }
}
