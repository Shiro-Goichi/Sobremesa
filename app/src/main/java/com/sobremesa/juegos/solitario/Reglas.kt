package com.sobremesa.juegos.solitario

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

// ------------------------------- MODELO -------------------------------

enum class Palo(val simbolo: String, val rojo: Boolean) {
    PICAS("♠", false), CORAZONES("♥", true), DIAMANTES("♦", true), TREBOLES("♣", false)
}

data class Carta(val valor: Int, val palo: Palo, val bocaArriba: Boolean = false) {
    /** Identificador único de la carta (no cambia al voltearla). */
    val id: Int get() = valor * 10 + palo.ordinal
    val nombre: String get() = when (valor) { 1 -> "A"; 11 -> "J"; 12 -> "Q"; 13 -> "K"; else -> valor.toString() }
}

/** Lugares de la mesa. En Columna, [desde] es la carta desde donde se toma. */
sealed interface Lugar {
    data object Mazo : Lugar
    data object Descarte : Lugar
    data class Base(val i: Int) : Lugar
    data class Columna(val i: Int, val desde: Int = 0) : Lugar
}

/** Una jugada sugerida. Si origen es Mazo, la pista es "voltea del mazo". */
data class Jugada(val origen: Lugar, val destino: Lugar)

/**
 * Estado completo de una partida. La última carta de cada lista es la de arriba.
 * Las bases van por palo: base i = Palo.entries[i].
 */
data class Estado(
    val mazo: List<Carta>,
    val descarte: List<Carta>,
    val bases: List<List<Carta>>,
    val columnas: List<List<Carta>>,
    val robar3: Boolean,
    val movimientos: Int = 0,
    val segundos: Int = 0,
) {
    val ganado: Boolean get() = bases.all { it.size == 13 }

    /** Ya no hay cartas ocultas ni en el mazo: se puede terminar solo. */
    val sePuedeTerminar: Boolean
        get() = !ganado && mazo.isEmpty() && descarte.isEmpty() && columnas.all { c -> c.all { it.bocaArriba } }
}

// ------------------------------- REGLAS -------------------------------

object Reglas {

    /** Reparte una partida nueva de Klondike. */
    fun nueva(robar3: Boolean, azar: Random = Random.Default): Estado {
        val baraja = Palo.entries.flatMap { p -> (1..13).map { Carta(it, p) } }.shuffled(azar).toMutableList()
        val columnas = (0 until 7).map { i ->
            List(i + 1) { j -> baraja.removeAt(baraja.lastIndex).copy(bocaArriba = j == i) }
        }
        return Estado(mazo = baraja.toList(), descarte = emptyList(), bases = List(4) { emptyList() }, columnas = columnas, robar3 = robar3)
    }

    private fun cabeEnBase(c: Carta, base: List<Carta>, i: Int) = c.palo.ordinal == i && base.size == c.valor - 1

    private fun cabeEnColumna(c: Carta, col: List<Carta>): Boolean {
        if (col.isEmpty()) return c.valor == 13
        val arriba = col.last()
        return arriba.bocaArriba && arriba.palo.rojo != c.palo.rojo && arriba.valor == c.valor + 1
    }

    /** Cartas que se llevan al tomar de un lugar. */
    fun cartasDe(e: Estado, o: Lugar): List<Carta> = when (o) {
        Lugar.Descarte -> e.descarte.takeLast(1)
        is Lugar.Base -> e.bases[o.i].takeLast(1)
        is Lugar.Columna -> {
            val c = e.columnas[o.i]
            if (o.desde in c.indices && c[o.desde].bocaArriba) c.subList(o.desde, c.size).toList() else emptyList()
        }
        Lugar.Mazo -> emptyList()
    }

    /** Voltea 1 o 3 cartas del mazo; si está vacío, regresa el descarte al mazo. */
    fun robar(e: Estado): Estado? {
        if (e.mazo.isEmpty()) {
            if (e.descarte.isEmpty()) return null
            return e.copy(
                mazo = e.descarte.reversed().map { it.copy(bocaArriba = false) },
                descarte = emptyList(), movimientos = e.movimientos + 1,
            )
        }
        val n = if (e.robar3) 3 else 1
        val tomadas = e.mazo.takeLast(n).reversed().map { it.copy(bocaArriba = true) }
        return e.copy(mazo = e.mazo.dropLast(tomadas.size), descarte = e.descarte + tomadas, movimientos = e.movimientos + 1)
    }

