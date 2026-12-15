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
    /** Al que le toca saca una carta del mazo. */
    SACAR,
    /** Solo él la ve y decide si la baja. */
    MIRAR,
    /** La carta está en la basura y los demás la pueden reclamar. */
    RECLAMO,
    /** Quien la reclamó la juega, se la clava a alguien o la suelta. */
    DECIDIR,
    /** Quien acaba de bajar tira una carta de su mano. */
    TIRAR,
    /** A quien le clavaron una carta paga con una de su mano. */
    PAGAR,
    FIN,
}

/** La carta que está en juego. [de]: quién la sacó, la tiró o con ella pagó. */
data class Abierta(val carta: Int, val de: Int)

data class OpcionesConquian(val jugadores: Int, val meta: Int, val cambio: Boolean, val reloj: Boolean)

/**
 * Estado completo. El jugador 0 eres tú; el 1 está a tu derecha, y así sigue.
 * Con 4 jugadores, uno ([espera]) empieza sin cartas: cuando se juntan 8 en la
 * basura, esas son su mano y entra a jugar.
 */
data class EstadoConquian(
    val op: OpcionesConquian,
    val manos: List<List<Int>>,
    /** Juegos que cada quien ya bajó. */
    val bajadas: List<List<List<Int>>>,
    val mazo: List<Int>,
    /** La basura. */
    val tiradas: List<Int>,
    /** Quién saca del mazo, tira o paga. */
    val turno: Int,
    val fase: FaseConquian,
    val abierta: Abierta? = null,
    /** En el reclamo: quiénes la pidieron y quiénes ya contestaron. */
    val quieren: List<Int> = emptyList(),
    val contestaron: List<Int> = emptyList(),
    /** Quién ganó el reclamo (en DECIDIR). */
    val dueno: Int = -1,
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

    /** Los demás, empezando por la derecha de [j]. */
    fun vuelta(j: Int): List<Int> = buildList { var k = siguiente(j); while (k != j) { add(k); k = siguiente(k) } }

    /** Quiénes pueden reclamar la carta de la basura, en orden de prioridad. */
    val candidatos get() = if (fase == FaseConquian.RECLAMO && abierta != null) vuelta(abierta.de) else emptyList()
    val pendientes get() = candidatos - contestaron.toSet()

    /** Quién debe hacer algo (en el reclamo, solo tú si te falta contestar). */
    val leToca: Int
        get() = when (fase) {
            FaseConquian.CAMBIO -> if (juega(0)) 0 else -1
            FaseConquian.SACAR, FaseConquian.MIRAR, FaseConquian.TIRAR, FaseConquian.PAGAR -> turno
            FaseConquian.RECLAMO -> if (0 in pendientes) 0 else -1
            FaseConquian.DECIDIR -> dueno
            FaseConquian.FIN -> -1
        }

    /** A quién se ilumina en la mesa. */
    val actua: Int get() = when (fase) {
        FaseConquian.RECLAMO, FaseConquian.CAMBIO -> -1
        FaseConquian.FIN -> ganador
        else -> leToca
    }

    val terminada get() = fase == FaseConquian.FIN && if (ganador < 0) op.meta == 1 else victorias[ganador] >= op.meta
}

// ------------------------------- REGLAS -------------------------------

