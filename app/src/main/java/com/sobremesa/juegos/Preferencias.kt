package com.sobremesa.juegos

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sobremesa.juegos.solitario.Estado
import com.sobremesa.juegos.solitario.Guardado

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

    /** Guarda la partida (o la borra si es null, por ejemplo al ganar). */
    fun guardarSolitario(e: Estado?) {
        partidaSolitario = e
        sp.edit().apply {
            if (e == null) remove("solitario") else putString("solitario", Guardado.aTexto(e))
        }.apply()
    }
}