    /** Mueve cartas de [o] a [d]. Devuelve null si no se puede. */
    fun mover(e: Estado, o: Lugar, d: Lugar): Estado? {
        val cartas = cartasDe(e, o)
        if (cartas.isEmpty()) return null
        val cabe = when (d) {
            is Lugar.Base -> o !is Lugar.Base && cartas.size == 1 && cabeEnBase(cartas[0], e.bases[d.i], d.i)
            is Lugar.Columna -> !(o is Lugar.Columna && o.i == d.i) && cabeEnColumna(cartas[0], e.columnas[d.i])
            else -> false
        }
        if (!cabe) return null

        // Quitar del origen
        var descarte = e.descarte
        val bases = e.bases.toMutableList()
        val cols = e.columnas.toMutableList()
        when (o) {
            Lugar.Descarte -> descarte = descarte.dropLast(1)
            is Lugar.Base -> bases[o.i] = bases[o.i].dropLast(1)
            is Lugar.Columna -> {
                val resto = cols[o.i].subList(0, o.desde).toList()
                // Si queda una carta boca abajo arriba, se voltea
                cols[o.i] = if (resto.isNotEmpty() && !resto.last().bocaArriba) resto.dropLast(1) + resto.last().copy(bocaArriba = true) else resto
            }
            Lugar.Mazo -> return null
        }
        // Poner en el destino
        when (d) {
            is Lugar.Base -> bases[d.i] = bases[d.i] + cartas
            is Lugar.Columna -> cols[d.i] = cols[d.i] + cartas
            else -> return null
        }
        return e.copy(descarte = descarte, bases = bases, columnas = cols, movimientos = e.movimientos + 1)
    }

    /** Mejor destino al tocar una carta: primero la base, luego otra columna. */
    fun destinoAuto(e: Estado, o: Lugar): Lugar? {
        val cartas = cartasDe(e, o)
        if (cartas.isEmpty()) return null
        if (cartas.size == 1 && o !is Lugar.Base) {
            val b = Lugar.Base(cartas[0].palo.ordinal)
            if (mover(e, o, b) != null) return b
        }
        // Columnas con cartas primero, las vacías al final
        val orden = (0 until 7).sortedBy { if (e.columnas[it].isEmpty()) 1 else 0 }
        for (i in orden) {
            // No sirve pasar un Rey que ya está al fondo a otra columna vacía
            if (e.columnas[i].isEmpty() && o is Lugar.Columna && o.desde == 0) continue
            val d = Lugar.Columna(i)
            if (mover(e, o, d) != null) return d
        }
        return null
    }

    /** Pista rápida sin búsqueda (por si la búsqueda completa no alcanza). */
    private fun pistaRapida(e: Estado): Jugada? {
        val origenes = buildList {
            add(Lugar.Descarte)
            e.columnas.forEachIndexed { i, c ->
                val primera = c.indexOfFirst { it.bocaArriba }
                if (primera >= 0) {
                    add(Lugar.Columna(i, c.lastIndex))
                    if (primera != c.lastIndex) add(Lugar.Columna(i, primera))
                }
            }
        }
        // 1) Algo que suba a las bases
        for (o in origenes) {
            val c = cartasDe(e, o)
            if (c.size == 1) {
                val b = Lugar.Base(c[0].palo.ordinal)
                if (mover(e, o, b) != null) return Jugada(o, b)
            }
        }
        // 2) Mover entre columnas solo si destapa una carta; o sacar del descarte
        for (o in origenes) {
            if (o is Lugar.Columna) {
                val col = e.columnas[o.i]
                if (o.desde == 0) continue
                if (col[o.desde - 1].bocaArriba) continue // no destaparía nada
            }
            for (i in 0 until 7) {
                val d = Lugar.Columna(i)
                if (mover(e, o, d) != null) return Jugada(o, d)
            }
        }
        // 3) Voltear del mazo
        if (e.mazo.isNotEmpty() || e.descarte.isNotEmpty()) return Jugada(Lugar.Mazo, Lugar.Mazo)
        return null
    }