object ReglasConquian {
    const val EN_MANO = 8
    /** Con cuántas cartas abajo se gana: las 8 tuyas y una de la mesa. */
    const val PARA_GANAR = 9
    /** Segundos para sacar, decidir y reclamar cuando hay reloj. */
    const val SEGUNDOS = 10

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
            if (op.cambio) FaseConquian.CAMBIO else FaseConquian.SACAR,
            espera = espera, ultimaEspera = espera, victorias = victorias, numMano = numMano,
        )
        // En cada mano empieza el siguiente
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

    /** Todas las formas en que [j] puede bajar la carta [c] (nunca va a la mano). */
    fun formas(e: EstadoConquian, j: Int, c: Int): List<Bajada> {
        val base = e.bajadas[j].flatten() + c
        val mano = e.manos[j]
        return (0 until (1 shl mano.size)).mapNotNull { bits ->
            val sub = mano.filterIndexed { i, _ -> bits shr i and 1 == 1 }
            agrupar(base + sub)?.let { Bajada(sub, it) }
        }
    }

    /** A quiénes les entra la carta [c] en lo que ya tienen abajo (sin contar a [w]). */
    fun entra(e: EstadoConquian, w: Int, c: Int): List<Int> =
        (0 until e.jugadores).filter { k -> k != w && e.juega(k) && e.bajadas[k].isNotEmpty() && agrupar(e.bajadas[k].flatten() + c) != null }

    private fun <T> con(l: List<T>, j: Int, v: T) = l.mapIndexed { i, x -> if (i == j) v else x }
    private fun avisar(e: EstadoConquian, j: Int, texto: String) = con(e.avisos, j, texto)
    private fun limpios(e: EstadoConquian) = List(e.jugadores) { "" }

    /** Todos pasan una carta a la vez. [mia]: la que escogiste tú (null si la escoge la computadora). */
    fun cambiar(e: EstadoConquian, mia: Int?, azar: Random = Random.Default): EstadoConquian? =
        cambiar(e, if (mia == null) emptyMap() else mapOf(0 to mia), azar)

    /** Todos pasan una carta a la vez. [escogidas]: la de cada persona; la compu escoge las que falten. */
    fun cambiar(e: EstadoConquian, escogidas: Map<Int, Int>, azar: Random = Random.Default): EstadoConquian? {
        if (e.fase != FaseConquian.CAMBIO || escogidas.any { (j, c) -> j !in e.manos.indices || c !in e.manos[j] }) return null
        val dan = e.manos.indices.map { j -> if (e.manos[j].isEmpty()) null else escogidas[j] ?: peor(e, j, azar) }
        val manos = e.manos.map { it.toMutableList() }
        dan.forEachIndexed { j, c -> if (c != null) { manos[j] -= c; manos[e.siguiente(j)] += c } }
        return e.copy(manos = manos, fase = FaseConquian.SACAR, avisos = List(e.jugadores) { if (dan[it] != null) "Pasó una" else "" })
    }

    /** Saca la carta de arriba del mazo; solo él la ve. Si ya no hay, nadie gana la mano. */
    fun sacar(e: EstadoConquian): EstadoConquian? {
        if (e.fase != FaseConquian.SACAR) return null
        if (e.mazo.isEmpty()) return e.copy(fase = FaseConquian.FIN, ganador = -1)
        return e.copy(mazo = e.mazo.dropLast(1), abierta = Abierta(e.mazo.last(), e.turno), fase = FaseConquian.MIRAR, avisos = limpios(e))
    }

    /** Se le acabó el tiempo para sacar: la carta se va directo a la basura. */
    fun sacarTarde(e: EstadoConquian): EstadoConquian? {
        if (e.fase != FaseConquian.SACAR) return null
        if (e.mazo.isEmpty()) return sacar(e)
        return reclamo(e.copy(mazo = e.mazo.dropLast(1), avisos = avisar(e, e.turno, "Se me pasó")), e.mazo.last(), e.turno)
    }

    /** No la quiso (o se le acabó el tiempo): se va a la basura y se puede reclamar. */
    fun noSirve(e: EstadoConquian): EstadoConquian? {
        if (e.fase != FaseConquian.MIRAR) return null
        return reclamo(e.copy(avisos = avisar(e, e.turno, "No me sirve")), e.abierta!!.carta, e.turno)
    }

    private fun reclamo(e: EstadoConquian, c: Int, de: Int) = e.copy(
        abierta = Abierta(c, de), fase = FaseConquian.RECLAMO, quieren = emptyList(), contestaron = emptyList(), dueno = -1, turno = de,
    )

    /** [j] contesta si quiere la carta de la basura. Cuando todos contestan, gana el más cercano a la derecha. */
    fun reclamar(e: EstadoConquian, j: Int, quiere: Boolean): EstadoConquian? {
        if (e.fase != FaseConquian.RECLAMO || j !in e.pendientes) return null
        val r = e.copy(
            contestaron = e.contestaron + j, quieren = if (quiere) e.quieren + j else e.quieren,
            avisos = if (quiere) avisar(e, j, "¡La quiero!") else e.avisos,
        )
        if (r.pendientes.isNotEmpty()) return r
        val w = r.candidatos.firstOrNull { it in r.quieren } ?: return aLaBasura(r)
        return r.copy(fase = FaseConquian.DECIDIR, dueno = w, avisos = List(e.jugadores) { if (it == w) "¡Es mía!" else "" })
    }

    /** Nadie la quiso o la soltaron: se queda en la basura y saca el siguiente. */
    private fun aLaBasura(e: EstadoConquian): EstadoConquian {
        val a = e.abierta!!
        val sin = e.copy(
            tiradas = e.tiradas + a.carta, abierta = null, quieren = emptyList(), contestaron = emptyList(), dueno = -1, fase = FaseConquian.SACAR,
        )
        if (e.espera < 0 || sin.tiradas.size < EN_MANO) return sin.copy(turno = e.siguiente(a.de))
        // Ya se juntó la basura: entra el cuarto jugador con esas cartas
        val entra = sin.copy(
            manos = con(e.manos, e.espera, sin.tiradas.take(EN_MANO)), tiradas = sin.tiradas.drop(EN_MANO),
            espera = -1, avisos = avisar(sin, e.espera, "¡Entro!"),
        )
        return entra.copy(turno = entra.siguiente(a.de))
    }

    /** Quien ganó el reclamo la deja en la basura. */
    fun soltar(e: EstadoConquian): EstadoConquian? {
        if (e.fase != FaseConquian.DECIDIR) return null
        return aLaBasura(e.copy(avisos = avisar(e, e.dueno, "La suelto")))
    }

    /** Baja la carta junto con [deMano]: el que la sacó (MIRAR) o quien la reclamó (DECIDIR). */
    fun bajar(e: EstadoConquian, deMano: List<Int>): EstadoConquian? {
        val j = when (e.fase) { FaseConquian.MIRAR -> e.turno; FaseConquian.DECIDIR -> e.dueno; else -> return null }
        if (deMano.toSet().size != deMano.size || !e.manos[j].containsAll(deMano)) return null
        val juegos = agrupar(e.bajadas[j].flatten() + e.abierta!!.carta + deMano) ?: return null
        val mano = e.manos[j] - deMano.toSet()
        val nuevo = e.copy(
            manos = con(e.manos, j, mano), bajadas = con(e.bajadas, j, juegos), abierta = null, quieren = emptyList(),
            contestaron = emptyList(), dueno = -1, turno = j, fase = FaseConquian.TIRAR, avisos = con(limpios(e), j, "¡Me sirve!"),
        )
        // Sin cartas en la mano y con una más de la mesa: ya son 9 abajo
        return if (mano.isEmpty()) nuevo.copy(fase = FaseConquian.FIN, ganador = j, victorias = con(e.victorias, j, e.victorias[j] + 1)) else nuevo
    }

    /** Quien la reclamó se la clava a [k]: va directo a lo que tiene abajo y [k] paga con una de su mano. */
    fun clavar(e: EstadoConquian, k: Int): EstadoConquian? {
        if (e.fase != FaseConquian.DECIDIR || k !in entra(e, e.dueno, e.abierta!!.carta)) return null
        val juegos = agrupar(e.bajadas[k].flatten() + e.abierta.carta)!!
        val avisos = List(e.jugadores) { when (it) { e.dueno -> "La clavé"; k -> "Me la clavaron"; else -> "" } }
        val nuevo = e.copy(
            bajadas = con(e.bajadas, k, juegos), abierta = null, quieren = emptyList(), contestaron = emptyList(),
            dueno = -1, turno = k, fase = FaseConquian.PAGAR, avisos = avisos,
        )
        return if (e.manos[k].isEmpty()) nuevo.copy(fase = FaseConquian.FIN, ganador = k, victorias = con(e.victorias, k, e.victorias[k] + 1)) else nuevo
    }

    /** Tira una carta después de bajar. */
    fun tirar(e: EstadoConquian, c: Int): EstadoConquian? {
        if (e.fase != FaseConquian.TIRAR || c !in e.manos[e.turno]) return null
        val j = e.turno
        return reclamo(e.copy(manos = con(e.manos, j, e.manos[j] - c), avisos = con(limpios(e), j, "Tiré")), c, j)
    }

    /** Paga la carta que le clavaron. */
    fun pagar(e: EstadoConquian, c: Int): EstadoConquian? {
        if (e.fase != FaseConquian.PAGAR || c !in e.manos[e.turno]) return null
        val j = e.turno
        return reclamo(e.copy(manos = con(e.manos, j, e.manos[j] - c), avisos = avisar(e, j, "Pagué")), c, j)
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

    /** La bajada de [c] que más cartas saca de la mano de [j], o null si no le sirve. */
    fun mejor(e: EstadoConquian, j: Int, c: Int): Bajada? = formas(e, j, c).maxByOrNull { it.deMano.size }

    /** A quién clavarle la carta: al que tiene más abajo. -1 si a nadie le entra. */
    fun blanco(e: EstadoConquian, w: Int, c: Int): Int = entra(e, w, c).maxByOrNull { e.bajadas[it].sumOf { g -> g.size } } ?: -1

    /**
     * Un paso de la computadora. [humano]: el jugador que decide solo (la compu no contesta por él).
     * En el reclamo, contestan todas las compus a la vez.
     */
    fun avanzar(e: EstadoConquian, azar: Random = Random.Default, humano: Int = -1): EstadoConquian? =
        avanzar(e, if (humano >= 0) setOf(humano) else emptySet(), azar)

    /** Un paso de la computadora. [humanos]: quienes deciden solos (la compu no juega por ellos). */
    fun avanzar(e: EstadoConquian, humanos: Set<Int>, azar: Random = Random.Default): EstadoConquian? = when (e.fase) {
        FaseConquian.CAMBIO -> if (humanos.any { e.juega(it) }) null else cambiar(e, null, azar)
        FaseConquian.SACAR -> if (e.turno in humanos) null else sacar(e)
        FaseConquian.MIRAR -> if (e.turno in humanos) null else mejor(e, e.turno, e.abierta!!.carta)?.let { bajar(e, it.deMano) } ?: noSirve(e)
        FaseConquian.RECLAMO -> {
            val c = e.abierta!!.carta
            val compus = e.pendientes - humanos
            if (compus.isEmpty()) null
            else compus.fold(e) { r, j -> reclamar(r, j, mejor(r, j, c) != null || (blanco(r, j, c) >= 0 && azar.nextDouble() < 0.6))!! }
        }
        FaseConquian.DECIDIR -> if (e.dueno in humanos) null else {
            val c = e.abierta!!.carta
            mejor(e, e.dueno, c)?.let { bajar(e, it.deMano) } ?: blanco(e, e.dueno, c).takeIf { it >= 0 }?.let { clavar(e, it) } ?: soltar(e)
        }
        FaseConquian.TIRAR -> if (e.turno in humanos) null else tirar(e, peor(e, e.turno, azar))
        FaseConquian.PAGAR -> if (e.turno in humanos) null else pagar(e, peor(e, e.turno, azar))
        FaseConquian.FIN -> null
    }
}

