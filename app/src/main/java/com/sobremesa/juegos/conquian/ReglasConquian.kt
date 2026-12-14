package com.sobremesa.juegos.conquian

import kotlin.random.Random

// ------------------------------- CARTAS -------------------------------

/**
 * Baraja española de 40. Cada carta es un número: palo * 10 + lugar, con los palos
 * 0 oros, 1 copas, 2 espadas, 3 bastos, y los lugares 0-6 (as a 7), 7 sota, 8 caballo, 9 rey.
 */
object Baraja {
    val PALOS = listOf("oros", "copas", "espadas", "bastos")
    val NOMBRES = listOf("As", "Dos", "Tres", "Cuatro", "Cinco", "Seis", "Siete", "Sota", "Caballo", "Rey")
    private val NUMEROS = listOf(1, 2, 3, 4, 5, 6, 7, 10, 11, 12)

    fun palo(c: Int) = c / 10
    fun lugar(c: Int) = c % 10
    fun numero(c: Int) = NUMEROS[lugar(c)]
    fun nombre(c: Int) = "${NOMBRES[lugar(c)]} de ${PALOS[palo(c)]}"
}

// ------------------------------- MODELO -------------------------------

enum class FaseConquian {
    /** Al empezar: todos pasan una carta al de su derecha. */
    CAMBIO,
    /** Toca abrir una carta del mazo. */
    ABRIR,
    /** El primero de la fila decide si quiere la carta abierta. */
    OFERTA,
    /** Quien acaba de bajar tira una carta de su mano. */
    TIRAR,
    FIN,
}

/** La carta que está a la vista en el centro. [de]: quién la abrió o la tiró. */
data class Abierta(val carta: Int, val de: Int, val delMazo: Boolean)

/** Una forma de usar la carta abierta: qué cartas salen de la mano y cómo queda todo lo bajado. */
data class Bajada(val deMano: List<Int>, val juegos: List<List<Int>>)

data class OpcionesConquian(val jugadores: Int, val meta: Int, val cambio: Boolean, val obligada: Boolean)

/**
 * Estado completo. El jugador 0 eres tú; el 1 está a tu derecha, y así sigue.
 * Con 4 jugadores, uno ([espera]) empieza sin cartas: cuando se juntan 8 tiradas
 * ("la basura"), esas son su mano y entra a jugar.
 */
data class EstadoConquian(
    val op: OpcionesConquian,
    val manos: List<List<Int>>,
    /** Juegos que cada quien ya bajó. */
    val bajadas: List<List<List<Int>>>,
    val mazo: List<Int>,
    val tiradas: List<Int>,
    val turno: Int,
    val fase: FaseConquian,
    val abierta: Abierta? = null,
    /** A quiénes falta preguntarles por la carta abierta, en orden. */
    val fila: List<Int> = emptyList(),
    /** Quién espera la basura, o -1 si ya entró (o no hay). */
    val espera: Int = -1,
    /** A quién le tocó esperar en esta mano, para rotarlo en la siguiente. */
    val ultimaEspera: Int = -1,
    /** Quién ganó la mano; -1 si se acabó el mazo. Solo vale en FIN. */
    val ganador: Int = -1,
    val victorias: List<Int>,
    val numMano: Int = 1,
    val avisos: List<String> = List(manos.size) { "" },
) {
    val jugadores get() = manos.size
    fun juega(j: Int) = j != espera
    fun siguiente(j: Int): Int { var k = (j + 1) % jugadores; while (!juega(k)) k = (k + 1) % jugadores; return k }

    /** Quién debe hacer algo: -1 si el paso es automático (abrir el mazo) o si ya acabó. */
    val leToca: Int
        get() = when (fase) {
            FaseConquian.CAMBIO -> if (juega(0)) 0 else -1
            FaseConquian.OFERTA -> fila.first()
            FaseConquian.TIRAR -> turno
            else -> -1
        }

    val terminada get() = fase == FaseConquian.FIN && if (ganador < 0) op.meta == 1 else victorias[ganador] >= op.meta
}

