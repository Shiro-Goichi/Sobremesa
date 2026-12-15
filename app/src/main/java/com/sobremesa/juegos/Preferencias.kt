package com.sobremesa.juegos

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import com.sobremesa.juegos.ajedrez.CONTRA_COMPU
import com.sobremesa.juegos.ajedrez.GuardadoAjedrez
import com.sobremesa.juegos.ajedrez.PartidaAjedrez
import com.sobremesa.juegos.cerca.GuardadaCerca
import com.sobremesa.juegos.cerca.GuardadaConquian
import com.sobremesa.juegos.cerca.GuardadaDomino
import com.sobremesa.juegos.cerca.limpiarNombre
import com.sobremesa.juegos.conquian.EstadoConquian
import com.sobremesa.juegos.conquian.GuardadoConquian
import com.sobremesa.juegos.conquian.OpcionesConquian
import com.sobremesa.juegos.domino.EstadoDomino
import com.sobremesa.juegos.domino.GuardadoDomino
import com.sobremesa.juegos.domino.Modo
import com.sobremesa.juegos.solitario.Estado
import com.sobremesa.juegos.solitario.Guardado

/** Historial de un juego. Tiempos y movimientos en 0 = todavía no hay. */
data class Estadisticas(
    val ganadas: Int = 0,
    val perdidas: Int = 0,
    val mejorTiempo: Int = 0,
    val menosMovimientos: Int = 0,
    /** Partidas empatadas (solo en juegos que tienen tablas, como el ajedrez). */
    val tablas: Int = 0,
) {
    val jugadas: Int get() = ganadas + perdidas + tablas
    val porcentaje: Int get() = if (jugadas == 0) 0 else ganadas * 100 / jugadas
}

/**
 * Ajustes y partidas guardadas, solo en el teléfono (nada se envía a internet).
 */
class Preferencias(contexto: Context) {
    private val sp = contexto.getSharedPreferences("sobremesa", Context.MODE_PRIVATE)

    var tela by mutableIntStateOf(sp.getInt("tela", 0))
        private set
    var vibracion by mutableStateOf(sp.getBoolean("vibracion", true))
        private set
    var pistas by mutableStateOf(sp.getBoolean("pistas", true))
        private set
    var robar3 by mutableStateOf(sp.getBoolean("robar3", false))
        private set

    /** Partida de solitario en curso (null si no hay). */
    var partidaSolitario by mutableStateOf(sp.getString("solitario", null)?.let(Guardado::deTexto))
        private set

    fun cambiarTela(v: Int) { tela = v; sp.edit().putInt("tela", v).apply() }
    fun cambiarVibracion(v: Boolean) { vibracion = v; sp.edit().putBoolean("vibracion", v).apply() }
    fun cambiarPistas(v: Boolean) { pistas = v; sp.edit().putBoolean("pistas", v).apply() }
    fun cambiarRobar3(v: Boolean) { robar3 = v; sp.edit().putBoolean("robar3", v).apply() }

    /** ¿Ya vio (o saltó) el tutorial de este juego? Así no vuelve a salir solo. */
    fun aprendio(juego: String): Boolean = sp.getBoolean("aprendio_$juego", false)
    fun marcarAprendido(juego: String) { sp.edit().putBoolean("aprendio_$juego", true).apply() }

    // ---------------- Historial (ganadas y perdidas) ----------------

    /** Juegos que llevan historial. */
    val juegosConHistorial = listOf("solitario", "domino", "ajedrez", "conquian")
    val historial = mutableStateMapOf<String, Estadisticas>().apply {
        juegosConHistorial.forEach { put(it, leerEst(it)) }
    }

    private fun leerEst(j: String) = Estadisticas(
        sp.getInt("est_${j}_ganadas", 0), sp.getInt("est_${j}_perdidas", 0),
        sp.getInt("est_${j}_tiempo", 0), sp.getInt("est_${j}_movs", 0),
        sp.getInt("est_${j}_tablas", 0),
    )

    private fun guardarEst(j: String, e: Estadisticas) {
        historial[j] = e
        sp.edit()
            .putInt("est_${j}_ganadas", e.ganadas).putInt("est_${j}_perdidas", e.perdidas)
            .putInt("est_${j}_tiempo", e.mejorTiempo).putInt("est_${j}_movs", e.menosMovimientos)
            .putInt("est_${j}_tablas", e.tablas)
            .apply()
    }

    fun estadisticas(j: String) = historial[j] ?: Estadisticas()

