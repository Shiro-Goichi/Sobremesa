package com.sobremesa.juegos.ajedrez

import kotlin.math.abs
import kotlin.random.Random

/**
 * La computadora del ajedrez: busca jugadas hacia adelante (minimax con poda alfa-beta)
 * y califica cada posición por material y por lo bien colocadas que están las piezas.
 *  - Fácil: mira 1 jugada y se equivoca a propósito seguido.
 *  - Medio: mira 2 jugadas más los cambios de piezas.
 *  - Difícil: mira hasta 4 jugadas (lo que alcance en ~2.5 s) más los cambios.
 */
object CompuAjedrez {
    private val VALOR = intArrayOf(0, 100, 320, 330, 500, 900, 0)
    private const val MATE = 100_000

    // Tablas de "buena casilla" desde el lado de las blancas (fila 0 = la 8ª)
    private val T_PEON = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        50, 50, 50, 50, 50, 50, 50, 50,
        10, 10, 20, 30, 30, 20, 10, 10,
        5, 5, 10, 25, 25, 10, 5, 5,
        0, 0, 0, 20, 20, 0, 0, 0,
        5, -5, -10, 0, 0, -10, -5, 5,
        5, 10, 10, -20, -20, 10, 10, 5,
        0, 0, 0, 0, 0, 0, 0, 0,
    )
    private val T_CABALLO = intArrayOf(
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20, 0, 0, 0, 0, -20, -40,
        -30, 0, 10, 15, 15, 10, 0, -30,
        -30, 5, 15, 20, 20, 15, 5, -30,
        -30, 0, 15, 20, 20, 15, 0, -30,
        -30, 5, 10, 15, 15, 10, 5, -30,
        -40, -20, 0, 5, 5, 0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50,
    )
    private val T_ALFIL = intArrayOf(
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 10, 10, 5, 0, -10,
        -10, 5, 5, 10, 10, 5, 5, -10,
        -10, 0, 10, 10, 10, 10, 0, -10,
        -10, 10, 10, 10, 10, 10, 10, -10,
        -10, 5, 0, 0, 0, 0, 5, -10,
        -20, -10, -10, -10, -10, -10, -10, -20,
    )
    private val T_TORRE = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0,
        5, 10, 10, 10, 10, 10, 10, 5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        -5, 0, 0, 0, 0, 0, 0, -5,
        0, 0, 0, 5, 5, 0, 0, 0,
    )
    private val T_DAMA = intArrayOf(
        -20, -10, -10, -5, -5, -10, -10, -20,
        -10, 0, 0, 0, 0, 0, 0, -10,
        -10, 0, 5, 5, 5, 5, 0, -10,
        -5, 0, 5, 5, 5, 5, 0, -5,
        0, 0, 5, 5, 5, 5, 0, -5,
        -10, 5, 5, 5, 5, 5, 0, -10,
        -10, 0, 5, 0, 0, 0, 0, -10,
        -20, -10, -10, -5, -5, -10, -10, -20,
    )
    private val T_REY = intArrayOf(
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -20, -30, -30, -40, -40, -30, -30, -20,
        -10, -20, -20, -20, -20, -20, -20, -10,
        20, 20, 0, 0, 0, 0, 20, 20,
        20, 30, 10, 0, 0, 10, 30, 20,
    )
    // Al final (pocas piezas) el rey debe ir al centro
    private val T_REY_FINAL = intArrayOf(
        -50, -40, -30, -20, -20, -30, -40, -50,
        -30, -20, -10, 0, 0, -10, -20, -30,
        -30, -10, 20, 30, 30, 20, -10, -30,
        -30, -10, 30, 40, 40, 30, -10, -30,
        -30, -10, 30, 40, 40, 30, -10, -30,
        -30, -10, 20, 30, 30, 20, -10, -30,
        -30, -30, 0, 0, 0, 0, -30, -30,
        -50, -30, -30, -30, -30, -30, -30, -50,
    )
    private val TABLAS = arrayOf(IntArray(64), T_PEON, T_CABALLO, T_ALFIL, T_TORRE, T_DAMA, T_REY)

    /** Calificación desde el lado de quien mueve (positivo = le conviene). */
    fun evaluar(p: Pos): Int {
        val t = p.t
        var damas = 0
        var menores = 0
        for (pz in t) when (abs(pz)) { DAMA -> damas++; CABALLO, ALFIL, TORRE -> menores++ }
        val final = damas == 0 || (damas <= 2 && menores <= 2)
        var v = 0
        for (c in 0 until 64) {
            val pz = t[c]
            if (pz == 0) continue
            val tipo = abs(pz)
            // Las negras usan la tabla volteada
            val casilla = if (pz > 0) c else c xor 56
            val tabla = if (tipo == REY && final) T_REY_FINAL else TABLAS[tipo]
            val x = VALOR[tipo] + tabla[casilla]
            v += if (pz > 0) x else -x
        }
        v += acorralar(t)
        return if (p.blancas) v else -v
    }

    /** Contra un rey solo: conviene llevarlo a la orilla y acercar el propio rey, para poder dar mate. */
    private fun acorralar(t: IntArray): Int {
        var reyB = -1; var reyN = -1
        var piezasB = 0; var piezasN = 0
        var fuerteB = false; var fuerteN = false
        for (c in 0 until 64) when (val pz = t[c]) {
            0 -> {}
            REY -> reyB = c
            -REY -> reyN = c
            else -> {
                val fuerte = abs(pz) == TORRE || abs(pz) == DAMA
                if (pz > 0) { piezasB++; if (fuerte) fuerteB = true } else { piezasN++; if (fuerte) fuerteN = true }
            }
        }
        if (reyB < 0 || reyN < 0) return 0
        val signo = if (piezasN == 0 && fuerteB) 1 else if (piezasB == 0 && fuerteN) -1 else return 0
        val solo = if (signo > 0) reyN else reyB
        val f = solo / 8; val c = solo % 8
        val alCentro = maxOf(3 - f, f - 4) + maxOf(3 - c, c - 4)
        val entreReyes = abs(reyB / 8 - reyN / 8) + abs(reyB % 8 - reyN % 8)
        return signo * (alCentro * 15 + (14 - entreReyes) * 8)
    }

    private class Corte : RuntimeException()

    private class Busqueda(val limite: Long, val vistas: Map<String, Int>, val cancelado: () -> Boolean) {
        private val hayDobles = vistas.values.any { it >= 2 }

        /** Tablas si la compu mueve a [q]: con que ya haya salido una vez se evita, para no dar vueltas. */
        fun tablasAlMover(q: Pos) = q.medio >= 100 || (q.medio >= 4 && (vistas[q.clave] ?: 0) >= 1)

        /** Tablas si el rival responde con [q]: sería la tercera vez (o la jugada 50). */
        fun tablasAlResponder(q: Pos) = q.medio >= 100 || (hayDobles && q.medio >= 4 && (vistas[q.clave] ?: 0) >= 2)

        var nodos = 0
        fun revisar() {
            if (++nodos and 1023 == 0 && (System.nanoTime() > limite || cancelado())) throw Corte()
        }
    }

    /** Ordena: primero coronar y comer piezas valiosas con piezas baratas. */
    private fun ordenar(p: Pos, l: MutableList<Mov>): List<Mov> {
        l.sortByDescending { m ->
            val victima = abs(p.t[m.a])
            (if (victima != 0) VALOR[victima] * 10 - VALOR[abs(p.t[m.de])] else 0) + (if (m.corona != 0) VALOR[m.corona] * 10 else 0)
        }
        return l
    }

    /** Solo sigue los cambios de piezas, para no cortar a mitad de un intercambio. */
    private fun tranquila(p: Pos, alfa0: Int, beta: Int, b: Busqueda): Int {
        b.revisar()
        var alfa = alfa0
        val quieto = evaluar(p)
        if (quieto >= beta) return quieto
        if (quieto > alfa) alfa = quieto
        for (m in ordenar(p, ReglasAjedrez.pseudo(p, soloCapturas = true))) {
            val q = ReglasAjedrez.hacer(p, m)
            if (ReglasAjedrez.enJaque(q, p.blancas)) continue
            val v = -tranquila(q, -beta, -alfa, b)
            if (v >= beta) return v
            if (v > alfa) alfa = v
        }
        return alfa
    }

    private fun negamax(p: Pos, prof: Int, alfa0: Int, beta: Int, ply: Int, cambios: Boolean, b: Busqueda): Int {
        b.revisar()
        if (prof <= 0) return if (cambios) tranquila(p, alfa0, beta, b) else evaluar(p)
        var alfa = alfa0
        var hubo = false
        for (m in ordenar(p, ReglasAjedrez.pseudo(p))) {
            val q = ReglasAjedrez.hacer(p, m)
            if (ReglasAjedrez.enJaque(q, p.blancas)) continue
            hubo = true
            val v = if (ply == 1 && b.tablasAlResponder(q) && ReglasAjedrez.legales(q).isNotEmpty()) 0
                else -negamax(q, prof - 1, -beta, -alfa, ply + 1, cambios, b)
            if (v >= beta) return v
            if (v > alfa) alfa = v
        }
        // Sin jugadas: mate (mientras más pronto, peor) o ahogado
        if (!hubo) return if (ReglasAjedrez.enJaque(p)) -MATE + ply else 0
        return alfa
    }

    /**
     * Califica cada jugada legal a la profundidad dada. Con [exacto] cada jugada recibe su
     * calificación real (para elegir con "ruido" entre parecidas); sin él, solo la mejor es
     * exacta y las demás quedan por debajo (más rápido).
     */
    private fun calificar(p: Pos, legales: List<Mov>, prof: Int, cambios: Boolean, b: Busqueda, exacto: Boolean = false): List<Pair<Mov, Int>> {
        var alfa = -MATE * 2
        return ordenar(p, legales.toMutableList()).map { m ->
            val q = ReglasAjedrez.hacer(p, m)
            // Repetir vale 0 (tablas): malo si va ganando, bueno si va perdiendo
            val v = if (b.tablasAlMover(q) && ReglasAjedrez.legales(q).isNotEmpty()) 0
                else -negamax(q, prof - 1, -MATE * 2, if (exacto) MATE * 2 else -alfa, 1, cambios, b)
            if (v > alfa) alfa = v
            m to v
        }
    }

    /**
     * Elige la jugada de la computadora. [nivel]: 0 fácil, 1 medio, 2 difícil.
     * [historia]: posiciones por las que pasó la partida, para no repetirlas si va ganando.
     * [cancelado] permite cortar la búsqueda si el jugador sale de la pantalla.
     */
    fun elegir(p: Pos, nivel: Int, azar: Random = Random.Default, historia: List<Pos> = emptyList(), cancelado: () -> Boolean = { false }): Mov? {
        val legales = ReglasAjedrez.legales(p)
        if (legales.isEmpty()) return null
        if (legales.size == 1) return legales[0]
        val vistas = contar(historia)
        return when (nivel) {
            0 -> {
                // Fácil: mira una jugada, con mucho "ruido", y a veces mueve cualquier cosa
                if (azar.nextInt(100) < 20) return legales.random(azar)
                val b = Busqueda(Long.MAX_VALUE, vistas, cancelado)
                calificar(p, legales, 1, false, b, exacto = true).maxBy { it.second + azar.nextInt(250) }.first
            }
            1 -> {
                val b = Busqueda(System.nanoTime() + 3_000_000_000L, vistas, cancelado)
                val cal = try { calificar(p, legales, 2, true, b, exacto = true) } catch (e: Corte) { calificar(p, legales, 1, false, Busqueda(Long.MAX_VALUE, vistas, cancelado), exacto = true) }
                cal.maxBy { it.second + azar.nextInt(30) }.first
            }
            // Con pocas piezas hay menos jugadas que revisar: puede ver más adelante
            else -> mejorConTiempo(p, legales, 2_500_000_000L, if (p.t.count { it != 0 } <= 5) 6 else 4, vistas, cancelado)
        }
    }

    private fun contar(historia: List<Pos>) = historia.groupingBy { it.clave }.eachCount()

    /** Busca cada vez más hondo hasta que se acabe el tiempo; se queda con lo último completo. */
    private fun mejorConTiempo(p: Pos, legales: List<Mov>, nanos: Long, maxProf: Int, vistas: Map<String, Int>, cancelado: () -> Boolean): Mov {
        val b = Busqueda(System.nanoTime() + nanos, vistas, cancelado)
        var mejor = legales.first()
        var orden = legales
        for (prof in 1..maxProf) {
            try {
                val cal = calificar(p, orden, prof, true, b).sortedByDescending { it.second }
                mejor = cal.first().first
                orden = cal.map { it.first }
                if (cal.first().second > MATE - 100) break  // ya encontró mate
            } catch (e: Corte) {
                break
            }
        }
        return mejor
    }

    /** Pista para el jugador: una búsqueda buena y rápida (~1.5 s). */
    fun pista(p: Pos, historia: List<Pos> = emptyList(), cancelado: () -> Boolean = { false }): Mov? {
        val legales = ReglasAjedrez.legales(p)
        if (legales.isEmpty()) return null
        return mejorConTiempo(p, legales, 1_500_000_000L, 3, contar(historia), cancelado)
    }
}