// ------------------------------- REGLAS -------------------------------

object ReglasConquian {
    const val EN_MANO = 8
    /** Con cuántas cartas abajo se gana: las 8 tuyas y una de la mesa. */
    const val PARA_GANAR = 9

    fun nuevaPartida(op: OpcionesConquian, espera: Int = 3, azar: Random = Random.Default): EstadoConquian {
        require(op.jugadores in 2..4)
        return repartir(op, if (op.jugadores == 4) espera else -1, List(op.jugadores) { 0 }, 1, azar)
    }

    private fun repartir(op: OpcionesConquian, espera: Int, victorias: List<Int>, numMano: Int, azar: Random): EstadoConquian {
        val n = op.jugadores
        val revueltas = (0 until 40).shuffled(azar)
        var usadas = 0
        val manos = List(n) { j -> if (j == espera) emptyList() else revueltas.subList(usadas, usadas + EN_MANO).also { usadas += EN_MANO } }
        val e = EstadoConquian(
            op, manos, List(n) { emptyList() }, revueltas.drop(usadas), emptyList(), 0,
            if (op.cambio) FaseConquian.CAMBIO else FaseConquian.ABRIR,
            espera = espera, ultimaEspera = espera, victorias = victorias, numMano = numMano,
        )
        // En cada mano abre el siguiente
        return e.copy(turno = e.siguiente((numMano - 2 + n) % n))
    }

    fun siguienteMano(e: EstadoConquian, azar: Random = Random.Default): EstadoConquian =
        if (e.fase != FaseConquian.FIN) e
        else repartir(e.op, if (e.jugadores == 4) (e.ultimaEspera + 1) % 4 else -1, e.victorias, e.numMano + 1, azar)

    /**
     * Parte [cartas] en juegos válidos: 3 o 4 del mismo número, o 3 o más seguidas
     * del mismo palo. Devuelve null si no se puede usar todas.
     */
    fun agrupar(cartas: List<Int>): List<List<Int>>? {
        if (cartas.isEmpty()) return emptyList()
        if (cartas.size < 3) return null
        val l = cartas.sorted()
        val c = l[0]
        fun probar(m: List<Int>) = agrupar(l - m.toSet())?.let { listOf(m) + it }
        val iguales = l.drop(1).filter { it % 10 == c % 10 }
        if (iguales.size == 3) {
            probar(listOf(c) + iguales)?.let { return it }
            for (sin in iguales) probar(listOf(c) + (iguales - sin))?.let { return it }
        } else if (iguales.size == 2) probar(listOf(c) + iguales)?.let { return it }
        // La más chica que queda solo puede ser el principio de una corrida
        val corrida = mutableListOf(c)
        var x = c + 1
        while (x % 10 != 0 && x in l) {
            corrida += x++
            if (corrida.size >= 3) probar(corrida.toList())?.let { return it }
        }
        return null
    }

    /** Todas las formas en que [j] puede usar la carta [c] (siempre bajándola, nunca a la mano). */
    fun formas(e: EstadoConquian, j: Int, c: Int): List<Bajada> {
        val base = e.bajadas[j].flatten() + c
        val mano = e.manos[j]
        return (0 until (1 shl mano.size)).mapNotNull { bits ->
            val sub = mano.filterIndexed { i, _ -> bits shr i and 1 == 1 }
            agrupar(base + sub)?.let { Bajada(sub, it) }
        }
    }

    /** ¿La carta abierta le queda a lo que [j] ya bajó? Entonces la tiene que tomar. */
    fun esObligada(e: EstadoConquian, j: Int): Boolean {
        val c = e.abierta?.carta ?: return false
        return e.op.obligada && e.bajadas[j].isNotEmpty() && agrupar(e.bajadas[j].flatten() + c) != null
    }

    private fun avisar(e: EstadoConquian, j: Int, texto: String) = List(e.jugadores) { if (it == j) texto else e.avisos[it] }
    private fun <T> con(l: List<T>, j: Int, v: T) = l.mapIndexed { i, x -> if (i == j) v else x }

