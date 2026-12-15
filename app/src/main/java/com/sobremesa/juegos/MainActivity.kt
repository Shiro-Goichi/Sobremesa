package com.sobremesa.juegos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.sobremesa.juegos.ajedrez.AjedrezPantalla
import com.sobremesa.juegos.ajedrez.PrepararAjedrez
import com.sobremesa.juegos.cerca.CercaPantalla
import com.sobremesa.juegos.cerca.ConquianCercaPantalla
import com.sobremesa.juegos.cerca.DominoCercaPantalla
import com.sobremesa.juegos.conquian.ConquianPantalla
import com.sobremesa.juegos.conquian.PrepararConquian
import com.sobremesa.juegos.conquian.ReglasConquian
import com.sobremesa.juegos.domino.AprenderDomino
import com.sobremesa.juegos.ajedrez.AprenderAjedrez
import com.sobremesa.juegos.conquian.AprenderConquian
import com.sobremesa.juegos.solitario.AprenderSolitario
import com.sobremesa.juegos.domino.DominoPantalla
import com.sobremesa.juegos.domino.PrepararDomino
import com.sobremesa.juegos.domino.ReglasDomino
import com.sobremesa.juegos.solitario.Reglas
import com.sobremesa.juegos.solitario.SolitarioPantalla
import com.sobremesa.juegos.ui.AjustesPantalla
import com.sobremesa.juegos.ui.Col
import com.sobremesa.juegos.ui.HistorialPantalla
import com.sobremesa.juegos.ui.InicioPantalla
import com.sobremesa.juegos.ui.PrepararSolitario
import com.sobremesa.juegos.ui.fondoMadera

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Col.Coral, background = Col.MaderaOscura)) {
                CompositionLocalProvider(LocalContentColor provides Col.Crema) { SobremesaApp() }
            }
        }
    }
}

/** Pantallas de la app. */
sealed interface Pantalla {
    data object Inicio : Pantalla
    data object PrepararSolitario : Pantalla
    data object Solitario : Pantalla
    data object PrepararDomino : Pantalla
    data object Domino : Pantalla
    /** Tutorial de un juego ("solitario", "domino", "ajedrez", "conquian"); [preguntar] = salió solo la primera vez. */
    data class Aprender(val juego: String, val preguntar: Boolean) : Pantalla
    data object PrepararAjedrez : Pantalla
    data object Ajedrez : Pantalla
    data object PrepararConquian : Pantalla
    data object Conquian : Pantalla
    data object ConquianCerca : Pantalla
    data object Cerca : Pantalla
    data object DominoCerca : Pantalla
    data object Ajustes : Pantalla
    data object Historial : Pantalla
}

