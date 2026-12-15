package com.sobremesa.juegos.domino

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

// ------------------------------- TUTORIAL DEL DOMINÓ -------------------------------
// Partida de práctica ya armada para que todo salga como dice la burbuja:
// la fila tiene puntas 2 y 3; tú tienes el 1|3; la compu solo puede poner el 0|1;
// luego no tienes nada y robas el 0|4, que sí cabe.

/** Estado inicial de la práctica (1 contra 1, sin meta). */
fun practicaDomino() = EstadoDomino(
    modo = Modo.UNO, nivel = 0, meta = 0,
    manos = listOf(
        listOf(Ficha(1, 3), Ficha(4, 4), Ficha(4, 6), Ficha(5, 6)),
        listOf(Ficha(0, 1), Ficha(3, 4), Ficha(3, 6), Ficha(4, 5)),
    ),
    monton = listOf(Ficha(2, 2), Ficha(1, 6), Ficha(0, 4)), // se roba la última: 0|4
    cadena = listOf(Puesta(Ficha(2, 5), 2, 5), Puesta(Ficha(5, 5), 5, 5), Puesta(Ficha(3, 5), 5, 3)),
    turno = 0,
    noTiene = listOf(emptySet(), emptySet()),
)

private val PASOS = listOf(
    PasoTutorial("Estas son **tus fichas**. Cada lado tiene puntitos: del 0 (vacío) al 6.", "atril", "Siguiente"),
    PasoTutorial("Esta es la **mesa**. Solo se pone ficha en las **dos puntas** de la fila: aquí hay un **2** y un **3**.", "mesa", "Siguiente"),
    PasoTutorial("Busca una ficha que tenga **2** o **3**. ¡Esta tiene un 3! **Tócala** y se pone sola.", "ficha13"),
    PasoTutorial("Ahora le toca a la **compu**. Mira lo que hace…", "compu"),
    PasoTutorial("La compu puso un **0**. Ahora las puntas son **2** y **0**, y tú no tienes ninguna ficha con 2 ni con 0…", "mesa", "Siguiente"),
    PasoTutorial("Cuando no tienes ficha que sirva, **roba** del montón. **Toca Robar.**", "robar"),
    PasoTutorial("¡Te salió un **0**! Esa sí sirve. **Tócala.**", "ficha04"),
    PasoTutorial("Así se sigue, por turnos. **Gana quien se quede sin fichas** primero y se lleva los puntos que les quedaron a los demás.", "atril", "Terminar"),
)

/**
 * Tutorial del dominó sobre la mesa de verdad.
 * [preguntar]: si sale solo la primera vez, antes pregunta "¿Aprendemos?".
 */
@Composable
fun AprenderDomino(prefs: Preferencias, preguntar: Boolean, alSalir: () -> Unit, alJugar: () -> Unit) {
    // Cada vez que se repite, la práctica empieza de cero
    var vuelta by remember { mutableIntStateOf(0) }
    key(vuelta) {
        val marcas = remember { Marcas() }
        val juego = remember { JuegoDomino(practicaDomino(), guardar = {}, alTerminarPartida = {}) }
        // -1 = pregunta de bienvenida; PASOS.size = terminado
        var paso by remember { mutableIntStateOf(if (preguntar && vuelta == 0) -1 else 0) }
        val e = juego.estado

        // Los pasos sin botón avanzan cuando la jugada ya se hizo
        LaunchedEffect(paso, e) {
            when (paso) {
                2 -> if (e.cadena.any { it.f == Ficha(1, 3) }) { delay(500); paso = 3 }
                3 -> if (e.turno == 0) { delay(1200); paso = 4 }
                5 -> if (Ficha(0, 4) in e.manos[0]) { delay(400); paso = 6 }
                6 -> if (e.cadena.any { it.f == Ficha(0, 4) }) { delay(600); paso = 7 }
            }
        }

        CompositionLocalProvider(LocalMarcas provides marcas) {
            DominoPantalla(
                prefs = prefs,
                alSalir = alSalir,
                practica = juego,
                compuPuede = paso == 3,
            ) {
                when {
                    paso < 0 -> BienvenidaTutorial("🁫", alSi = { paso = 0 }, alNo = alJugar)
                    paso >= PASOS.size -> FinTutorial(
                        "Pon fichas que coincidan con una punta. Si no tienes, roba. Gana quien se quede sin fichas.",
                        alJugar = alJugar, alRepetir = { vuelta++ },
                    )
                    else -> CapaTutorial(marcas, PASOS[paso], paso, PASOS.size, alSiguiente = { paso++ }, alSaltar = alSalir)
                }
            }
        }
    }
}
