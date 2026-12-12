package com.sobremesa.juegos.ajedrez

import com.sobremesa.juegos.ajedrez.Ayuda.fen
import com.sobremesa.juegos.ajedrez.Ayuda.jugar
import com.sobremesa.juegos.ajedrez.Ayuda.mov
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Aperturas famosas, mates conocidos, reglas raras y la compu. */
class AperturasTest {

    private fun fin(jugadas: String, notas: String? = null, inicio: Pos = Pos.inicial()): Final? {
        val (p, claves) = jugar(jugadas, notas, inicio)
        return ReglasAjedrez.final(p, claves)
    }

    // ---------------- Aperturas populares (cada jugada con su notación) ----------------

    @Test
    fun ruyLopez() {
        val (p, _) = jugar(
            "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7 f1e1 b7b5 a4b3 d7d6 c2c3 e8g8",
            "e4 e5 Cf3 Cc6 Ab5 a6 Aa4 Cf6 O-O Ae7 Te1 b5 Ab3 d6 c3 O-O",
        )
        assertEquals(0, p.enroques)
    }

    @Test
    fun sicilianaNajdorfConEnroqueLargo() {
        jugar(
            "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6 c1g5 e7e6 f2f4 f8e7 d1f3 d8c7 e1c1 b8d7",
            "e4 c5 Cf3 d6 d4 cxd4 Cxd4 Cf6 Cc3 a6 Ag5 e6 f4 Ae7 Df3 Dc7 O-O-O Cbd7",
        )
    }

    @Test
    fun italianaFriedLiver() {
        jugar(
            "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 f3g5 d7d5 e4d5 f6d5 g5f7 e8f7 d1f3 f7e6 b1c3",
            "e4 e5 Cf3 Cc6 Ac4 Cf6 Cg5 d5 exd5 Cxd5 Cxf7 Rxf7 Df3+ Re6 Cc3",
        )
    }

    @Test
    fun gambitoDeDamaYEslava() {
        jugar(
            "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6 b1c3 d5c4 a2a4 c8f5 e2e3 e7e6 f1c4 f8b4 e1g1 e8g8",
            "d4 d5 c4 c6 Cf3 Cf6 Cc3 dxc4 a4 Af5 e3 e6 Axc4 Ab4 O-O O-O",
        )
    }

    @Test
    fun defensaFrancesaYCapturaAlPaso() {
        jugar("e2e4 e7e6 d2d4 d7d5 e4e5 c7c5 c2c3 b8c6 g1f3 d8b6", "e4 e6 d4 d5 e5 c5 c3 Cc6 Cf3 Db6")
        // Al paso: el peón de d5 se come "de paso" y el notado es exd6
        val (p, _) = jugar("e2e4 a7a6 e4e5 d7d5 e5d6 c7d6", "e4 a6 e5 d5 exd6 cxd6")
        assertEquals(0, p.t[Ayuda.casilla("d5")])
    }

    @Test
    fun alPasoSoloEnLaJugadaSiguiente() {
        val (p, _) = jugar("e2e4 a7a6 e4e5 d7d5 g1f3 a6a5")
        assertNull(mov(p, "e5d6"))
    }

    @Test
    fun alPasoQueDejaAlReyEnJaqueNoVale() {
        // Rey y torre en la misma fila: si se comen los dos peones, el rey queda en jaque
        val p = fen("8/8/8/K2pP2r/8/8/8/7k w - d6")
        assertNull(mov(p, "e5d6"))
    }

    @Test
    fun alPasoQueDaJaque() {
        val p = fen("8/2k5/8/3pP3/8/8/8/K7 w - d6")
        assertEquals("exd6+", ReglasAjedrez.notacion(p, mov(p, "e5d6")!!))
    }

    // ---------------- Mates famosos ----------------

    @Test
    fun mateDelLoco() {
        assertEquals(Final(-1, "Jaque mate"), fin("f2f3 e7e5 g2g4 d8h4", "f3 e5 g4 Dh4#"))
    }

    @Test
    fun mateDeLegal() {
        assertEquals(
            Final(1, "Jaque mate"),
            fin(
                "e2e4 e7e5 g1f3 d7d6 f1c4 c8g4 b1c3 g7g6 f3e5 g4d1 c4f7 e8e7 c3d5",
                "e4 e5 Cf3 d6 Ac4 Ag4 Cc3 g6 Cxe5 Axd1 Axf7+ Re7 Cd5#",
            ),
        )
    }