/** Lo que una persona puede hacer en su turno (para jugar contra la compu o en la mesa con gente cerca). */
sealed interface Jugada {
    data class Cambio(val carta: Int) : Jugada
    data object Sacar : Jugada
    /** Se le acabó el tiempo para sacar. */
    data object SacarTarde : Jugada
    data object NoSirve : Jugada
    data class Reclamo(val quiere: Boolean) : Jugada
    data class Bajar(val cartas: List<Int>) : Jugada
    /** [a]: a quién, contado desde quien juega (1 = el de su derecha). */
    data class Clavar(val a: Int) : Jugada
    data object Soltar : Jugada
    data class Tirar(val carta: Int) : Jugada
    data class Pagar(val carta: Int) : Jugada

    fun aTexto(): String = when (this) {
        is Cambio -> "CAMBIO:$carta"
        Sacar -> "SACA"
        SacarTarde -> "TARDE"
        NoSirve -> "NOSIRVE"
        is Reclamo -> if (quiere) "QUIERO" else "NOQUIERO"
        is Bajar -> "BAJA:" + cartas.joinToString(",")
        is Clavar -> "CLAVA:$a"
        Soltar -> "SUELTA"
        is Tirar -> "TIRA:$carta"
        is Pagar -> "PAGA:$carta"
    }