    /**
     * Todas las jugadas posibles desde un estado, cada una con su resultado.
     * Primero las de cartas y al final voltear el mazo (así la pista prefiere mover cartas).
     */
    private fun siguientes(e: Estado, cache: CacheMazo): List<Pair<Jugada, Estado>> = buildList {
        val origenes = buildList {
            add(Lugar.Descarte)
            repeat(4) { add(Lugar.Base(it)) }
            e.columnas.forEachIndexed { i, c ->
                c.indices.filter { c[it].bocaArriba }.forEach { j -> add(Lugar.Columna(i, j)) }
            }
        }
        for (o in origenes) {
            val cartas = cartasDe(e, o)
            if (cartas.isEmpty()) continue
            val base = Lugar.Base(cartas[0].palo.ordinal)
            mover(e, o, base)?.let { add(Jugada(o, base) to it) }
            for (i in 0 until 7) {
                // Pasar un Rey del fondo a otra columna vacía no cambia nada
                if (o is Lugar.Columna && o.desde == 0 && e.columnas[i].isEmpty()) continue
                val d = Lugar.Columna(i)
                mover(e, o, d)?.let { add(Jugada(o, d) to it) }
            }
        }
        // Cartas del mazo: en vez de contar cada vuelta como posición, se toma
        // "puedo sacar esta carta" directo (la pista dice entonces "voltea el mazo")
        for ((mazo, descarte) in vueltasDelMazo(e, cache)) {
            val s = e.copy(mazo = mazo, descarte = descarte)
            val c = descarte.last()
            mover(s, Lugar.Descarte, Lugar.Base(c.palo.ordinal))?.let { add(Jugada(Lugar.Mazo, Lugar.Mazo) to it) }
            for (i in 0 until 7) mover(s, Lugar.Descarte, Lugar.Columna(i))?.let { add(Jugada(Lugar.Mazo, Lugar.Mazo) to it) }
        }
    }

    /**
     * Cada carta distinta que puede quedar arriba del descarte dándole vueltas al mazo,
     * con cómo quedan el mazo y el descarte en ese momento. Se guarda para no repetirlo.
     */
    private fun vueltasDelMazo(e: Estado, cache: CacheMazo): List<Pair<List<Carta>, List<Carta>>> =
        cache.getOrPut(e.mazo to e.descarte) {
            val vistas = HashSet<Int>()
            e.descarte.lastOrNull()?.let { vistas.add(it.id) } // esa ya se revisa como "descarte"
            val res = ArrayList<Pair<List<Carta>, List<Carta>>>()
            var s = e
            repeat((e.mazo.size + e.descarte.size) * 2 + 2) {
                s = robar(s) ?: return@getOrPut res
                val arriba = s.descarte.lastOrNull() ?: return@repeat
                if (vistas.add(arriba.id)) res.add(s.mazo to s.descarte)
            }
            res
        }


    /** Resultado de buscar si se puede avanzar. */
    sealed interface Busqueda {
        /** Hay forma de avanzar; [primera] es el primer paso del camino más corto. */
        data class Avance(val primera: Jugada) : Busqueda
        /** Se revisó todo y no hay forma de avanzar. */
        data object SinAvance : Busqueda
        /** Eran demasiadas posiciones para revisarlas todas. */
        data object NoSe : Busqueda
    }

    /**
     * Prueba todas las jugadas posibles (hasta un límite), a lo ancho, buscando
     * destapar una carta o subir más cartas a las bases.
     */
    fun buscarAvance(e: Estado, cancelado: () -> Boolean = { false }): Busqueda {
        fun ocultas(s: Estado) = s.columnas.sumOf { c -> c.count { !it.bocaArriba } }
        fun enBases(s: Estado) = s.bases.sumOf { it.size }
        val ocultas0 = ocultas(e)
        val bases0 = enBases(e)
        // Movimientos y tiempo no cuentan para comparar posiciones
        fun llave(s: Estado) = s.copy(movimientos = 0, segundos = 0)

        val cache = CacheMazo()
        val vistos = HashSet<Estado>()
        // Cada posición recuerda cuál fue el primer paso para llegar a ella
        val cola = ArrayDeque<Pair<Estado, Jugada?>>()
        vistos.add(llave(e))
        cola.addLast(e to null)
        while (cola.isNotEmpty()) {
            if (vistos.size > LIMITE_BUSQUEDA || cancelado()) return Busqueda.NoSe
            val (s, primera) = cola.removeFirst()
            for ((jugada, n) in siguientes(s, cache)) {
                val paso = primera ?: jugada
                if (ocultas(n) < ocultas0 || enBases(n) > bases0 || n.sePuedeTerminar) return Busqueda.Avance(paso)
                if (vistos.add(llave(n))) cola.addLast(n to paso)
            }
        }
        return Busqueda.SinAvance
    }

    /**
     * Revisa a fondo si ya no hay forma de avanzar. Solo responde true si lo revisó
     * TODO y no encontró nada; si llega al límite, responde false para no dar falsa alarma.
     */
    fun sinJugadas(e: Estado, cancelado: () -> Boolean = { false }): Boolean {
        if (e.ganado || e.sePuedeTerminar) return false
        return buscarAvance(e, cancelado) == Busqueda.SinAvance
    }

    /** Pista lista: el primer paso del camino que sí avanza. Si no se pudo revisar todo, usa la rápida. */
    fun pista(e: Estado, cancelado: () -> Boolean = { false }): Jugada? {
        if (e.ganado) return null
        return when (val b = buscarAvance(e, cancelado)) {
            is Busqueda.Avance -> b.primera
            Busqueda.SinAvance -> null
            Busqueda.NoSe -> pistaRapida(e)
        }
    }

