package com.sobremesa.juegos.domino

import kotlin.random.Random

// ------------------------------- MODELO -------------------------------

/** Una ficha de dominó; siempre a <= b. */
data class Ficha(val a: Int, val b: Int) {
    val puntos: Int get() = a + b
    val doble: Boolean get() = a == b
    val id: Int get() = a * 7 + b
    fun tiene(n: Int) = a == n || b == n
    fun otro(n: Int) = if (a == n) b else a
}

/** Una ficha de otro jugador: se sabe que está, pero no cuál es. */
val TAPADA = Ficha(-1, -1)

fun ficha(x: Int, y: Int) = if (x <= y) Ficha(x, y) else Ficha(y, x)

/** Ficha puesta en la mesa, con sus números en el orden de la cadena (izquierda → derecha). */
data class Puesta(val f: Ficha, val izq: Int, val der: Int)

/** UNO: tú contra la compu. PAREJAS: 2 contra 2. LIBRE: de 2 a 4, cada quien para sí (al jugar cerca). */
enum class Modo { UNO, PAREJAS, LIBRE }
enum class Lado { IZQ, DER }

/** Cómo terminó una mano. [ganador] es el equipo (-1 = empate en tranque). */
data class ResultadoMano(val ganador: Int, val puntos: Int, val tranque: Boolean, val cerro: Int)

/**
 * Estado completo de una partida.
 * Jugadores: 0 = tú. En parejas: 1 = rival de la derecha, 2 = tu compa, 3 = rival de la izquierda.
 * Equipos: en 1 contra 1 y en LIBRE, cada quien el suyo; en parejas, 0 = nosotros (0 y 2) y 1 = ellos (1 y 3).
 */
data class EstadoDomino(
    val modo: Modo,
    val nivel: Int,            // 0 fácil, 1 medio, 2 difícil
    val meta: Int,             // 100 = a 100 puntos; 0 = una sola mano
    val manos: List<List<Ficha>>,
    val monton: List<Ficha>,
    val cadena: List<Puesta>,
    val turno: Int,
    val pasesSeguidos: Int = 0,
    val salida: Ficha? = null, // ficha obligada para abrir la primera mano
    val noTiene: List<Set<Int>>, // números que cada jugador no tiene (se sabe porque pasó o robó)
    val puntos: List<Int> = listOf(0, 0),
    val numMano: Int = 1,
    val manosGanadas: List<Int> = listOf(0, 0),
    val resultado: ResultadoMano? = null,
    val avisos: List<String> = List(manos.size) { "" }, // globo de cada jugador
) {
    val jugadores: Int get() = manos.size
    val equipos: Int get() = if (modo == Modo.PAREJAS) 2 else jugadores
    fun equipo(j: Int) = if (modo == Modo.PAREJAS) j % 2 else j
    val izq: Int? get() = cadena.firstOrNull()?.izq
    val der: Int? get() = cadena.lastOrNull()?.der

    /**
     * La partida como la ve el jugador [k], sentado en el lugar 0. Las fichas de los
     * demás y las del montón van tapadas, y solo se destapan al terminar la mano.
     */
    fun vistaDe(k: Int): EstadoDomino {
        val n = jugadores
        fun <T> girar(l: List<T>, desde: Int) = l.indices.map { l[(it + desde) % l.size] }
        fun lugar(j: Int) = if (j < 0) j else (j - k + n) % n
        val giroEquipo = if (modo == Modo.PAREJAS) k % 2 else k
        return copy(
            manos = girar(manos, k).mapIndexed { i, m -> if (i == 0 || resultado != null) m else m.map { TAPADA } },
            monton = monton.map { TAPADA },
            turno = lugar(turno),
            salida = if (turno == k) salida else null,
            noTiene = List(n) { emptySet() },
            puntos = girar(puntos, giroEquipo), manosGanadas = girar(manosGanadas, giroEquipo),
            resultado = resultado?.let {
                it.copy(ganador = if (it.ganador < 0) -1 else (it.ganador - giroEquipo + equipos) % equipos, cerro = lugar(it.cerro))
            },
            avisos = girar(avisos, k),
        )
    }

    /** Equipo que ganó la partida, -1 si quedó empatada, o null si sigue. */
    val ganadorPartida: Int?
        get() {
            val r = resultado ?: return null
            if (meta == 0) return r.ganador
            val llegaron = puntos.indices.filter { puntos[it] >= meta }
            if (llegaron.isEmpty()) return null
            return llegaron.maxBy { puntos[it] }
        }
}

