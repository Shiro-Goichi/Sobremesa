package com.sobremesa.juegos.ajedrez

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.sobremesa.juegos.Preferencias
import com.sobremesa.juegos.ui.BienvenidaTutorial
import com.sobremesa.juegos.ui.CapaTutorial
import com.sobremesa.juegos.ui.FinTutorial
import com.sobremesa.juegos.ui.LocalMarcas
import com.sobremesa.juegos.ui.Marcas
import com.sobremesa.juegos.ui.PasoTutorial
import kotlinx.coroutines.delay

// ------------------------------- TUTORIAL DEL AJEDREZ -------------------------------
// Partida de verdad contra la compu (fácil), con blancas. Se iluminan las casillas
// del peón del rey (e2 a e4) y del caballo (g1 a f3), que siempre se pueden jugar.

private val PASOS = listOf(
    PasoTutorial("Este es el **tablero**. Tú llevas las **blancas** (abajo) y siempre empiezan ellas.", "tablero", "Siguiente"),
    PasoTutorial("Los **peones** avanzan derecho; la primera vez pueden avanzar **2 casillas**. **Toca este peón** y luego la casilla de hasta arriba.", "peon"),
    PasoTutorial("Ahora le toca a la **compu** con las negras. Mira lo que hace…", "tablero"),
    PasoTutorial("El **caballo** salta en forma de **L**: dos casillas y una de lado. **Toca el caballo** y luego la casilla iluminada de arriba.", "caballo"),
    PasoTutorial("Otra vez la compu…", "tablero"),
    PasoTutorial("Cada pieza se mueve distinto: el **alfil** en diagonal, la **torre** en línea recta, la **dama** como los dos y el **rey** un paso a cualquier lado.", "tablero", "Siguiente"),
    PasoTutorial("Al tocar una pieza se marcan los lugares a donde puede ir. Para **comer**, lleva tu pieza a donde está una rival.", "tablero", "Siguiente"),
    PasoTutorial("Si el rey está amenazado es **jaque** y hay que salvarlo. Si ya no tiene salida es **jaque mate**: ¡ganó quien lo atrapó!", "tablero", "Terminar"),
)

/** Rectángulo que junta varias casillas (vistas con las blancas abajo). */
private fun casillas(t: Rect, vararg cs: Int): Rect {
    val u = t.width / 8f
    return cs.map { c -> Rect(t.left + columna(c) * u, t.top + fila(c) * u, t.left + (columna(c) + 1) * u, t.top + (fila(c) + 1) * u) }
        .reduce { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
}

/** Tutorial del ajedrez sobre el tablero de verdad. */
@Composable
fun AprenderAjedrez(prefs: Preferencias, preguntar: Boolean, alSalir: () -> Unit, alJugar: () -> Unit) {
    var vuelta by remember { mutableIntStateOf(0) }
    key(vuelta) {
        val marcas = remember { Marcas() }
        val juego = remember {
            JuegoAjedrez(PartidaAjedrez(modo = CONTRA_COMPU, nivel = 0, jugadorBlancas = true), guardar = {}, alTerminar = {})
        }
        var paso by remember { mutableIntStateOf(if (preguntar && vuelta == 0) -1 else 0) }
        val jugadas = juego.partida.movs.size

        // Casillas que se iluminan, sacadas de dónde quedó el tablero
        val tablero = marcas.zonas["tablero"]
        LaunchedEffect(tablero) {
            if (tablero != null) {
                marcas.zonas["peon"] = casillas(tablero, 52, 36)    // e2 a e4
                marcas.zonas["caballo"] = casillas(tablero, 62, 45) // g1 a f3
            }
        }

        // Los pasos sin botón avanzan cuando ya se jugó
        LaunchedEffect(paso, jugadas) {
            when (paso) {
                1 -> if (jugadas >= 1) { delay(300); paso = 2 }
                2 -> if (jugadas >= 2) { delay(1200); paso = 3 }
                3 -> if (jugadas >= 3) { delay(300); paso = 4 }
                4 -> if (jugadas >= 4) { delay(1200); paso = 5 }
            }
        }

        CompositionLocalProvider(LocalMarcas provides marcas) {
            AjedrezPantalla(prefs = prefs, alSalir = alSalir, practica = juego) {
                when {
                    paso < 0 -> BienvenidaTutorial("♞", alSi = { paso = 0 }, alNo = alJugar)
                    paso >= PASOS.size -> FinTutorial(
                        "Mueve una pieza por turno, cuida a tu rey y trata de dar jaque mate al rey rival.",
                        alJugar = alJugar, alRepetir = { vuelta++ },
                    )
                    else -> CapaTutorial(marcas, PASOS[paso], paso, PASOS.size, alSiguiente = { paso++ }, alSaltar = alSalir)
                }
            }
        }
    }
}