    companion object {
        fun deTexto(s: String): Jugada? = runCatching {
            val n = s.substringAfter(":", "")
            fun carta() = n.toInt().also { require(it in 0 until 40) }
            when (s.substringBefore(":")) {
                "CAMBIO" -> Cambio(carta())
                "SACA" -> Sacar
                "TARDE" -> SacarTarde
                "NOSIRVE" -> NoSirve
                "QUIERO" -> Reclamo(true)
                "NOQUIERO" -> Reclamo(false)
                "BAJA" -> Bajar(if (n.isEmpty()) emptyList() else n.split(",").map { it.toInt().also { c -> require(c in 0 until 40) } }.also { require(it.size <= 8) })
                "CLAVA" -> Clavar(n.toInt().also { require(it in 1..3) })
                "SUELTA" -> Soltar
                "TIRA" -> Tirar(carta())
                "PAGA" -> Pagar(carta())
                else -> null
            }
        }.getOrNull()
    }
}

/** Carta que no se debe ver (la mano de otro, el mazo). */
const val OCULTA = -1

/** Aplica la jugada de [j]; null si no le toca o no vale. El cambio al empezar se junta aparte. */
fun ReglasConquian.aplicar(e: EstadoConquian, j: Int, a: Jugada): EstadoConquian? = when (a) {
    is Jugada.Cambio -> if (e.fase == FaseConquian.CAMBIO && e.juega(j) && a.carta in e.manos[j]) e else null
    Jugada.Sacar -> if (e.fase == FaseConquian.SACAR && e.turno == j) sacar(e) else null
    Jugada.SacarTarde -> if (e.fase == FaseConquian.SACAR && e.turno == j) sacarTarde(e) else null
    Jugada.NoSirve -> if (e.fase == FaseConquian.MIRAR && e.turno == j) noSirve(e) else null
    is Jugada.Reclamo -> reclamar(e, j, a.quiere)
    is Jugada.Bajar -> if ((e.fase == FaseConquian.MIRAR && e.turno == j) || (e.fase == FaseConquian.DECIDIR && e.dueno == j)) bajar(e, a.cartas) else null
    is Jugada.Clavar -> if (e.fase == FaseConquian.DECIDIR && e.dueno == j) clavar(e, (j + a.a) % e.jugadores) else null
    Jugada.Soltar -> if (e.fase == FaseConquian.DECIDIR && e.dueno == j) soltar(e) else null
    is Jugada.Tirar -> if (e.fase == FaseConquian.TIRAR && e.turno == j) tirar(e, a.carta) else null
    is Jugada.Pagar -> if (e.fase == FaseConquian.PAGAR && e.turno == j) pagar(e, a.carta) else null
}