/** Lo que hace un jugador en su turno. */
sealed interface Accion {
    data class Jugar(val f: Ficha, val lado: Lado) : Accion
    data object Robar : Accion
    data object Pasar : Accion
}

// ------------------------------- REGLAS -------------------------------

object ReglasDomino {

    fun todas(): List<Ficha> = (0..6).flatMap { a -> (a..6).map { b -> Ficha(a, b) } }

    /** [jugadores] solo se elige en LIBRE (de 2 a 4). */
    fun nuevaPartida(modo: Modo, nivel: Int, meta: Int, azar: Random = Random.Default, jugadores: Int = 3): EstadoDomino {
        val n = when (modo) { Modo.UNO -> 2; Modo.PAREJAS -> 4; Modo.LIBRE -> jugadores }
        require(n in 2..4)
        return repartir(modo, n, nivel, meta, empieza = null, azar = azar)
    }

    /** Revuelve y reparte 7 fichas a cada quien. */
    private fun repartir(
        modo: Modo, n: Int, nivel: Int, meta: Int, empieza: Int?, azar: Random,
        puntos: List<Int> = ceros(modo, n), numMano: Int = 1, manosGanadas: List<Int> = ceros(modo, n),
    ): EstadoDomino {
        val revueltas = todas().shuffled(azar)
        val manos = (0 until n).map { j -> ordenar(revueltas.subList(j * 7, j * 7 + 7)) }
        val monton = revueltas.drop(n * 7)
        var turno = empieza ?: 0
        var salida: Ficha? = null
        if (empieza == null) {
            // Primera mano: sale quien tenga la mula más alta, y la tiene que poner
            val mula = (6 downTo 0).map { Ficha(it, it) }.firstOrNull { m -> manos.any { m in it } }
                ?: manos.flatten().maxBy { it.puntos * 10 + it.b }
            turno = manos.indexOfFirst { mula in it }
            salida = mula
        }
        return EstadoDomino(
            modo = modo, nivel = nivel, meta = meta, manos = manos, monton = monton, cadena = emptyList(),
            turno = turno, salida = salida, noTiene = List(n) { emptySet() },
            puntos = puntos, numMano = numMano, manosGanadas = manosGanadas,
        )
    }

    private fun ceros(modo: Modo, n: Int) = List(if (modo == Modo.PAREJAS) 2 else n) { 0 }

    private fun ordenar(l: List<Ficha>) = l.sortedWith(compareBy({ it.a }, { it.b }))

    /** Siguiente mano: sale quien cerró la anterior (o el de menos puntos si hubo tranque). */
    fun siguienteMano(e: EstadoDomino, azar: Random = Random.Default): EstadoDomino {
        val r = e.resultado ?: return e
        val empieza = if (r.cerro >= 0) r.cerro else e.turno
        return repartir(e.modo, e.jugadores, e.nivel, e.meta, empieza, azar, e.puntos, e.numMano + 1, e.manosGanadas)
    }

    /** Puntas donde cabe una ficha. */
    fun lados(e: EstadoDomino, f: Ficha): List<Lado> {
        if (e.cadena.isEmpty()) return if (e.salida == null || e.salida == f) listOf(Lado.DER) else emptyList()
        val izq = e.izq!!
        val der = e.der!!
        val l = buildList {
            if (f.tiene(izq)) add(Lado.IZQ)
            if (f.tiene(der)) add(Lado.DER)
        }
        // Si las dos puntas son el mismo número, da igual dónde: se pone a la derecha
        return if (izq == der && l.size == 2) listOf(Lado.DER) else l
    }

    fun jugables(e: EstadoDomino, j: Int = e.turno) = e.manos[j].filter { lados(e, it).isNotEmpty() }

    fun puedeRobar(e: EstadoDomino) =
        e.resultado == null && e.modo != Modo.PAREJAS && e.monton.isNotEmpty() && jugables(e).isEmpty()

    fun puedePasar(e: EstadoDomino) =
        e.resultado == null && jugables(e).isEmpty() && (e.modo == Modo.PAREJAS || e.monton.isEmpty())

    private fun conAviso(e: EstadoDomino, j: Int, texto: String) = e.avisos.toMutableList().also { it[j] = texto }

    /** Aplica una acción del jugador en turno. Devuelve null si no se puede. */
    fun aplicar(e: EstadoDomino, a: Accion): EstadoDomino? = when (a) {
        is Accion.Jugar -> jugar(e, a.f, a.lado)
        Accion.Robar -> robar(e)
        Accion.Pasar -> pasar(e)
    }