@Composable
fun SobremesaApp() {
    val contexto = LocalContext.current
    val prefs = remember { Preferencias(contexto.applicationContext) }
    // Pila de pantallas: la última es la que se ve
    val pila = remember { mutableStateListOf<Pantalla>(Pantalla.Inicio) }
    fun ir(p: Pantalla) { pila.add(p) }
    fun atras() { if (pila.size > 1) pila.removeAt(pila.lastIndex) }
    fun alInicio() { pila.clear(); pila.add(Pantalla.Inicio) }
    // Cambia la pantalla de preparar por la partida del juego
    fun jugar(juego: String, nueva: Boolean) {
        if (nueva) when (juego) {
            "solitario" -> { prefs.abandonarSolitario(); prefs.guardarSolitario(Reglas.nueva(prefs.robar3)) }
            "domino" -> { prefs.abandonarDomino(); prefs.guardarDomino(ReglasDomino.nuevaPartida(prefs.modoDomino(), prefs.dominoNivel, prefs.dominoMeta)) }
            "ajedrez" -> { prefs.abandonarAjedrez(); prefs.guardarAjedrez(prefs.nuevaAjedrez()) }
            "conquian" -> { prefs.abandonarConquian(); prefs.guardarConquian(ReglasConquian.nuevaPartida(prefs.opcionesConquian())) }
        }
        pila.removeAt(pila.lastIndex)
        ir(
            when (juego) {
                "solitario" -> Pantalla.Solitario
                "domino" -> Pantalla.Domino
                "ajedrez" -> Pantalla.Ajedrez
                else -> Pantalla.Conquian
            }
        )
    }
    // Botón "Jugar": la primera vez de cada juego, antes ofrece el tutorial
    fun alJugar(juego: String): (Boolean) -> Unit = { nueva ->
        if (nueva && !prefs.aprendio(juego)) ir(Pantalla.Aprender(juego, true)) else jugar(juego, nueva)
    }
    fun alAprender(juego: String): () -> Unit = { ir(Pantalla.Aprender(juego, false)) }

    // En el juego, "atrás" abre la pausa (lo maneja la pantalla del juego)
    // Al abrir la app, la versión de prueba revisa si hay una nueva
    LaunchedEffect(Unit) { if (Actualizador.activo) Actualizador.buscar() }

    BackHandler(enabled = pila.size > 1 && pila.last() != Pantalla.Solitario && pila.last() != Pantalla.Domino && pila.last() !is Pantalla.Aprender && pila.last() != Pantalla.Ajedrez && pila.last() != Pantalla.Cerca && pila.last() != Pantalla.DominoCerca && pila.last() != Pantalla.Conquian && pila.last() != Pantalla.ConquianCerca) { atras() }

    Box(Modifier.fillMaxSize().fondoMadera().systemBarsPadding()) {
        AnimatedContent(
            targetState = pila.last(),
            transitionSpec = { (fadeIn(tween(250)) + scaleIn(tween(250), 0.97f)) togetherWith fadeOut(tween(150)) },
            label = "pantallas",
        ) { p ->
            when (p) {
                Pantalla.Inicio -> InicioPantalla(
                    prefs = prefs,
                    alAbrirSolitario = { ir(Pantalla.PrepararSolitario) },
                    alSeguirSolitario = { ir(Pantalla.Solitario) },
                    alAbrirDomino = { ir(Pantalla.PrepararDomino) },
                    alSeguirDomino = { ir(Pantalla.Domino) },
                    alAbrirAjedrez = { ir(Pantalla.PrepararAjedrez) },
                    alSeguirAjedrez = { ir(Pantalla.Ajedrez) },
                    alAbrirConquian = { ir(Pantalla.PrepararConquian) },
                    alSeguirConquian = { ir(Pantalla.Conquian) },
                    alAjustes = { ir(Pantalla.Ajustes) },
                    alHistorial = { ir(Pantalla.Historial) },
                )
                Pantalla.PrepararSolitario -> PrepararSolitario(
                    prefs = prefs,
                    alAtras = ::atras,
                    alAprender = alAprender("solitario"),
                    alJugar = alJugar("solitario"),
                )
                Pantalla.Solitario -> SolitarioPantalla(prefs = prefs, alSalir = ::alInicio)
                Pantalla.PrepararDomino -> PrepararDomino(
                    prefs = prefs,
                    alAtras = ::atras,
                    alCerca = { ir(Pantalla.DominoCerca) },
                    alAprender = alAprender("domino"),
                    alJugar = alJugar("domino"),
                )
                Pantalla.Domino -> DominoPantalla(prefs = prefs, alSalir = ::alInicio)
                is Pantalla.Aprender -> {
                    // Al salir o al terminar ya no vuelve a salir solo
                    val salir = { prefs.marcarAprendido(p.juego); atras() }
                    val aJugar = {
                        prefs.marcarAprendido(p.juego)
                        atras() // quita el tutorial; queda la pantalla de preparar
                        jugar(p.juego, true)
                    }
                    when (p.juego) {
                        "solitario" -> AprenderSolitario(prefs, p.preguntar, salir, aJugar)
                        "domino" -> AprenderDomino(prefs, p.preguntar, salir, aJugar)
                        "ajedrez" -> AprenderAjedrez(prefs, p.preguntar, salir, aJugar)
                        else -> AprenderConquian(prefs, p.preguntar, salir, aJugar)
                    }
                }
                Pantalla.PrepararAjedrez -> PrepararAjedrez(
                    prefs = prefs,
                    alAtras = ::atras,
                    alCerca = { ir(Pantalla.Cerca) },
                    alAprender = alAprender("ajedrez"),
                    alJugar = alJugar("ajedrez"),
                )
                Pantalla.Ajedrez -> AjedrezPantalla(prefs = prefs, alSalir = ::alInicio)
                Pantalla.PrepararConquian -> PrepararConquian(
                    prefs = prefs,
                    alAtras = ::atras,
                    alCerca = { ir(Pantalla.ConquianCerca) },
                    alAprender = alAprender("conquian"),
                    alJugar = alJugar("conquian"),
                )
                Pantalla.Conquian -> ConquianPantalla(prefs = prefs, alSalir = ::alInicio)
                Pantalla.Cerca -> CercaPantalla(prefs = prefs, alAtras = ::atras, alInicio = ::alInicio)
                Pantalla.DominoCerca -> DominoCercaPantalla(prefs = prefs, alAtras = ::atras, alInicio = ::alInicio)
                Pantalla.ConquianCerca -> ConquianCercaPantalla(prefs = prefs, alAtras = ::atras, alInicio = ::alInicio)
                Pantalla.Ajustes -> AjustesPantalla(prefs = prefs, alAtras = ::atras)
                Pantalla.Historial -> HistorialPantalla(prefs = prefs, alAtras = ::atras)
            }
        }
    }
}