    /** Todos pasan una carta a la vez. [mia]: la que escogiste tú (null si la escoge la computadora). */
    fun cambiar(e: EstadoConquian, mia: Int?, azar: Random = Random.Default): EstadoConquian? {
        if (e.fase != FaseConquian.CAMBIO || (mia != null && mia !in e.manos[0])) return null
        val dan = e.manos.indices.map { j -> if (e.manos[j].isEmpty()) null else if (j == 0 && mia != null) mia else peor(e, j, azar) }
        val manos = e.manos.map { it.toMutableList() }
        dan.forEachIndexed { j, c -> if (c != null) { manos[j] -= c; manos[e.siguiente(j)] += c } }
        return e.copy(manos = manos, fase = FaseConquian.ABRIR, avisos = List(e.jugadores) { if (dan[it] != null) "Pasó una" else "" })
    }

    private fun vuelta(e: EstadoConquian, desde: Int, incluido: Boolean): List<Int> = buildList {
        if (incluido) add(desde)
        var k = e.siguiente(desde)
        while (k != desde) { add(k); k = e.siguiente(k) }
    }

    fun abrir(e: EstadoConquian): EstadoConquian? {
        if (e.fase != FaseConquian.ABRIR) return null
        if (e.mazo.isEmpty()) return e.copy(fase = FaseConquian.FIN, ganador = -1)
        return e.copy(
            mazo = e.mazo.dropLast(1), abierta = Abierta(e.mazo.last(), e.turno, true),
            fila = vuelta(e, e.turno, true), fase = FaseConquian.OFERTA, avisos = List(e.jugadores) { "" },
        )
    }

    fun pasar(e: EstadoConquian): EstadoConquian? {
        if (e.fase != FaseConquian.OFERTA || esObligada(e, e.fila[0])) return null
        val avisos = avisar(e, e.fila[0], "Paso")
        val fila = e.fila.drop(1)
        if (fila.isNotEmpty()) return e.copy(fila = fila, avisos = avisos)
        // Nadie la quiso: se va con las tiradas
        val sin = e.copy(
            tiradas = e.tiradas + e.abierta!!.carta, abierta = null, fila = emptyList(), fase = FaseConquian.ABRIR, avisos = avisos,
        )
        if (e.espera < 0 || sin.tiradas.size < EN_MANO) return sin.copy(turno = e.siguiente(e.abierta.de))
        // Ya se juntó la basura: entra el cuarto jugador con esas cartas
        val entra = sin.copy(
            manos = con(e.manos, e.espera, sin.tiradas.take(EN_MANO)), tiradas = sin.tiradas.drop(EN_MANO),
            espera = -1, avisos = avisar(sin, e.espera, "¡Entro!"),
        )
        return entra.copy(turno = entra.siguiente(e.abierta.de))
    }

    /** El primero de la fila baja la carta abierta junto con [deMano]. */
    fun bajar(e: EstadoConquian, deMano: List<Int>): EstadoConquian? {
        if (e.fase != FaseConquian.OFERTA) return null
        val j = e.fila[0]
        if (deMano.toSet().size != deMano.size || !e.manos[j].containsAll(deMano)) return null
        val juegos = agrupar(e.bajadas[j].flatten() + e.abierta!!.carta + deMano) ?: return null
        val mano = e.manos[j] - deMano.toSet()
        val nuevo = e.copy(
            manos = con(e.manos, j, mano), bajadas = con(e.bajadas, j, juegos), abierta = null, fila = emptyList(),
            turno = j, fase = FaseConquian.TIRAR, avisos = avisar(e, j, "¡Me sirve!"),
        )
        // Sin cartas en la mano y con una más de la mesa: ya son 9 abajo
        return if (mano.isEmpty()) nuevo.copy(fase = FaseConquian.FIN, ganador = j, victorias = con(e.victorias, j, e.victorias[j] + 1)) else nuevo
    }

