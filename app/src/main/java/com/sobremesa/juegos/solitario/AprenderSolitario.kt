package com.sobremesa.juegos.solitario

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.sobremesa.juegos.Preferencias
import com.sobremesa.juegos.ui.BienvenidaTutorial
import com.sobremesa.juegos.ui.CapaTutorial
import com.sobremesa.juegos.ui.FinTutorial
import com.sobremesa.juegos.ui.LocalMarcas
import com.sobremesa.juegos.ui.Marcas
import com.sobremesa.juegos.ui.PasoTutorial
import kotlinx.coroutines.delay
import kotlin.random.Random

// ------------------------------- TUTORIAL DEL SOLITARIO -------------------------------
// Partida armada: el 6♠ cabe sobre el 7♥; debajo del 6♠ está el A♦;
// y la carta de arriba del mazo es el 2♦, que sube sobre ese As.

/** Estado inicial de la práctica (se saca de 1 en 1). */
fun practicaSolitario(): Estado {
    val fijas = listOf(
        Carta(7, Palo.CORAZONES), Carta(6, Palo.PICAS), Carta(1, Palo.DIAMANTES), Carta(13, Palo.TREBOLES),
        Carta(9, Palo.DIAMANTES), Carta(11, Palo.TREBOLES), Carta(4, Palo.CORAZONES), Carta(10, Palo.PICAS),
        Carta(2, Palo.DIAMANTES),
    )
    // Las demás cartas, siempre en el mismo orden, para las ocultas y el mazo
    val resto = Palo.entries.flatMap { p -> (1..13).map { Carta(it, p) } }
        .filter { it !in fijas }.shuffled(Random(7)).toMutableList()
    fun ocultas(n: Int) = List(n) { resto.removeAt(resto.lastIndex) }
    fun arriba(v: Int, p: Palo) = Carta(v, p, bocaArriba = true)
    val columnas = listOf(
        listOf(arriba(7, Palo.CORAZONES)),
        listOf(Carta(1, Palo.DIAMANTES), arriba(6, Palo.PICAS)),
        ocultas(2) + arriba(13, Palo.TREBOLES),
        ocultas(3) + arriba(9, Palo.DIAMANTES),
        ocultas(4) + arriba(11, Palo.TREBOLES),
        ocultas(5) + arriba(4, Palo.CORAZONES),
        ocultas(6) + arriba(10, Palo.PICAS),
    )
    // La última del mazo es la que sale primero
    return Estado(mazo = resto + Carta(2, Palo.DIAMANTES), descarte = emptyList(), bases = List(4) { emptyList() }, columnas = columnas, robar3 = false)
}

private val PASOS = listOf(
    PasoTutorial("Arriba a la derecha están las **4 bases**. La meta es subir ahí todas las cartas, una base por palo, del **As al Rey (K)**.", "bases", "Siguiente"),
    PasoTutorial("Abajo están las **7 columnas**. Ahí las cartas se acomodan **bajando de número** y **alternando color**: rojo sobre negro, negro sobre rojo.", "columnas", "Siguiente"),
    PasoTutorial("Este **6 negro** cabe sobre el **7 rojo**. **Tócalo** y se mueve solo. (También se puede arrastrar.)", "arriba1"),
    PasoTutorial("¡Se volteó la carta de abajo! Es un **As**. Los Ases suben a las bases: **tócalo**.", "arriba1"),
    PasoTutorial("Cuando ya no ves jugadas, **toca el mazo** para sacar una carta.", "mazo"),
    PasoTutorial("Te salió el **2♦**. Va encima del As del mismo palo: **tócalo**.", "descarte"),
    PasoTutorial("Un lugar vacío solo acepta un **Rey (K)**. Si te equivocas, usa **Deshacer**. ¡Ganas cuando las 4 bases llegan al K!", "columnas", "Terminar"),
)

/** Tutorial del solitario sobre la mesa de verdad. */
@Composable
fun AprenderSolitario(prefs: Preferencias, preguntar: Boolean, alSalir: () -> Unit, alJugar: () -> Unit) {
    var vuelta by remember { mutableIntStateOf(0) }
    key(vuelta) {
        val marcas = remember { Marcas() }
        val juego = remember { JuegoSolitario(practicaSolitario(), guardar = {}) }
        var paso by remember { mutableIntStateOf(if (preguntar && vuelta == 0) -1 else 0) }
        val e = juego.estado

        // Los pasos sin botón avanzan cuando la jugada ya se hizo
        LaunchedEffect(paso, e) {
            when (paso) {
                2 -> if (e.columnas[0].size == 2) { delay(600); paso = 3 }
                3 -> if (e.bases[Palo.DIAMANTES.ordinal].size == 1) { delay(500); paso = 4 }
                4 -> if (e.descarte.isNotEmpty()) { delay(600); paso = 5 }
                5 -> if (e.bases[Palo.DIAMANTES.ordinal].size == 2) { delay(500); paso = 6 }
            }
        }

        CompositionLocalProvider(LocalMarcas provides marcas) {
            SolitarioPantalla(prefs = prefs, alSalir = alSalir, practica = juego) {
                when {
                    paso < 0 -> BienvenidaTutorial("🂡", alSi = { paso = 0 }, alNo = alJugar)
                    paso >= PASOS.size -> FinTutorial(
                        "Baja de número alternando colores, saca del mazo cuando no haya jugadas y sube todo a las bases del As al K.",
                        alJugar = alJugar, alRepetir = { vuelta++ },
                    )
                    else -> CapaTutorial(marcas, PASOS[paso], paso, PASOS.size, alSiguiente = { paso++ }, alSaltar = alSalir)
                }
            }
        }
    }
}
