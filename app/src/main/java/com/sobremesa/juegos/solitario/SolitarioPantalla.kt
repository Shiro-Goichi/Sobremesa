package com.sobremesa.juegos.solitario

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.sobremesa.juegos.Preferencias
import com.sobremesa.juegos.ui.Barra
import com.sobremesa.juegos.ui.Boton3D
import com.sobremesa.juegos.ui.BotonPrincipal
import com.sobremesa.juegos.ui.BotonRedondo
import com.sobremesa.juegos.ui.BotonSecundario
import com.sobremesa.juegos.ui.Col
import com.sobremesa.juegos.ui.Letrero
import com.sobremesa.juegos.ui.TELAS
import com.sobremesa.juegos.ui.Tela
import com.sobremesa.juegos.ui.fieltro
import com.sobremesa.juegos.ui.reloj
import kotlinx.coroutines.delay

@Composable
fun SolitarioPantalla(prefs: Preferencias, alSalir: () -> Unit) {
    val juego = remember {
        JuegoSolitario(prefs.partidaSolitario ?: Reglas.nueva(prefs.robar3), prefs::guardarSolitario)
    }
    var pausado by remember { mutableStateOf(false) }
    var confirmarNueva by remember { mutableStateOf(false) }
    var terminando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    val vibrador = LocalHapticFeedback.current
    val e = juego.estado

    fun sentir(bien: Boolean) {
        if (prefs.vibracion) vibrador.performHapticFeedback(if (bien) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
    }

    // "Atrás" abre la pausa
    BackHandler { pausado = !pausado }

    // Si la app se va al fondo, se pausa
    val ciclo by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val activa = ciclo.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(activa) { if (!activa) pausado = true }

    // Reloj: corre solo mientras se juega
    LaunchedEffect(pausado, e.ganado, activa) {
        if (!pausado && !e.ganado && activa) while (true) { delay(1000); juego.tick() }
    }
    // Terminar solo: sube las cartas a las bases una por una
    LaunchedEffect(terminando) {
        if (terminando) {
            while (juego.pasoTerminar()) delay(90)
            terminando = false
        }
    }
    // La pista y los avisos se borran solos
    LaunchedEffect(juego.pista) { if (juego.pista != null) { delay(2500); juego.pista = null } }
    LaunchedEffect(aviso) { if (aviso != null) { delay(2500); aviso = null } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Solitario", izquierda = { BotonRedondo("⏸", "Pausa") { pausado = true } })
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("⏱ ${reloj(e.segundos)}", fontSize = 14.sp, color = Col.TextoSuave)
                Row {
                    Text("Movimientos ", fontSize = 14.sp, color = Col.TextoSuave)
                    Text("${e.movimientos}", fontSize = 14.sp, color = Col.Oro, fontWeight = FontWeight.Bold)
                }
            }

            Mesa(juego, TELAS[prefs.tela], Modifier.weight(1f)) { sentir(it) }

            Text(
                aviso ?: "",
                Modifier.fillMaxWidth().height(22.dp),
                textAlign = TextAlign.Center, fontSize = 13.sp, color = Col.Oro,
            )

            // Herramientas
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Herramienta("↶", "Deshacer", Modifier.weight(1f), juego.puedeDeshacer && !terminando) { juego.deshacer() }
                if (e.sePuedeTerminar) {
                    Herramienta("⚡", "Terminar", Modifier.weight(1f), !terminando) { terminando = true }
                } else if (prefs.pistas) {
                    Herramienta("💡", "Pista", Modifier.weight(1f)) {
                        juego.pedirPista()
                        if (juego.pista == null) aviso = "No quedan jugadas. Prueba con una nueva."
                    }
                }
                Herramienta("＋", "Nueva", Modifier.weight(1f), !terminando) { confirmarNueva = true }
            }
        }

        // Ventanas encima
        when {
            e.ganado -> Letrero {
                Text("🎉", fontSize = 48.sp)
                Text("¡Ganaste!", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("${e.movimientos} movimientos · ${reloj(e.segundos)}", fontSize = 15.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Otra partida") { juego.nueva(prefs.robar3) }
                BotonSecundario("Salir al inicio") { prefs.guardarSolitario(null); alSalir() }
            }
            confirmarNueva -> Letrero(onFuera = { confirmarNueva = false }) {
                Text("¿Empezar otra partida?", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Se pierde la partida de ahora.", fontSize = 14.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Sí, otra") { confirmarNueva = false; juego.nueva(prefs.robar3) }
                BotonSecundario("No, seguir") { confirmarNueva = false }
            }
            pausado -> Letrero(onFuera = { pausado = false }) {
                Text("Pausa", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Tu partida se guarda sola.", fontSize = 14.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Seguir jugando") { pausado = false }
                BotonSecundario("Salir al inicio") { alSalir() }
            }
        }
    }
}