/**
 * La partida como la ve el jugador [k]: él queda en el lugar 0 y no ve las manos ajenas,
 * el mazo, ni la carta que otro está mirando.
 */
fun EstadoConquian.vistaDe(k: Int): EstadoConquian {
    val n = jugadores
    fun g(i: Int) = if (i < 0) i else (i - k + n) % n
    fun <T> girar(l: List<T>) = List(n) { l[(it + k) % n] }
    val tapar = fase != FaseConquian.FIN
    return copy(
        manos = girar(manos).mapIndexed { i, m -> if (i == 0 || !tapar) m else List(m.size) { OCULTA } },
        bajadas = girar(bajadas), mazo = List(mazo.size) { OCULTA },
        turno = g(turno), quieren = quieren.map(::g), contestaron = contestaron.map(::g), dueno = g(dueno),
        abierta = abierta?.let { a -> Abierta(if (fase == FaseConquian.MIRAR && turno != k) OCULTA else a.carta, g(a.de)) },
        espera = g(espera), ultimaEspera = g(ultimaEspera), ganador = g(ganador), victorias = girar(victorias), avisos = girar(avisos),
    )
}

/** Una forma de usar la carta: qué cartas salen de la mano y cómo queda todo lo bajado. */
data class Bajada(val deMano: List<Int>, val juegos: List<List<Int>>)

// ------------------------------- GUARDADO -------------------------------

/** Convierte la partida en texto corto para guardarla en el teléfono. */
object GuardadoConquian {
    private const val VERSION = "c2"
    private fun lista(l: List<Int>) = l.joinToString(" ")
    private fun leer(s: String) = if (s.isBlank()) emptyList() else s.split(" ").map { it.toInt() }

    fun aTexto(e: EstadoConquian): String = listOf(
        VERSION, e.op.jugadores, e.op.meta, if (e.op.cambio) 1 else 0, if (e.op.reloj) 1 else 0,
        e.manos.joinToString(";", transform = ::lista),
        e.bajadas.joinToString(";") { it.joinToString(",", transform = ::lista) },
        lista(e.mazo), lista(e.tiradas), e.turno, e.fase.name,
        e.abierta?.let { "${it.carta} ${it.de}" } ?: "",
        lista(e.quieren), lista(e.contestaron), e.dueno, e.espera, e.ultimaEspera, e.ganador, lista(e.victorias), e.numMano,
    ).joinToString("|")

    fun deTexto(t: String): EstadoConquian? = runCatching {
        val p = t.split("|")
        require(p.size == 20 && p[0] == VERSION)
        EstadoConquian(
            OpcionesConquian(p[1].toInt(), p[2].toInt(), p[3] == "1", p[4] == "1"),
            p[5].split(";").map(::leer),
            p[6].split(";").map { j -> if (j.isBlank()) emptyList() else j.split(",").map(::leer) },
            leer(p[7]), leer(p[8]), p[9].toInt(), FaseConquian.valueOf(p[10]),
            leer(p[11]).takeIf { it.isNotEmpty() }?.let { Abierta(it[0], it[1]) },
            leer(p[12]), leer(p[13]), p[14].toInt(), p[15].toInt(), p[16].toInt(), p[17].toInt(), leer(p[18]), p[19].toInt(),
        ).also { require(it.manos.size == it.op.jugadores && it.bajadas.size == it.manos.size && it.victorias.size == it.manos.size) }
    }.getOrNull()
}