    fun registrarGanada(j: String, segundos: Int, movimientos: Int) {
        val e = estadisticas(j)
        guardarEst(
            j, e.copy(
                ganadas = e.ganadas + 1,
                mejorTiempo = if (e.mejorTiempo == 0) segundos else minOf(e.mejorTiempo, segundos),
                menosMovimientos = if (e.menosMovimientos == 0) movimientos else minOf(e.menosMovimientos, movimientos),
            )
        )
    }

    fun registrarPerdida(j: String) {
        val e = estadisticas(j)
        guardarEst(j, e.copy(perdidas = e.perdidas + 1))
    }

    fun registrarTablas(j: String) {
        val e = estadisticas(j)
        guardarEst(j, e.copy(tablas = e.tablas + 1))
    }

    fun borrarHistorial() = juegosConHistorial.forEach { guardarEst(it, Estadisticas()) }

    /** Si se deja una partida sin ganar (con al menos un movimiento), cuenta como perdida. */
    fun abandonarSolitario() {
        val p = partidaSolitario ?: return
        if (!p.ganado && p.movimientos > 0) registrarPerdida("solitario")
        guardarSolitario(null)
    }

    // ---------------- Dominó ----------------

    var dominoModo by mutableIntStateOf(sp.getInt("domino_modo", 0))
        private set
    var dominoNivel by mutableIntStateOf(sp.getInt("domino_nivel", 1))
        private set
    var dominoMeta by mutableIntStateOf(sp.getInt("domino_meta", 0))
        private set
    var partidaDomino by mutableStateOf(sp.getString("domino", null)?.let(GuardadoDomino::deTexto))
        private set

    fun modoDomino() = if (dominoModo == 1) Modo.PAREJAS else Modo.UNO
    fun cambiarDominoModo(v: Int) { dominoModo = v; sp.edit().putInt("domino_modo", v).apply() }
    fun cambiarDominoNivel(v: Int) { dominoNivel = v; sp.edit().putInt("domino_nivel", v).apply() }
    fun cambiarDominoMeta(v: Int) { dominoMeta = v; sp.edit().putInt("domino_meta", v).apply() }

    fun guardarDomino(e: EstadoDomino?) {
        partidaDomino = e
        sp.edit().apply {
            if (e == null) remove("domino") else putString("domino", GuardadoDomino.aTexto(e))
        }.apply()
    }

    // ---------------- Conquián ----------------

    var conquianJugadores by mutableIntStateOf(sp.getInt("conquian_jugadores", 2))
        private set
    var conquianMeta by mutableIntStateOf(sp.getInt("conquian_meta", 1))
        private set
    var conquianCambio by mutableStateOf(sp.getBoolean("conquian_cambio", true))
        private set
    var conquianReloj by mutableStateOf(sp.getBoolean("conquian_reloj", true))
        private set
    var sonidos by mutableStateOf(sp.getBoolean("sonidos", true))
        private set
    var partidaConquian by mutableStateOf(sp.getString("conquian", null)?.let(GuardadoConquian::deTexto))
        private set

    fun cambiarConquianJugadores(v: Int) { conquianJugadores = v; sp.edit().putInt("conquian_jugadores", v).apply() }
    fun cambiarConquianMeta(v: Int) { conquianMeta = v; sp.edit().putInt("conquian_meta", v).apply() }
    fun cambiarConquianCambio(v: Boolean) { conquianCambio = v; sp.edit().putBoolean("conquian_cambio", v).apply() }
    fun cambiarConquianReloj(v: Boolean) { conquianReloj = v; sp.edit().putBoolean("conquian_reloj", v).apply() }
    fun cambiarSonidos(v: Boolean) { sonidos = v; sp.edit().putBoolean("sonidos", v).apply() }
    fun opcionesConquian() = OpcionesConquian(conquianJugadores, conquianMeta, conquianCambio, conquianReloj)

    fun guardarConquian(e: EstadoConquian?) {
        partidaConquian = e
        sp.edit().apply { if (e == null) remove("conquian") else putString("conquian", GuardadoConquian.aTexto(e)) }.apply()
    }

    /** Dejar una partida de conquián empezada cuenta como perdida. */
    fun abandonarConquian() {
        val p = partidaConquian ?: return
        if (!p.terminada && (p.numMano > 1 || p.bajadas[0].isNotEmpty() || p.tiradas.isNotEmpty())) registrarPerdida("conquian")
        guardarConquian(null)
    }

    // ---------------- Ajedrez ----------------

