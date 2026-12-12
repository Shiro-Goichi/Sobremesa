package com.sobremesa.juegos.ajedrez

/*
 * Reglas del ajedrez.
 * Tablero: 64 casillas, índice = fila * 8 + columna. Fila 0 = la 8ª (arriba, donde empiezan las negras).
 * Piezas: número positivo = blanca, negativo = negra, 0 = vacía.
 */
const val PEON = 1
const val CABALLO = 2
const val ALFIL = 3
const val TORRE = 4
const val DAMA = 5
const val REY = 6

// Permisos de enroque (bits)
private const val ENR_BC = 1  // blancas, lado corto
private const val ENR_BL = 2  // blancas, lado largo
private const val ENR_NC = 4  // negras, lado corto
private const val ENR_NL = 8  // negras, lado largo

fun fila(c: Int) = c shr 3
fun columna(c: Int) = c and 7
fun nombreCasilla(c: Int) = "${"abcdefgh"[columna(c)]}${8 - fila(c)}"

/** Una jugada: de qué casilla a cuál y, si es coronación, en qué pieza (sin signo). */
data class Mov(val de: Int, val a: Int, val corona: Int = 0) {
    fun aTexto() = "$de.$a.$corona"

    companion object {
        fun deTexto(s: String): Mov = s.split('.').let { Mov(it[0].toInt(), it[1].toInt(), it[2].toInt()) }
    }
}

/** Una posición completa. No se modifica: cada jugada crea otra. */
class Pos(
    val t: IntArray,
    val blancas: Boolean,
    val enroques: Int,
    val alPaso: Int,
    /** Jugadas seguidas sin mover peón ni comer (para la regla de las 50). */
    val medio: Int,
    val numero: Int,
) {
    /** Lo que cuenta para saber si una posición se repitió. */
    val clave: String by lazy {
        val sb = StringBuilder(70)
        t.forEach { sb.append((it + 'g'.code).toChar()) }
        // "Al paso" solo cuenta si de verdad se puede comer al paso (regla de la FIDE)
        val paso = if (alPaso >= 0 && ReglasAjedrez.legales(this).any { it.a == alPaso && kotlin.math.abs(t[it.de]) == PEON }) alPaso else -1
        sb.append(if (blancas) 'b' else 'n').append(enroques).append(',').append(paso)
        sb.toString()
    }

    companion object {
        fun inicial(): Pos {
            val t = IntArray(64)
            val fondo = intArrayOf(TORRE, CABALLO, ALFIL, DAMA, REY, ALFIL, CABALLO, TORRE)
            for (c in 0 until 8) {
                t[c] = -fondo[c]; t[8 + c] = -PEON
                t[48 + c] = PEON; t[56 + c] = fondo[c]
            }
            return Pos(t, true, 15, -1, 0, 1)
        }
    }
}

/** Cómo terminó la partida. ganador: 1 = blancas, -1 = negras, 0 = tablas. */
data class Final(val ganador: Int, val motivo: String)

object ReglasAjedrez {
    private val SALTOS = intArrayOf(-2, -1, -2, 1, -1, -2, -1, 2, 1, -2, 1, 2, 2, -1, 2, 1)
    private val DIAG = intArrayOf(-1, -1, -1, 1, 1, -1, 1, 1)
    private val RECTO = intArrayOf(-1, 0, 1, 0, 0, -1, 0, 1)
    private val TODAS = DIAG + RECTO

    private fun dentro(f: Int, c: Int) = f in 0..7 && c in 0..7

    /** ¿La casilla [c] está atacada por el bando [porBlancas]? */
    fun atacada(t: IntArray, c: Int, porBlancas: Boolean): Boolean {
        val s = if (porBlancas) 1 else -1
        val f0 = fila(c); val c0 = columna(c)
        // Peones: el blanco ataca hacia arriba, así que está una fila abajo
        val fp = if (porBlancas) f0 + 1 else f0 - 1
        for (dc in intArrayOf(-1, 1)) if (dentro(fp, c0 + dc) && t[fp * 8 + c0 + dc] == s * PEON) return true
        for (i in SALTOS.indices step 2) {
            val f = f0 + SALTOS[i]; val cc = c0 + SALTOS[i + 1]
            if (dentro(f, cc) && t[f * 8 + cc] == s * CABALLO) return true
        }
        for (i in TODAS.indices step 2) {
            val f = f0 + TODAS[i]; val cc = c0 + TODAS[i + 1]
            if (dentro(f, cc) && t[f * 8 + cc] == s * REY) return true
        }
        fun rayos(dirs: IntArray, a: Int, b: Int): Boolean {
            for (i in dirs.indices step 2) {
                var f = f0 + dirs[i]; var cc = c0 + dirs[i + 1]
                while (dentro(f, cc)) {
                    val p = t[f * 8 + cc]
                    if (p != 0) {
                        if (p == s * a || p == s * b) return true
                        break
                    }
                    f += dirs[i]; cc += dirs[i + 1]
                }
            }
            return false
        }
        return rayos(DIAG, ALFIL, DAMA) || rayos(RECTO, TORRE, DAMA)
    }

