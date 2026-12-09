package com.sobremesa.juegos

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import com.sobremesa.juegos.solitario.Estado
import com.sobremesa.juegos.solitario.Guardado

/** Historial de un juego. Tiempos y movimientos en 0 = todavía no hay. */
data class Estadisticas(
    val ganadas: Int = 0,
    val perdidas: Int = 0,
    val mejorTiempo: Int = 0,
    val menosMovimientos: Int = 0,
) {
    val jugadas: Int get() = ganadas + perdidas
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

    // ---------------- Historial (ganadas y perdidas) ----------------

    /** Juegos que llevan historial. */
    val juegosConHistorial = listOf("solitario")
    val historial = mutableStateMapOf<String, Estadisticas>().apply {
        juegosConHistorial.forEach { put(it, leerEst(it)) }
    }

    private fun leerEst(j: String) = Estadisticas(
        sp.getInt("est_${j}_ganadas", 0), sp.getInt("est_${j}_perdidas", 0),
        sp.getInt("est_${j}_tiempo", 0), sp.getInt("est_${j}_movs", 0),
    )

    private fun guardarEst(j: String, e: Estadisticas) {
        historial[j] = e
        sp.edit()
            .putInt("est_${j}_ganadas", e.ganadas).putInt("est_${j}_perdidas", e.perdidas)
            .putInt("est_${j}_tiempo", e.mejorTiempo).putInt("est_${j}_movs", e.menosMovimientos)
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

    fun borrarHistorial() = juegosConHistorial.forEach { guardarEst(it, Estadisticas()) }

    /** Si se deja una partida sin ganar (con al menos un movimiento), cuenta como perdida. */
    fun abandonarSolitario() {
        val p = partidaSolitario ?: return
        if (!p.ganado && p.movimientos > 0) registrarPerdida("solitario")
        guardarSolitario(null)
    }

    /** Guarda la partida (o la borra si es null, por ejemplo al ganar). */
    fun guardarSolitario(e: Estado?) {
        partidaSolitario = e
        sp.edit().apply {
            if (e == null) remove("solitario") else putString("solitario", Guardado.aTexto(e))
        }.apply()
    }
}