    var ajedrezModo by mutableIntStateOf(sp.getInt("ajedrez_modo", 0))
        private set
    var ajedrezNivel by mutableIntStateOf(sp.getInt("ajedrez_nivel", 1))
        private set
    /** 0 blancas, 1 negras, 2 al azar. */
    var ajedrezColor by mutableIntStateOf(sp.getInt("ajedrez_color", 0))
        private set
    var ajedrezGirar by mutableStateOf(sp.getBoolean("ajedrez_girar", true))
        private set
    var partidaAjedrez by mutableStateOf(sp.getString("ajedrez", null)?.let(GuardadoAjedrez::deTexto))
        private set

    fun cambiarAjedrezModo(v: Int) { ajedrezModo = v; sp.edit().putInt("ajedrez_modo", v).apply() }
    fun cambiarAjedrezNivel(v: Int) { ajedrezNivel = v; sp.edit().putInt("ajedrez_nivel", v).apply() }
    fun cambiarAjedrezColor(v: Int) { ajedrezColor = v; sp.edit().putInt("ajedrez_color", v).apply() }
    fun cambiarAjedrezGirar(v: Boolean) { ajedrezGirar = v; sp.edit().putBoolean("ajedrez_girar", v).apply() }

    // ---------------- Jugar cerca ----------------

    /** Nombre con el que te ven los demás al jugar cerca (vacío = todavía no lo eliges). */
    var nombre by mutableStateOf(sp.getString("nombre", "") ?: "")
        private set
    /** Partida en red sin terminar (null si no hay). */
    var partidaCerca by mutableStateOf(sp.getString("cerca", null)?.let(GuardadaCerca::deTexto))
        private set

    fun cambiarNombre(v: String) { nombre = limpiarNombre(v); sp.edit().putString("nombre", nombre).apply() }

    /** Mesa de dominó con gente cerca, sin terminar. */
    var dominoCerca by mutableStateOf(sp.getString("cerca_domino", null)?.let(GuardadaDomino::deTexto))
        private set

    /** Mesa de Conquián con gente cerca, sin terminar. */
    var conquianCerca by mutableStateOf(sp.getString("cerca_conquian", null)?.let(GuardadaConquian::deTexto))
        private set

    fun guardarConquianCerca(g: GuardadaConquian?) {
        conquianCerca = g
        sp.edit().apply { if (g == null) remove("cerca_conquian") else putString("cerca_conquian", g.aTexto()) }.apply()
    }

    fun guardarDominoCerca(g: GuardadaDomino?) {
        dominoCerca = g
        sp.edit().apply { if (g == null) remove("cerca_domino") else putString("cerca_domino", g.aTexto()) }.apply()
    }

    fun guardarCerca(g: GuardadaCerca?) {
        partidaCerca = g
        sp.edit().apply { if (g == null) remove("cerca") else putString("cerca", g.aTexto()) }.apply()
    }

    /** Partida nueva con las opciones elegidas en Preparar. */
    fun nuevaAjedrez() = PartidaAjedrez(
        modo = ajedrezModo, nivel = ajedrezNivel,
        jugadorBlancas = when (ajedrezColor) { 0 -> true; 1 -> false; else -> kotlin.random.Random.nextBoolean() },
        girar = ajedrezGirar,
    )

    fun guardarAjedrez(p: PartidaAjedrez?) {
        partidaAjedrez = p
        sp.edit().apply {
            if (p == null) remove("ajedrez") else putString("ajedrez", GuardadoAjedrez.aTexto(p))
        }.apply()
    }

    /** Dejar una partida contra la compu empezada (con alguna jugada tuya) cuenta como perdida. */
    fun abandonarAjedrez() {
        val p = partidaAjedrez ?: return
        val tuyas = if (p.jugadorBlancas) p.movs.isNotEmpty() else p.movs.size >= 2
        if (p.modo == CONTRA_COMPU && p.final == null && tuyas) registrarPerdida("ajedrez")
        guardarAjedrez(null)
    }

    /** Dejar una partida de dominó empezada cuenta como perdida. */
    fun abandonarDomino() {
        val p = partidaDomino ?: return
        if (p.ganadorPartida == null && (p.numMano > 1 || p.cadena.isNotEmpty())) registrarPerdida("domino")
        guardarDomino(null)
    }

    /** Guarda la partida (o la borra si es null, por ejemplo al ganar). */
    fun guardarSolitario(e: Estado?) {
        partidaSolitario = e
        sp.edit().apply {
            if (e == null) remove("solitario") else putString("solitario", Guardado.aTexto(e))
        }.apply()
    }
}
