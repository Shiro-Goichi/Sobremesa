package com.sobremesa.juegos.ajedrez

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Modos de juego. */
const val CONTRA_COMPU = 0
const val DOS_JUGADORES = 1
/** Cada quien en su teléfono ("Jugar cerca"). */
const val EN_RED = 2

/** Lo que se guarda de una partida: sus opciones y la lista de jugadas desde el inicio. */
data class PartidaAjedrez(
    val modo: Int = CONTRA_COMPU,
    val nivel: Int = 1,
    /** En contra la compu: ¿el jugador lleva blancas? */
    val jugadorBlancas: Boolean = true,
    /** En 2 jugadores: ¿se gira el tablero para quien tiene el turno? */
    val girar: Boolean = true,
    val movs: List<Mov> = emptyList(),
    val segundos: Int = 0,
    val final: Final? = null,
)

object GuardadoAjedrez {
    fun aTexto(p: PartidaAjedrez): String = listOf(
        p.modo, p.nivel, if (p.jugadorBlancas) 1 else 0, if (p.girar) 1 else 0, p.segundos,
        p.movs.joinToString(",") { it.aTexto() },
        p.final?.let { "${it.ganador}~${it.motivo}" } ?: "",
    ).joinToString("|")

    fun deTexto(s: String): PartidaAjedrez? = runCatching {
        val c = s.split("|")
        PartidaAjedrez(
            modo = c[0].toInt(), nivel = c[1].toInt(), jugadorBlancas = c[2] == "1", girar = c[3] == "1",
            segundos = c[4].toInt(),
            movs = if (c[5].isEmpty()) emptyList() else c[5].split(",").map(Mov::deTexto),
            final = c[6].takeIf { it.isNotEmpty() }?.split("~", limit = 2)?.let { Final(it[0].toInt(), it[1]) },
        )
    }.getOrNull()
}

/**
 * Partida en curso: guarda las posiciones por las que pasó (para deshacer y
 * para saber si se repitió una), avisa para guardar y cuando termina.
 */
class JuegoAjedrez(
    inicial: PartidaAjedrez,
    private val guardar: (PartidaAjedrez?) -> Unit,
    private val alTerminar: (PartidaAjedrez) -> Unit,
) {
    var partida by mutableStateOf(inicial)
        private set
    /** Posiciones desde el inicio; la última es la actual. */
    var posiciones by mutableStateOf(reconstruir(inicial.movs))
        private set
    /** Notación de cada jugada, para la lista de jugadas. */
    var notas by mutableStateOf(notacion(inicial.movs))
        private set
    var segundos by mutableIntStateOf(inicial.segundos)
        private set

    val pos: Pos get() = posiciones.last()
    val terminada: Boolean get() = partida.final != null
    val ultima: Mov? get() = partida.movs.lastOrNull()

    /** ¿Le toca a la persona (y no a la compu)? */
    val turnoPersona: Boolean
        get() = !terminada && (partida.modo == DOS_JUGADORES || pos.blancas == partida.jugadorBlancas)

    private fun reconstruir(movs: List<Mov>): List<Pos> {
        val l = ArrayList<Pos>(movs.size + 1)
        l.add(Pos.inicial())
        movs.forEach { l.add(ReglasAjedrez.hacer(l.last(), it)) }
        return l
    }

    private fun notacion(movs: List<Mov>): List<String> {
        var p = Pos.inicial()
        return movs.map { m -> ReglasAjedrez.notacion(p, m).also { p = ReglasAjedrez.hacer(p, m) } }
    }

    fun jugar(m: Mov) {
        // Candado: nunca se acepta una jugada que no sea legal en la posición actual
        if (terminada || m !in ReglasAjedrez.legales(pos)) return
        val antes = pos
        val nueva = ReglasAjedrez.hacer(antes, m)
        notas = notas + ReglasAjedrez.notacion(antes, m)
        posiciones = posiciones + nueva
        val fin = ReglasAjedrez.final(nueva, posiciones.map { it.clave })
        partida = partida.copy(movs = partida.movs + m, segundos = segundos, final = fin)
        alCambiar()
    }

    /** Contra la compu deshace tu jugada y la respuesta; entre 2 personas, solo la última. */
    fun deshacer() {
        if (terminada || partida.movs.isEmpty()) return
        var n = 1
        if (partida.modo == CONTRA_COMPU && pos.blancas == partida.jugadorBlancas) n = 2
        n = minOf(n, partida.movs.size)
        val movs = partida.movs.dropLast(n)
        // Contra la compu nunca se queda en turno de la compu
        if (partida.modo == CONTRA_COMPU && movs.isEmpty() && !partida.jugadorBlancas) return
        partida = partida.copy(movs = movs, segundos = segundos)
        posiciones = posiciones.dropLast(n)
        notas = notas.dropLast(n)
        guardar(partida)
    }

    fun puedeDeshacer(): Boolean {
        if (terminada || partida.movs.isEmpty()) return false
        if (partida.modo == DOS_JUGADORES) return true
        return partida.movs.size >= (if (partida.jugadorBlancas) 1 else 2)
    }

    /** Se rinde quien tiene el turno (contra la compu: siempre la persona). */
    fun rendirse() {
        if (terminada) return
        val pierdeBlancas = if (partida.modo == CONTRA_COMPU) partida.jugadorBlancas else pos.blancas
        partida = partida.copy(segundos = segundos, final = Final(if (pierdeBlancas) -1 else 1, "Rendición"))
        alCambiar()
    }

    /** Termina por algo que no está en el tablero (por ejemplo, el rival se rindió en su teléfono). */
    fun terminar(f: Final) {
        if (terminada) return
        partida = partida.copy(segundos = segundos, final = f)
        alCambiar()
    }

    fun tablas() {
        if (terminada) return
        partida = partida.copy(segundos = segundos, final = Final(0, "Tablas de común acuerdo"))
        alCambiar()
    }

    fun tick() {
        if (!terminada) segundos++
    }

    private fun alCambiar() {
        if (terminada) {
            alTerminar(partida)
            guardar(null)
        } else guardar(partida)
    }

    /** Partida nueva con las mismas opciones. */
    fun otra(color: Boolean = partida.jugadorBlancas) {
        partida = PartidaAjedrez(partida.modo, partida.nivel, color, partida.girar)
        posiciones = reconstruir(emptyList())
        notas = emptyList()
        segundos = 0
        guardar(partida)
    }
}