/** Botón de herramienta con ícono arriba y texto abajo. */
@Composable
private fun Herramienta(icono: String, texto: String, modifier: Modifier, habilitado: Boolean = true, onClick: () -> Unit) {
    Boton3D(
        onClick, modifier.heightIn(min = 62.dp),
        habilitado = habilitado,
        rellenoInterno = PaddingValues(vertical = 6.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icono, fontSize = 20.sp, color = androidx.compose.ui.graphics.Color.White)
            Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White)
        }
    }
}

/** La mesa con el mazo, el descarte, las bases y las 7 columnas. */
@Composable
private fun Mesa(juego: JuegoSolitario, tela: Tela, modifier: Modifier, sentir: (Boolean) -> Unit) {
    val e = juego.estado
    val pista = juego.pista
    fun tocar(o: Lugar) = sentir(juego.tocar(o))

    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            // Un poco inclinada hacia atrás, como una mesa vista de frente
            .graphicsLayer {
                rotationX = 8f
                transformOrigin = TransformOrigin(0.5f, 1f)
                cameraDistance = 20f * density
            }
            .shadow(14.dp, RoundedCornerShape(20.dp))
            .background(Col.MaderaClara, RoundedCornerShape(20.dp))
            .padding(7.dp)
            .fieltro(tela, RoundedCornerShape(14.dp))
            .padding(6.dp)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val hueco = 4.dp
            val ancho = (maxWidth - hueco * 6) / 7
            val alto = ancho * ALTO

            Column {
                // ---- Fila de arriba: mazo, descarte y bases ----
                Row(horizontalArrangement = Arrangement.spacedBy(hueco)) {
                    val pistaMazo = pista?.origen == Lugar.Mazo
                    Box(Modifier.clickable(null, null) { sentir(juego.robar()) }) {
                        if (e.mazo.isNotEmpty()) DorsoCarta(ancho, resaltada = pistaMazo)
                        else Hueco(ancho, texto = if (e.descarte.isNotEmpty()) "↻" else "", resaltada = pistaMazo)
                    }
                    // Descarte en abanico (hasta 3 cartas)
                    Box(Modifier.width(ancho * 2 + hueco)) {
                        val visibles = e.descarte.takeLast(if (e.robar3) 3 else 1)
                        if (visibles.isEmpty()) Hueco(ancho)
                        visibles.forEachIndexed { k, c ->
                            val arriba = k == visibles.lastIndex
                            key(c.id) {
                                CartaVista(
                                    c, ancho,
                                    Modifier
                                        .offset(x = ancho * 0.3f * k)
                                        .then(if (arriba) Modifier.clickable(null, null) { tocar(Lugar.Descarte) } else Modifier),
                                    resaltada = arriba && pista?.origen == Lugar.Descarte,
                                    voltearAlAparecer = true,
                                )
                            }
                        }
                    }
                    // Bases, una por palo
                    repeat(4) { i ->
                        val base = e.bases[i]
                        val res = pista?.origen == Lugar.Base(i) || pista?.destino == Lugar.Base(i)
                        Box(Modifier.clickable(null, null) { if (base.isNotEmpty()) tocar(Lugar.Base(i)) }) {
                            if (base.isEmpty()) Hueco(ancho, texto = Palo.entries[i].simbolo, resaltada = res)
                            else key(base.last().id) { CartaVista(base.last(), ancho, resaltada = res) }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // ---- Las 7 columnas ----
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    val disponible = maxHeight
                    Row(horizontalArrangement = Arrangement.spacedBy(hueco)) {
                        e.columnas.forEachIndexed { i, col ->
                            val pasoAbajo = alto * 0.16f
                            val pasoArriba = alto * 0.30f
                            val ocultas = col.count { !it.bocaArriba }
                            val largo = pasoAbajo * ocultas + pasoArriba * (col.size - ocultas - 1).coerceAtLeast(0) + alto
                            // Si la columna no cabe, se aprietan las cartas
                            val factor = if (largo > disponible && col.size > 1) ((disponible - alto) / (largo - alto)).coerceIn(0.15f, 1f) else 1f

                            Box(Modifier.width(ancho).fillMaxHeight()) {
                                if (col.isEmpty()) Hueco(ancho, texto = "K", resaltada = pista?.destino == Lugar.Columna(i))
                                var y = 0.dp
                                col.forEachIndexed { j, c ->
                                    val o = pista?.origen
                                    val res = (o is Lugar.Columna && o.i == i && j >= o.desde) ||
                                        (j == col.lastIndex && pista?.destino == Lugar.Columna(i))
                                    val yCarta = y
                                    key(c.id) {
                                        CartaVista(
                                            c, ancho,
                                            Modifier
                                                .offset(y = yCarta)
                                                .then(if (c.bocaArriba) Modifier.clickable(null, null) { tocar(Lugar.Columna(i, j)) } else Modifier),
                                            resaltada = res,
                                        )
                                    }
                                    y += (if (c.bocaArriba) pasoArriba else pasoAbajo) * factor
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