    @Test
    fun mateDeLaCoz() {
        // Mate ahogado con caballo (el rey encerrado por sus propias piezas)
        assertEquals(Final(1, "Jaque mate"), fin("g5f7", "Cf7#", fen("6rk/6pp/8/6N1/8/8/8/6K1 w - -")))
    }

    @Test
    fun mateDelPasilloConDama() {
        assertEquals(Final(1, "Jaque mate"), fin("d1d8", "Dd8#", fen("6k1/5ppp/8/8/8/8/8/3Q2K1 w - -")))
    }

    // ---------------- Enroque ----------------

    @Test
    fun noSeEnrocaPasandoPorJaque() {
        val p = fen("r3k2r/8/8/5r2/8/8/8/R3K2R w KQkq -")
        assertNull(mov(p, "e1g1"))
        assertNotNull(mov(p, "e1c1"))
    }

    @Test
    fun enroqueLargoConB1Atacada() {
        // b1 atacada no impide el enroque largo (el rey no pasa por b1)
        assertNotNull(mov(fen("r3k2r/8/8/1r6/8/8/8/R3K2R w KQkq -"), "e1c1"))
    }

    @Test
    fun noSeEnrocaEstandoEnJaqueNiCayendoEnJaque() {
        val enJaque = fen("4k3/8/8/4r3/8/8/8/R3K2R w KQ -")
        assertNull(mov(enJaque, "e1g1")); assertNull(mov(enJaque, "e1c1"))
        val caeEnJaque = fen("4k3/8/8/6r1/8/8/8/R3K2R w KQ -")
        assertNull(mov(caeEnJaque, "e1g1")); assertNotNull(mov(caeEnJaque, "e1c1"))
    }

    @Test
    fun noSeEnrocaConPiezasEnMedio() {
        assertNull(mov(fen("4k3/8/8/8/8/8/8/RN2K1NR w KQ -"), "e1g1"))
        assertNull(mov(fen("4k3/8/8/8/8/8/8/RN2K1NR w KQ -"), "e1c1"))
    }