    fun casillaRey(t: IntArray, blancas: Boolean): Int = t.indexOf(if (blancas) REY else -REY)

    fun enJaque(p: Pos, blancas: Boolean = p.blancas): Boolean {
        val r = casillaRey(p.t, blancas)
        return r >= 0 && atacada(p.t, r, !blancas)
    }

    /** Jugadas que siguen las reglas de cada pieza, sin revisar si dejan al rey en jaque. */
    fun pseudo(p: Pos, soloCapturas: Boolean = false): MutableList<Mov> {
        val t = p.t
        val s = if (p.blancas) 1 else -1
        val res = ArrayList<Mov>(48)
        for (de in 0 until 64) {
            val pz = t[de]
            if (pz == 0 || (pz > 0) != p.blancas) continue
            val f0 = fila(de); val c0 = columna(de)
            when (pz * s) {
                PEON -> {
                    val f = f0 - s
                    val ultima = f == 0 || f == 7
                    fun agrega(a: Int) {
                        if (ultima) for (k in intArrayOf(DAMA, CABALLO, TORRE, ALFIL)) res.add(Mov(de, a, k))
                        else res.add(Mov(de, a))
                    }
                    if (!soloCapturas || ultima) {
                        if (dentro(f, c0) && t[f * 8 + c0] == 0) {
                            agrega(f * 8 + c0)
                            val inicio = if (p.blancas) 6 else 1
                            if (!soloCapturas && f0 == inicio && t[(f - s) * 8 + c0] == 0) res.add(Mov(de, (f - s) * 8 + c0))
                        }
                    }
                    for (dc in intArrayOf(-1, 1)) {
                        val cc = c0 + dc
                        if (!dentro(f, cc)) continue
                        val a = f * 8 + cc
                        if ((t[a] != 0 && (t[a] > 0) != p.blancas) || a == p.alPaso) agrega(a)
                    }
                }
                CABALLO -> for (i in SALTOS.indices step 2) {
                    val f = f0 + SALTOS[i]; val cc = c0 + SALTOS[i + 1]
                    if (!dentro(f, cc)) continue
                    val q = t[f * 8 + cc]
                    if (q == 0 && !soloCapturas || q != 0 && (q > 0) != p.blancas) res.add(Mov(de, f * 8 + cc))
                }
                ALFIL -> rayos(p, de, DIAG, soloCapturas, res)
                TORRE -> rayos(p, de, RECTO, soloCapturas, res)
                DAMA -> rayos(p, de, TODAS, soloCapturas, res)
                REY -> {
                    for (i in TODAS.indices step 2) {
                        val f = f0 + TODAS[i]; val cc = c0 + TODAS[i + 1]
                        if (!dentro(f, cc)) continue
                        val q = t[f * 8 + cc]
                        if (q == 0 && !soloCapturas || q != 0 && (q > 0) != p.blancas) res.add(Mov(de, f * 8 + cc))
                    }
                    if (!soloCapturas) enroques(p, de, res)
                }
            }
        }
        return res
    }

    private fun rayos(p: Pos, de: Int, dirs: IntArray, soloCapturas: Boolean, res: MutableList<Mov>) {
        val f0 = fila(de); val c0 = columna(de)
        for (i in dirs.indices step 2) {
            var f = f0 + dirs[i]; var cc = c0 + dirs[i + 1]
            while (dentro(f, cc)) {
                val q = p.t[f * 8 + cc]
                if (q == 0) {
                    if (!soloCapturas) res.add(Mov(de, f * 8 + cc))
                } else {
                    if ((q > 0) != p.blancas) res.add(Mov(de, f * 8 + cc))
                    break
                }
                f += dirs[i]; cc += dirs[i + 1]
            }
        }
    }

    private fun enroques(p: Pos, de: Int, res: MutableList<Mov>) {
        val t = p.t
        val b = p.blancas
        val rey = if (b) 60 else 4
        if (de != rey) return
        val corto = if (b) ENR_BC else ENR_NC
        val largo = if (b) ENR_BL else ENR_NL
        val torre = if (b) TORRE else -TORRE
        if (p.enroques and (corto or largo) == 0 || atacada(t, rey, !b)) return
        if (p.enroques and corto != 0 && t[rey + 1] == 0 && t[rey + 2] == 0 && t[rey + 3] == torre &&
            !atacada(t, rey + 1, !b) && !atacada(t, rey + 2, !b)
        ) res.add(Mov(rey, rey + 2))
        if (p.enroques and largo != 0 && t[rey - 1] == 0 && t[rey - 2] == 0 && t[rey - 3] == 0 && t[rey - 4] == torre &&
            !atacada(t, rey - 1, !b) && !atacada(t, rey - 2, !b)
        ) res.add(Mov(rey, rey - 2))
    }