    fun jugar(e: EstadoDomino, f: Ficha, lado: Lado): EstadoDomino? {
        if (e.resultado != null) return null
        val j = e.turno
        if (f !in e.manos[j] || lado !in lados(e, f)) return null
        val cadena = when {
            e.cadena.isEmpty() -> listOf(Puesta(f, f.a, f.b))
            lado == Lado.IZQ -> listOf(Puesta(f, f.otro(e.izq!!), e.izq!!)) + e.cadena
            else -> e.cadena + Puesta(f, e.der!!, f.otro(e.der!!))
        }
        val manos = e.manos.toMutableList().also { it[j] = it[j] - f }
        val nuevo = e.copy(
            manos = manos, cadena = cadena, pasesSeguidos = 0, salida = null,
            avisos = conAviso(e, j, ""), turno = (j + 1) % e.jugadores,
        )
        return when {
            manos[j].isEmpty() -> terminar(nuevo, cerro = j)
            cerrada(nuevo) -> terminar(nuevo, cerro = -1)
            else -> nuevo
        }
    }

    private fun robar(e: EstadoDomino): EstadoDomino? {
        if (!puedeRobar(e)) return null
        val j = e.turno
        val f = e.monton.last()
        val antes = e.avisos[j]
        val cuantas = if (antes.startsWith("Robó ")) antes.removePrefix("Robó ").toIntOrNull() ?: 0 else 0
        return e.copy(
            manos = e.manos.toMutableList().also { it[j] = ordenar(it[j] + f) },
            monton = e.monton.dropLast(1),
            noTiene = e.noTiene.toMutableList().also { it[j] = it[j] + setOfNotNull(e.izq, e.der) },
            avisos = conAviso(e, j, "Robó ${cuantas + 1}"),
        )
    }

    private fun pasar(e: EstadoDomino): EstadoDomino? {
        if (!puedePasar(e)) return null
        val j = e.turno
        val nuevo = e.copy(
            pasesSeguidos = e.pasesSeguidos + 1,
            noTiene = e.noTiene.toMutableList().also { it[j] = it[j] + setOfNotNull(e.izq, e.der) },
            avisos = conAviso(e, j, "¡Paso!"),
            turno = (j + 1) % e.jugadores,
        )
        return if (nuevo.pasesSeguidos >= e.jugadores) terminar(nuevo, cerro = -1) else nuevo
    }

    /** Tranque: las dos puntas son el mismo número y ya salieron sus 7 fichas. */
    private fun cerrada(e: EstadoDomino): Boolean {
        val n = e.izq ?: return false
        return n == e.der && e.cadena.count { it.f.tiene(n) } == 7
    }

    fun puntosEnMano(e: EstadoDomino, j: Int) = e.manos[j].sumOf { it.puntos }

    /** Cierra la mano y reparte los puntos. [cerro] = quien dominó, o -1 si fue tranque. */
    private fun terminar(e: EstadoDomino, cerro: Int): EstadoDomino {
        val porEquipo = List(e.equipos) { t -> (0 until e.jugadores).filter { e.equipo(it) == t }.sumOf { puntosEnMano(e, it) } }
        val menos = porEquipo.min()
        val ganador = when {
            cerro >= 0 -> e.equipo(cerro)
            porEquipo.count { it == menos } > 1 -> -1 // tranque empatado
            else -> porEquipo.indexOf(menos)
        }
        // Se lleva lo que les quedó a todos los rivales
        val puntos = if (ganador < 0) 0 else porEquipo.sum() - porEquipo[ganador]
        // En tranque sale después el jugador del equipo ganador con menos puntos
        val quienSale = if (cerro >= 0) cerro else if (ganador >= 0)
            (0 until e.jugadores).filter { e.equipo(it) == ganador }.minBy { puntosEnMano(e, it) } else -1
        val total = e.puntos.toMutableList()
        val ganadas = e.manosGanadas.toMutableList()
        if (ganador >= 0) {
            total[ganador] += puntos
            ganadas[ganador]++
        }
        return e.copy(
            puntos = total, manosGanadas = ganadas,
            resultado = ResultadoMano(ganador, puntos, cerro < 0, quienSale),
        )
    }

    // ------------------------------- COMPUTADORA -------------------------------