    @Test
    fun alMoverLaTorreSePierdeEseEnroque() {
        val (p, _) = jugar("h1h2 a8a7 h2h1 a7a8", inicio = fen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq -"))
        assertNull(mov(p, "e1g1")); assertNotNull(mov(p, "e1c1"))
    }

    @Test
    fun siTeComenLaTorreNoPuedesEnrocarPorEseLado() {
        val (p, _) = jugar("a1a8", "Txa8+", fen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq -"))
        // Negras: rey en jaque ahora; tras quitarse, ya no puede enrocar largo
        val (q, _) = jugar("e8e7 h1h2", inicio = p)
        assertEquals(0, q.enroques and 8)
        assertEquals(0, q.enroques and 2)  // las blancas tampoco: su torre de a1 se fue
    }

    @Test
    fun enroqueQueDaJaque() {
        assertEquals("O-O+", ReglasAjedrez.notacion(fen("5k2/8/8/8/8/8/8/4K2R w K -"), mov(fen("5k2/8/8/8/8/8/8/4K2R w K -"), "e1g1")!!))
    }

    // ---------------- Coronar ----------------

    @Test
    fun coronarEnCaballoConJaque() {
        val p = fen("8/4P1k1/8/8/8/8/8/K7 w - -")
        assertEquals("e8=C+", ReglasAjedrez.notacion(p, mov(p, "e7e8n")!!))
        assertEquals(4, ReglasAjedrez.legalesDesde(p, Ayuda.casilla("e7")).size)
    }

    @Test
    fun coronarComiendoYConNegras() {
        val p = fen("3r2k1/4P3/8/8/8/8/8/K7 w - -")
        assertEquals("exd8=D+", ReglasAjedrez.notacion(p, mov(p, "e7d8q")!!))
        val n = fen("k7/8/8/8/8/8/p7/7K b - -")
        assertEquals("a1=D+", ReglasAjedrez.notacion(n, mov(n, "a2a1q")!!))
    }

    // ---------------- Notación cuando dos piezas pueden ir a la misma casilla ----------------

    @Test
    fun notacionDesambiguada() {
        val torres = fen("4k3/8/8/8/8/8/8/R4RK1 w - -")
        assertEquals("Tad1", ReglasAjedrez.notacion(torres, mov(torres, "a1d1")!!))
        val caballos = fen("4k3/8/8/3N4/8/8/8/3NK3 w - -")
        assertEquals("C1c3", ReglasAjedrez.notacion(caballos, mov(caballos, "d1c3")!!))
        val damas = fen("4k3/8/8/8/8/Q7/8/Q1Q4K w - -")
        assertEquals("Da1c3", ReglasAjedrez.notacion(damas, mov(damas, "a1c3")!!))
    }

    // ---------------- Tablas ----------------

    @Test
    fun ahogadoClasico() {
        assertEquals(0, ReglasAjedrez.final(fen("7k/5Q2/6K1/8/8/8/8/8 b - -"), emptyList())?.ganador)
    }

    @Test
    fun tripleRepeticionConCaballos() {
        assertEquals(0, fin("g1f3 g8f6 f3g1 f6g8 g1f3 g8f6 f3g1 f6g8")?.ganador)
        assertNull(fin("g1f3 g8f6 f3g1 f6g8 g1f3 g8f6 f3g1"))
    }

    @Test
    fun tripleRepeticionDespuesDeAvanzarPeonDosCasillas() {
        // Tras 1.e4 la posición es la misma aunque "al paso" quede marcado: nadie puede comer al paso
        assertEquals(0, fin("e2e4 g8f6 g1f3 f6g8 f3g1 g8f6 g1f3 f6g8 f3g1")?.ganador)
    }

    @Test
    fun cincuentaJugadas() {
        assertEquals(0, fin("h1h2", inicio = fen("4k3/8/8/8/8/8/8/R3K2R w - -", medio = 99))?.ganador)
        // Pero si esa jugada da mate, gana el mate
        assertEquals(
            Final(1, "Jaque mate"),
            fin("a1a8", inicio = fen("6k1/5ppp/8/8/8/8/8/R5K1 w - -", medio = 99)),
        )
    }

    @Test
    fun materialInsuficiente() {
        assertEquals(0, ReglasAjedrez.final(fen("4k3/8/8/8/8/8/8/4K3 w - -"), emptyList())?.ganador)
        assertEquals(0, ReglasAjedrez.final(fen("4k3/8/8/8/8/8/8/2N1K3 w - -"), emptyList())?.ganador)
        assertEquals(0, ReglasAjedrez.final(fen("4k3/8/8/8/8/8/8/2B1K3 w - -"), emptyList())?.ganador)
        // Alfiles del mismo color de casilla: nadie puede dar mate
        assertEquals(0, ReglasAjedrez.final(fen("4kb2/8/8/8/8/8/8/2B1K3 w - -"), emptyList())?.ganador)
        // Con un peón, o con caballo contra caballo, todavía se puede
        assertNull(ReglasAjedrez.final(fen("4k3/8/8/8/8/8/4P3/4K3 w - -"), emptyList()))
        assertNull(ReglasAjedrez.final(fen("1n2k3/8/8/8/8/8/8/1N2K3 w - -"), emptyList()))
    }

    // ---------------- La compu ----------------

    @Test
    fun laCompuSeComeLaDamaRegalada() {
        val p = fen("4k3/8/8/3q4/8/8/8/3RK3 w - -")
        for (nivel in 1..2) assertEquals("nivel $nivel", Mov(Ayuda.casilla("d1"), Ayuda.casilla("d5")), CompuAjedrez.elegir(p, nivel, Random(1)))
    }

    @Test
    fun laCompuNoAhogaCuandoPuedeDarMate() {
        val p = fen("7k/5K2/8/8/8/8/8/6Q1 w - -")
        for (nivel in 1..2) repeat(5) { s ->
            val q = ReglasAjedrez.hacer(p, CompuAjedrez.elegir(p, nivel, Random(s))!!)
            assertEquals("nivel $nivel", Final(1, "Jaque mate"), ReglasAjedrez.final(q, emptyList()))
        }
    }

    @Test
    fun laCompuDificilDaMateEnDos() {
        // Escalera de torres: Tb7 y luego Ta8#
        val p = fen("7k/8/8/8/8/8/R7/1R4K1 w - -")
        val q = ReglasAjedrez.hacer(p, CompuAjedrez.elegir(p, 2)!!)
        assertTrue(ReglasAjedrez.legales(q).isNotEmpty())
        for (r in ReglasAjedrez.legales(q)) {
            val s = ReglasAjedrez.hacer(q, r)
            val mate = ReglasAjedrez.legales(s).any { ReglasAjedrez.final(ReglasAjedrez.hacer(s, it), emptyList())?.motivo == "Jaque mate" }
            assertTrue("tras ${ReglasAjedrez.notacion(q, r)} no hay mate", mate)
        }
    }

    @Test
    fun laCompuSeDefiendeDelMatePastor() {
        // 1.e4 e5 2.Ac4 Cc6 3.Dh5: la compu (negras) no debe dejarse dar Dxf7#
        val (p, _) = jugar("e2e4 e7e5 f1c4 b8c6 d1h5")
        for (nivel in 1..2) repeat(3) { s ->
            val q = ReglasAjedrez.hacer(p, CompuAjedrez.elegir(p, nivel, Random(s))!!)
            val m = mov(q, "h5f7")
            val mate = m != null && ReglasAjedrez.final(ReglasAjedrez.hacer(q, m), emptyList())?.motivo == "Jaque mate"
            assertTrue("nivel $nivel se dejó dar el mate del pastor", !mate)
        }
    }

    @Test
    fun laPistaEncuentraElMate() {
        val p = fen("6k1/5ppp/8/8/8/8/8/R5K1 w - -")
        assertEquals(Mov(Ayuda.casilla("a1"), Ayuda.casilla("a8")), CompuAjedrez.pista(p))
    }

    /** Historial donde la posición [q] ya salió [veces] veces. */
    private fun vista(p: Pos, q: Pos, veces: Int) = List(veces) { q } + p

    @Test
    fun laCompuNoRepiteSiVaGanando() {
        // Blancas con dama de más: se marca como ya vista la jugada que la compu quería, una y otra vez
        val p = fen("4k3/pp3ppp/8/8/8/8/PP1Q1PPP/4K3 w - -", medio = 10)
        for (nivel in 1..2) {
            val quiere = ReglasAjedrez.hacer(p, CompuAjedrez.elegir(p, nivel, Random(1))!!)
            for (veces in 1..2) {
                val m = CompuAjedrez.elegir(p, nivel, Random(1), vista(p, quiere, veces))!!
                assertTrue("nivel $nivel repitió", ReglasAjedrez.hacer(p, m).clave != quiere.clave)
            }
        }
    }

    @Test
    fun laCompuNoDejaQueElRivalRepitaSiVaGanando() {
        val p = fen("4k3/pp3ppp/8/8/8/8/PP1Q1PPP/4K3 w - -", medio = 10)
        val q = ReglasAjedrez.hacer(p, CompuAjedrez.elegir(p, 2)!!)
        // Cualquier respuesta del rey a esa jugada ya salió 2 veces: el rival podría hacer tablas
        val respuestas = ReglasAjedrez.legales(q).map { ReglasAjedrez.hacer(q, it) }
        val m = CompuAjedrez.elegir(p, 2, historia = respuestas + respuestas + p)!!
        assertTrue(ReglasAjedrez.hacer(p, m).clave != q.clave)
    }

    @Test
    fun laCompuBuscaRepetirSiVaPerdiendo() {
        val p = fen("4k3/8/8/8/8/8/3Q4/4K3 b - -", medio = 10)
        val m = ReglasAjedrez.legales(p).first()
        for (nivel in 1..2) assertEquals("nivel $nivel", m, CompuAjedrez.elegir(p, nivel, Random(1), vista(p, ReglasAjedrez.hacer(p, m), 2)))
    }

    /** Juega hasta el final: difícil contra medio. */
    private fun rematar(inicio: Pos): Final? {
        val l = mutableListOf(inicio)
        repeat(220) { i ->
            val p = l.last()
            ReglasAjedrez.final(p, l.map { it.clave })?.let { println("termina en $i: $it, inicio ${inicio.clave.hashCode()} ${if (inicio.t.any { kotlin.math.abs(it) == DAMA }) "dama" else "torre"}"); return it }
            l += ReglasAjedrez.hacer(p, CompuAjedrez.elegir(p, if (p.blancas == inicio.blancas) 2 else 1, Random(i), l)!!)
        }
        return null
    }

    @Test
    fun laCompuDificilRemataConDama() {
        for (f in listOf("8/8/8/3k4/8/8/8/Q3K3", "8/8/4k3/8/8/8/8/K6Q", "8/2k5/8/8/8/8/6K1/3Q4"))
            assertEquals(f, Final(1, "Jaque mate"), rematar(fen("$f w - -")))
        assertEquals(Final(-1, "Jaque mate"), rematar(fen("q3k3/8/8/8/3K4/8/8/8 b - -")))
    }

    @Test
    fun laCompuDificilRemataConTorre() {
        for (f in listOf("8/8/8/3k4/8/8/8/R3K3", "8/8/4k3/8/8/8/8/K6R", "8/2k5/8/8/8/8/6K1/3R4"))
            assertEquals(f, Final(1, "Jaque mate"), rematar(fen("$f w - -")))
    }
}