    /** Hace la jugada (sin revisar si es legal) y devuelve la posición nueva. */
    fun hacer(p: Pos, m: Mov): Pos {
        val t = p.t.copyOf()
        val pz = t[m.de]
        val tipo = kotlin.math.abs(pz)
        var comio = t[m.a] != 0
        // Captura al paso: el peón comido está a un lado, no en la casilla de llegada
        if (tipo == PEON && m.a == p.alPaso && t[m.a] == 0) {
            t[fila(m.de) * 8 + columna(m.a)] = 0
            comio = true
        }
        t[m.a] = if (m.corona != 0) (if (pz > 0) m.corona else -m.corona) else pz
        t[m.de] = 0
        // Enroque: también se mueve la torre
        if (tipo == REY && m.a - m.de == 2) { t[m.de + 1] = t[m.de + 3]; t[m.de + 3] = 0 }
        if (tipo == REY && m.a - m.de == -2) { t[m.de - 1] = t[m.de - 4]; t[m.de - 4] = 0 }
        var enr = p.enroques
        if (tipo == REY) enr = enr and (if (pz > 0) (ENR_BC or ENR_BL) else (ENR_NC or ENR_NL)).inv()
        for (c in intArrayOf(m.de, m.a)) when (c) {
            63 -> enr = enr and ENR_BC.inv()
            56 -> enr = enr and ENR_BL.inv()
            7 -> enr = enr and ENR_NC.inv()
            0 -> enr = enr and ENR_NL.inv()
        }
        val alPaso = if (tipo == PEON && kotlin.math.abs(m.a - m.de) == 16) (m.a + m.de) / 2 else -1
        return Pos(
            t, !p.blancas, enr, alPaso,
            if (tipo == PEON || comio) 0 else p.medio + 1,
            if (p.blancas) p.numero else p.numero + 1,
        )
    }

    /** Jugadas legales (no dejan al propio rey en jaque). */
    fun legales(p: Pos): List<Mov> = pseudo(p).filter { !enJaque(hacer(p, it), p.blancas) }

    fun legalesDesde(p: Pos, de: Int): List<Mov> = legales(p).filter { it.de == de }

    /** Si la partida terminó por las reglas, dice cómo. [claves] = posiciones anteriores (para repetición). */
    fun final(p: Pos, claves: List<String>): Final? {
        if (legales(p).isEmpty()) {
            return if (enJaque(p)) Final(if (p.blancas) -1 else 1, "Jaque mate")
            else Final(0, "Rey ahogado: no puede mover y no está en jaque")
        }
        if (claves.count { it == p.clave } >= 3) return Final(0, "La misma posición se repitió 3 veces")
        if (p.medio >= 100) return Final(0, "50 jugadas sin comer ni mover peón")
        if (materialInsuficiente(p.t)) return Final(0, "No quedan piezas para dar mate")
        return null
    }

    private fun materialInsuficiente(t: IntArray): Boolean {
        var menores = 0
        var caballos = 0
        val coloresAlfil = mutableSetOf<Int>()
        t.forEachIndexed { i, pz ->
            when (kotlin.math.abs(pz)) {
                PEON, TORRE, DAMA -> return false
                CABALLO -> { menores++; caballos++ }
                ALFIL -> { menores++; coloresAlfil += (fila(i) + columna(i)) % 2 }
            }
        }
        // Solo alfiles, todos en casillas del mismo color: nadie puede dar mate
        return menores <= 1 || (caballos == 0 && coloresAlfil.size == 1)
    }

    // ---------------- Notación (en español: R rey, D dama, T torre, A alfil, C caballo) ----------------

    private val LETRA = charArrayOf(' ', ' ', 'C', 'A', 'T', 'D', 'R')

    fun notacion(p: Pos, m: Mov): String {
        val pz = kotlin.math.abs(p.t[m.de])
        val sb = StringBuilder()
        if (pz == REY && kotlin.math.abs(m.a - m.de) == 2) {
            sb.append(if (m.a > m.de) "O-O" else "O-O-O")
        } else {
            val come = p.t[m.a] != 0 || (pz == PEON && m.a == p.alPaso)
            if (pz == PEON) {
                if (come) sb.append("abcdefgh"[columna(m.de)])
            } else {
                sb.append(LETRA[pz])
                // Si otra pieza igual puede llegar a la misma casilla, se dice de dónde sale
                val otras = legales(p).filter { it.a == m.a && it.de != m.de && p.t[it.de] == p.t[m.de] }
                if (otras.isNotEmpty()) {
                    if (otras.none { columna(it.de) == columna(m.de) }) sb.append("abcdefgh"[columna(m.de)])
                    else if (otras.none { fila(it.de) == fila(m.de) }) sb.append(8 - fila(m.de))
                    else sb.append(nombreCasilla(m.de))
                }
            }
            if (come) sb.append('x')
            sb.append(nombreCasilla(m.a))
            if (m.corona != 0) sb.append('=').append(LETRA[m.corona])
        }
        val q = hacer(p, m)
        if (enJaque(q)) sb.append(if (legales(q).isEmpty()) '#' else '+')
        return sb.toString()
    }
}