    /** Qué hace la computadora (o la pista para ti, con nivel difícil). */
    fun decidir(e: EstadoDomino, nivel: Int = e.nivel, azar: Random = Random.Default): Accion {
        val j = e.turno
        val opciones = jugables(e, j).flatMap { f -> lados(e, f).map { Accion.Jugar(f, it) } }
        if (opciones.isEmpty()) return if (puedeRobar(e)) Accion.Robar else Accion.Pasar
        return when (nivel) {
            0 -> opciones.random(azar)
            1 -> opciones.maxBy { it.f.puntos + (if (it.f.doble) 5 else 0) + azar.nextDouble() }
            else -> opciones.maxBy { valor(e, j, it) + azar.nextDouble() * 0.5 }
        }
    }

    /** Qué tan buena es una jugada para el nivel difícil. */
    private fun valor(e: EstadoDomino, j: Int, a: Accion.Jugar): Double {
        val f = a.f
        // Puntas que quedarían
        val (pi, pd) = when {
            e.cadena.isEmpty() -> f.a to f.b
            a.lado == Lado.IZQ -> f.otro(e.izq!!) to e.der!!
            else -> e.izq!! to f.otro(e.der!!)
        }
        var v = f.puntos.toDouble()                       // soltar las pesadas
        if (f.doble) v += 6                                 // las mulas se atoran: mejor soltarlas
        val resto = e.manos[j] - f
        v += 3 * resto.count { it.tiene(pi) || it.tiene(pd) } // poder seguir jugando
        for (otro in 0 until e.jugadores) {
            if (otro == j) continue
            val falta = listOf(pi, pd).count { it in e.noTiene[otro] }
            if (e.equipo(otro) == e.equipo(j)) v -= 3 * falta // no ahorcar al compa
            else v += 4 * falta                               // cerrarle el paso al rival
        }
        return v
    }

    /** La mejor jugada para ti (nivel difícil). */
    fun pista(e: EstadoDomino): Accion = decidir(e, nivel = 2, azar = Random(0))
}

// ------------------------------- GUARDADO -------------------------------

/** Convierte la partida en texto corto para guardarla en el teléfono. */
object GuardadoDomino {
    private fun f(x: Ficha) = if (x == TAPADA) "xx" else "${x.a}${x.b}"
    private fun lista(l: List<Ficha>) = l.joinToString(" ") { f(it) }
    private fun leerFicha(s: String) = if (s == "xx") TAPADA else Ficha(s[0].digitToInt(), s[1].digitToInt())
    private fun leerLista(s: String) = if (s.isBlank()) emptyList() else s.split(" ").map(::leerFicha)

    fun aTexto(e: EstadoDomino): String = listOf(
        e.modo.name, e.nivel, e.meta, e.turno, e.pasesSeguidos, e.salida?.let(::f) ?: "",
        e.puntos.joinToString(","), e.numMano, e.manosGanadas.joinToString(","),
        lista(e.monton),
        e.cadena.joinToString(" ") { "${f(it.f)}${it.izq}${it.der}" },
        e.manos.joinToString(";") { lista(it) },
        e.noTiene.joinToString(";") { it.sorted().joinToString("") },
        e.resultado?.let { "${it.ganador},${it.puntos},${if (it.tranque) 1 else 0},${it.cerro}" } ?: "",
    ).joinToString("|")

    fun deTexto(t: String): EstadoDomino? = runCatching {
        val p = t.split("|")
        require(p.size == 14)
        val manos = p[11].split(";").map(::leerLista)
        EstadoDomino(
            modo = Modo.valueOf(p[0]), nivel = p[1].toInt(), meta = p[2].toInt(), turno = p[3].toInt(),
            pasesSeguidos = p[4].toInt(), salida = p[5].takeIf { it.isNotEmpty() }?.let(::leerFicha),
            puntos = p[6].split(",").map { it.toInt() }, numMano = p[7].toInt(),
            manosGanadas = p[8].split(",").map { it.toInt() },
            monton = leerLista(p[9]),
            cadena = if (p[10].isBlank()) emptyList() else p[10].split(" ").map {
                Puesta(leerFicha(it), it[2].digitToInt(), it[3].digitToInt())
            },
            manos = manos,
            noTiene = p[12].split(";").map { s -> s.map { it.digitToInt() }.toSet() },
            resultado = p[13].takeIf { it.isNotEmpty() }?.split(",")?.let {
                ResultadoMano(it[0].toInt(), it[1].toInt(), it[2] == "1", it[3].toInt())
            },
        )
    }.getOrNull()
}
