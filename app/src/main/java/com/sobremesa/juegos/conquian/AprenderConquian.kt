package com.sobremesa.juegos.conquian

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

// ------------------------------- TUTORIAL DEL CONQUIÁN -------------------------------
// Partida armada de 2, sin cambio ni reloj: tienes el 5 de oros y el 5 de copas,
// y la carta de arriba del mazo es el 5 de espadas. Así bajas tu primer juego.

private const val CINCO_OROS = 4
private const val CINCO_COPAS = 14
private const val CINCO_ESPADAS = 24

/** Estado inicial de la práctica: empiezas tú sacando del mazo. */
fun practicaConquian(): EstadoConquian {
    val mia = listOf(0, CINCO_OROS, 9, CINCO_COPAS, 16, 27, 31, 38)
    val compu = listOf(7, 11, 12, 18, 26, 29, 33, 35)
    val mazo = (0 until 40).filter { it !in mia && it !in compu && it != CINCO_ESPADAS }.shuffled(Random(5)) + CINCO_ESPADAS
    return EstadoConquian(
        op = OpcionesConquian(jugadores = 2, meta = 1, cambio = false, reloj = false),
        manos = listOf(mia, compu), bajadas = listOf(emptyList(), emptyList()),
        mazo = mazo, tiradas = emptyList(), turno = 0, fase = FaseConquian.SACAR,
        victorias = listOf(0, 0),
    )
}

private val PASOS = listOf(
    PasoTutorial("Estas son **tus 8 cartas**. Para ganar hay que **bajar 9 cartas** en juegos: **3 o 4 del mismo número**, o **3 o más seguidas del mismo palo**.", "mano", "Siguiente"),
    PasoTutorial("En tu turno **sacas una carta del mazo**. **Toca Sacar del mazo.**", "acciones"),
    PasoTutorial("¡Salió el **5 de espadas**! Con tus otros **dos 5** hace un juego. **Toca tus dos 5** y luego **Bajar**.", "mano+acciones"),
    PasoTutorial("Después de bajar **tiras** una carta que no te sirva: **tócala** y luego **Tirar**.", "mano+acciones"),
    PasoTutorial("Ahora juega la **compu**. Mira…", "mesa"),
    PasoTutorial("Así se sigue por turnos. Lo que nadie usa se va a la **basura**, y el otro lo puede pedir con **¡La quiero!**. Gana quien baje primero **9 cartas**.", "mesa", "Terminar"),
)

/** Tutorial del conquián sobre la mesa de verdad. */
@Composable
fun AprenderConquian(prefs: Preferencias, preguntar: Boolean, alSalir: () -> Unit, alJugar: () -> Unit) {
    var vuelta by remember { mutableIntStateOf(0) }
    key(vuelta) {
        val marcas = remember { Marcas() }
        val juego = remember { JuegoConquian(practicaConquian(), guardar = {}, alTerminar = {}) }
        var paso by remember { mutableIntStateOf(if (preguntar && vuelta == 0) -1 else 0) }
        val e = juego.estado

        // Los pasos sin botón avanzan cuando la jugada ya se hizo
        LaunchedEffect(paso, e) {
            when (paso) {
                1 -> if (e.fase == FaseConquian.MIRAR) { delay(700); paso = 2 }
                2 -> if (e.bajadas[0].isNotEmpty()) { delay(600); paso = 3 }
                3 -> if (e.fase != FaseConquian.TIRAR) { delay(300); paso = 4 }
                4 -> if (e.leToca == 0 || e.fase == FaseConquian.FIN) { delay(900); paso = 5 }
            }
        }

        CompositionLocalProvider(LocalMarcas provides marcas) {
            ConquianPantalla(prefs = prefs, alSalir = alSalir, practica = juego) {
                when {
                    paso < 0 -> BienvenidaTutorial("🂱", alSi = { paso = 0 }, alNo = alJugar)
                    paso >= PASOS.size -> FinTutorial(
                        "Saca, baja juegos de 3 o más (mismo número o seguidas del mismo palo), tira lo que no sirva y pide de la basura lo que te sirva.",
                        alJugar = alJugar, alRepetir = { vuelta++ },
                    )
                    else -> CapaTutorial(marcas, PASOS[paso], paso, PASOS.size, alSiguiente = { paso++ }, alSaltar = alSalir)
                }
            }
        }
    }
}