    private const val LIMITE_BUSQUEDA = 40_000

    /** Un paso de "terminar solo": sube una carta a su base. */
    fun pasoTerminar(e: Estado): Estado? {
        // Primero la carta más baja, para que suban en orden
        val candidatas = (0 until 7).filter { e.columnas[it].isNotEmpty() }.sortedBy { e.columnas[it].last().valor }
        for (i in candidatas) {
            val col = e.columnas[i]
            val r = mover(e, Lugar.Columna(i, col.lastIndex), Lugar.Base(col.last().palo.ordinal))
            if (r != null) return r
        }
        return null
    }
}

// ------------------------------- GUARDADO -------------------------------

/** Convierte una partida en texto corto para guardarla en el teléfono. */
object Guardado {
    private fun carta(c: Carta) = "${c.valor}.${c.palo.ordinal}.${if (c.bocaArriba) 1 else 0}"
    private fun pila(l: List<Carta>) = l.joinToString(",") { carta(it) }

    fun aTexto(e: Estado): String =
        (listOf(if (e.robar3) "3" else "1", e.movimientos.toString(), e.segundos.toString(), pila(e.mazo), pila(e.descarte)) +
            e.bases.map(::pila) + e.columnas.map(::pila)).joinToString("|")

    fun deTexto(t: String): Estado? = runCatching {
        val p = t.split("|")
        require(p.size == 16)
        fun pila(s: String) = if (s.isEmpty()) emptyList() else s.split(",").map {
            val (v, pa, u) = it.split(".")
            Carta(v.toInt(), Palo.entries[pa.toInt()], u == "1")
        }
        Estado(
            mazo = pila(p[3]), descarte = pila(p[4]),
            bases = (5..8).map { pila(p[it]) }, columnas = (9..15).map { pila(p[it]) },
            robar3 = p[0] == "3", movimientos = p[1].toInt(), segundos = p[2].toInt(),
        )
    }.getOrNull()
}

// ------------------------------- PARTIDA -------------------------------

/**
 * Partida en curso: guarda el historial para deshacer y avisa para guardar.
 * El reloj va aparte del estado para que la mesa no se redibuje cada segundo.
 */
class JuegoSolitario(
    inicial: Estado,
    private val guardar: (Estado?) -> Unit,
    /** Avisa cuando se gana: segundos y movimientos. */
    private val alGanar: (Int, Int) -> Unit = { _, _ -> },
) {
    var estado by mutableStateOf(inicial)
        private set
    var segundos by mutableIntStateOf(inicial.segundos)
        private set
    var pista by mutableStateOf<Jugada?>(null)
    var puedeDeshacer by mutableStateOf(false)
        private set
    private val historial = ArrayDeque<Estado>()

    private fun guardarAhora() = guardar(if (estado.ganado) null else estado.copy(segundos = segundos))

    private fun aplicar(nuevo: Estado?): Boolean {
        if (nuevo == null) return false
        historial.addLast(estado)
        if (historial.size > 300) historial.removeFirst()
        estado = nuevo
        puedeDeshacer = true
        pista = null
        if (nuevo.ganado) alGanar(segundos, nuevo.movimientos)
        guardarAhora()
        return true
    }

    fun robar() = aplicar(Reglas.robar(estado))

    /** Toca una carta: se mueve sola al mejor lugar. */
    fun tocar(o: Lugar): Boolean {
        val d = Reglas.destinoAuto(estado, o) ?: return false
        return aplicar(Reglas.mover(estado, o, d))
    }

    /** Mueve a un lugar elegido (al soltar una carta arrastrada). */
    fun moverA(o: Lugar, d: Lugar) = aplicar(Reglas.mover(estado, o, d))

    fun pasoTerminar() = aplicar(Reglas.pasoTerminar(estado))

    fun deshacer() {
        estado = historial.removeLastOrNull() ?: return
        puedeDeshacer = historial.isNotEmpty()
        pista = null
        guardarAhora()
    }


    fun nueva(robar3: Boolean) {
        historial.clear()
        puedeDeshacer = false
        pista = null
        estado = Reglas.nueva(robar3)
        segundos = 0
        guardarAhora()
    }

    /** Suma un segundo al reloj; guarda cada 5 segundos. */
    fun tick() {
        if (estado.ganado) return
        segundos++
        if (segundos % 5 == 0) guardarAhora()
    }
}

/** Guarda las vueltas del mazo ya calculadas durante una búsqueda. */
private typealias CacheMazo = HashMap<Pair<List<Carta>, List<Carta>>, List<Pair<List<Carta>, List<Carta>>>>