    fun tirar(e: EstadoConquian, c: Int): EstadoConquian? {
        val j = e.turno
        if (e.fase != FaseConquian.TIRAR || c !in e.manos[j]) return null
        return e.copy(
            manos = con(e.manos, j, e.manos[j] - c), abierta = Abierta(c, j, false), fila = vuelta(e, j, false),
            fase = FaseConquian.OFERTA, avisos = List(e.jugadores) { if (it == j) "Tiré" else "" },
        )
    }

    // ------------------------------- COMPUTADORA -------------------------------

    /** Qué tanto conviene guardar [c]: cuántas parecidas o vecinas tiene. Solo mira lo suyo. */
    private fun valor(e: EstadoConquian, j: Int, c: Int): Double = (e.manos[j] + e.bajadas[j].flatten()).sumOf { x ->
        when {
            x == c -> 0.0
            x % 10 == c % 10 -> 2.0
            x / 10 == c / 10 && kotlin.math.abs(x - c) == 1 -> 2.5
            x / 10 == c / 10 && kotlin.math.abs(x - c) == 2 -> 1.2
            else -> 0.0
        }
    }

    /** La carta que menos le sirve a [j]. */
    fun peor(e: EstadoConquian, j: Int, azar: Random = Random.Default): Int =
        e.manos[j].map { it to valor(e, j, it) + azar.nextDouble() * 0.4 }.minBy { it.second }.first

    /** La bajada que más cartas saca de la mano, o null si la carta no sirve. */
    fun mejor(e: EstadoConquian, j: Int): Bajada? = e.abierta?.let { a -> formas(e, j, a.carta).maxByOrNull { it.deMano.size } }

    /** Un paso de la computadora (o el de abrir el mazo). */
    fun avanzar(e: EstadoConquian, azar: Random = Random.Default): EstadoConquian? = when (e.fase) {
        FaseConquian.CAMBIO -> cambiar(e, null, azar)
        FaseConquian.ABRIR -> abrir(e)
        FaseConquian.OFERTA -> mejor(e, e.fila[0])?.let { bajar(e, it.deMano) } ?: pasar(e)
        FaseConquian.TIRAR -> tirar(e, peor(e, e.turno, azar))
        FaseConquian.FIN -> null
    }
}

// ------------------------------- GUARDADO -------------------------------

/** Convierte la partida en texto corto para guardarla en el teléfono. */
object GuardadoConquian {
    private fun lista(l: List<Int>) = l.joinToString(" ")
    private fun leer(s: String) = if (s.isBlank()) emptyList() else s.split(" ").map { it.toInt() }

    fun aTexto(e: EstadoConquian): String = listOf(
        e.op.jugadores, e.op.meta, if (e.op.cambio) 1 else 0, if (e.op.obligada) 1 else 0,
        e.manos.joinToString(";", transform = ::lista),
        e.bajadas.joinToString(";") { it.joinToString(",", transform = ::lista) },
        lista(e.mazo), lista(e.tiradas), e.turno, e.fase.name,
        e.abierta?.let { "${it.carta} ${it.de} ${if (it.delMazo) 1 else 0}" } ?: "",
        lista(e.fila), e.espera, e.ultimaEspera, e.ganador, lista(e.victorias), e.numMano,
    ).joinToString("|")

    fun deTexto(t: String): EstadoConquian? = runCatching {
        val p = t.split("|")
        require(p.size == 17)
        EstadoConquian(
            OpcionesConquian(p[0].toInt(), p[1].toInt(), p[2] == "1", p[3] == "1"),
            p[4].split(";").map(::leer),
            p[5].split(";").map { j -> if (j.isBlank()) emptyList() else j.split(",").map(::leer) },
            leer(p[6]), leer(p[7]), p[8].toInt(), FaseConquian.valueOf(p[9]),
            leer(p[10]).takeIf { it.isNotEmpty() }?.let { Abierta(it[0], it[1], it[2] == 1) },
            leer(p[11]), p[12].toInt(), p[13].toInt(), p[14].toInt(), leer(p[15]), p[16].toInt(),
        ).also { require(it.manos.size == it.op.jugadores && it.bajadas.size == it.manos.size && it.victorias.size == it.manos.size) }
    }.getOrNull()
}
