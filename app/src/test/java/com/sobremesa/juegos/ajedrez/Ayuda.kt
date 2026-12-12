package com.sobremesa.juegos.ajedrez

/** Ayudas para las pruebas: leer posiciones FEN y jugadas como "e2e4" o "e7e8q". */
object Ayuda {
    fun fen(s: String, medio: Int = 0): Pos {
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
        val alPaso = if (c[3] == "-") -1 else casilla(c[3])
        return Pos(t, c[1] == "w", enr, alPaso, medio, 1)
    }

    fun casilla(s: String) = (8 - (s[1] - '0')) * 8 + (s[0] - 'a')

    /** Convierte "e2e4" (o "e7e8q") en la jugada legal correspondiente, o null si no es legal. */
    fun mov(p: Pos, s: String): Mov? {
        val de = casilla(s.substring(0, 2))
        val a = casilla(s.substring(2, 4))
        val corona = when (s.getOrNull(4)) { 'q' -> DAMA; 'r' -> TORRE; 'b' -> ALFIL; 'n' -> CABALLO; else -> 0 }
        return ReglasAjedrez.legales(p).firstOrNull { it.de == de && it.a == a && it.corona == corona }
    }

    /**
     * Juega una lista de jugadas desde [inicio], revisando que cada una sea legal y que su
     * notación sea la esperada. Devuelve la posición final y las claves (para repeticiones).
     */
    fun jugar(jugadas: String, notas: String? = null, inicio: Pos = Pos.inicial()): Pair<Pos, List<String>> {
        var p = inicio
        val claves = mutableListOf(p.clave)
        val lj = jugadas.trim().split(Regex("\\s+"))
        val ln = notas?.trim()?.split(Regex("\\s+"))
        if (ln != null) check(ln.size == lj.size) { "distinto número de jugadas y notas" }
        lj.forEachIndexed { i, s ->
            val m = mov(p, s) ?: throw AssertionError("Jugada ilegal o no encontrada: $s (jugada ${i + 1})")
            if (ln != null) {
                val n = ReglasAjedrez.notacion(p, m)
                if (n != ln[i]) throw AssertionError("Jugada ${i + 1} ($s): se esperaba ${ln[i]} y salió $n")
            }
            p = ReglasAjedrez.hacer(p, m)
            claves += p.clave
        }
        return p to claves
    }
}
