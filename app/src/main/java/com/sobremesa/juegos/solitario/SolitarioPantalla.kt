package com.sobremesa.juegos.solitario

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import com.sobremesa.juegos.ui.LocalMarcas
import com.sobremesa.juegos.ui.marca
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SolitarioPantalla(
    prefs: Preferencias,
    alSalir: () -> Unit,
    /** Partida armada para el tutorial (no se guarda); null = partida normal. */
    practica: JuegoSolitario? = null,
    /** Lo que va encima de la mesa (la capa del tutorial). */
    encima: @Composable () -> Unit = {},
) {
    val juego = remember {
        practica ?: JuegoSolitario(
            prefs.partidaSolitario ?: Reglas.nueva(prefs.robar3),
            guardar = prefs::guardarSolitario,
            alGanar = { s, m -> prefs.registrarGanada("solitario", s, m) },
        )
    }
    var pausado by remember { mutableStateOf(false) }
    var confirmarNueva by remember { mutableStateOf(false) }
    var terminando by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var buscandoPista by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()
    val vibrador = LocalHapticFeedback.current
    val e = juego.estado
    // Revisa en segundo plano si ya no hay forma de avanzar (después de cada movimiento)
    var atoradoEn by remember { mutableStateOf<Estado?>(null) }
    LaunchedEffect(e) {
        if (practica != null) return@LaunchedEffect
        val sin = withContext(Dispatchers.Default) { Reglas.sinJugadas(e) { !isActive } }
        if (sin) atoradoEn = e
    }
    val atorado = atoradoEn === e
    var avisoCerradoEn by remember { mutableStateOf<Estado?>(null) }
    fun otraPartida() {
        prefs.abandonarSolitario()
        juego.nueva(prefs.robar3)
    }

    // Vibra solo cuando la jugada sí se hizo
    fun sentir(bien: Boolean) {
        if (bien && prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // "Atrás" abre la pausa
    BackHandler { if (practica != null) alSalir() else pausado = !pausado }

    // Si la app se va al fondo, se pausa
    val ciclo by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val activa = ciclo.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(activa) { if (!activa && practica == null) pausado = true }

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
            Barra("Solitario", izquierda = { BotonRedondo("⏸", "Pausa") { if (practica != null) alSalir() else pausado = true } })
            Marcador(juego)

            Mesa(juego, TELAS[prefs.tela], Modifier.weight(1f), ::sentir)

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
                } else if (prefs.pistas && practica == null) {
                    Herramienta("💡", "Pista", Modifier.weight(1f), !buscandoPista) {
                        // La pista busca en segundo plano para no trabar el juego
                        buscandoPista = true
                        val antes = e
                        alcance.launch {
                            val j = withContext(Dispatchers.Default) { Reglas.pista(antes) { !isActive } }
                            buscandoPista = false
                            if (juego.estado === antes) {
                                juego.pista = j
                                if (j == null) aviso = "No quedan jugadas. Prueba con una nueva."
                            }
                        }
                    }
                }
                Herramienta("＋", "Nueva", Modifier.weight(1f), !terminando) { confirmarNueva = true }
            }
        }

        encima()

        // Ventanas encima
        when {
            e.ganado -> Letrero {
                Text("🎉", fontSize = 48.sp)
                Text("¡Ganaste!", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("${e.movimientos} movimientos · ${reloj(juego.segundos)}", fontSize = 15.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Otra partida") { juego.nueva(prefs.robar3) }
                BotonSecundario("Salir al inicio") { prefs.guardarSolitario(null); alSalir() }
            }
            confirmarNueva -> Letrero(onFuera = { confirmarNueva = false }) {
                Text("¿Empezar otra partida?", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Se pierde la partida de ahora.", fontSize = 14.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Sí, otra") { confirmarNueva = false; otraPartida() }
                BotonSecundario("No, seguir") { confirmarNueva = false }
            }
            pausado -> Letrero(onFuera = { pausado = false }) {
                Text("Pausa", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Tu partida se guarda sola.", fontSize = 14.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Seguir jugando") { pausado = false }
                BotonSecundario("Salir al inicio") { alSalir() }
            }
            atorado && !terminando && avisoCerradoEn !== e -> Letrero(onFuera = { avisoCerradoEn = e }) {
                Text("😕", fontSize = 44.sp)
                Text("Ya no quedan jugadas", fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(
                    "Revisamos todas las jugadas posibles y ninguna te deja destapar una carta ni subir otra a las bases. Si empiezas otra, esta cuenta como perdida.",
                    fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Partida nueva") { otraPartida() }
                if (juego.puedeDeshacer) BotonSecundario("Deshacer") { juego.deshacer() }
                BotonSecundario("Ver la mesa") { avisoCerradoEn = e }
            }
        }
    }
}

/** Reloj y movimientos. Va aparte para que solo esto cambie cada segundo. */
@Composable
private fun Marcador(juego: JuegoSolitario) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("⏱ ${reloj(juego.segundos)}", fontSize = 14.sp, color = Col.TextoSuave)
        Row {
            Text("Movimientos ", fontSize = 14.sp, color = Col.TextoSuave)
            Text("${juego.estado.movimientos}", fontSize = 14.sp, color = Col.Oro, fontWeight = FontWeight.Bold)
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
            Text(icono, fontSize = 20.sp, color = Color.White)
            Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

// ------------------------------- MESA -------------------------------

/** Cartas que se están arrastrando y cuánto se han movido. */
private class Arrastre(val origen: Lugar) {
    var dx by mutableFloatStateOf(0f)
    var dy by mutableFloatStateOf(0f)
}

/** Posición vertical de cada carta en una columna; se aprietan si no caben. */
private fun posiciones(col: List<Carta>, alto: Dp, disponible: Dp): List<Dp> {
    val pasoAbajo = alto * 0.16f
    val pasoArriba = alto * 0.30f
    val ocultas = col.count { !it.bocaArriba }
    val largo = pasoAbajo * ocultas + pasoArriba * (col.size - ocultas - 1).coerceAtLeast(0) + alto
    val factor = if (largo > disponible && col.size > 1) ((disponible - alto) / (largo - alto)).coerceIn(0.15f, 1f) else 1f
    var y = 0.dp
    return col.map { c ->
        val actual = y
        y += (if (c.bocaArriba) pasoArriba else pasoAbajo) * factor
        actual
    }
}

/**
 * Medidas de la mesa en píxeles. Se usan las mismas para dibujar y para saber
 * qué carta se tocó, así el toque siempre cae donde se ve.
 */
private class Geometria(
    val ancho: Float, val alto: Float, val hueco: Float,
    val yColumnas: Float, val abanico: Float, val ys: List<List<Float>>,
) {
    fun x(lugar: Int) = lugar * (ancho + hueco)
    private fun lugarX(px: Float) = (px / (ancho + hueco)).toInt().coerceIn(0, 6)

    /** Qué hay bajo el dedo (solo cosas que se pueden tocar o arrastrar). */
    fun lugarEn(p: Offset, e: Estado): Lugar? {
        val i = lugarX(p.x)
        if (p.y < yColumnas) {
            if (p.y > alto + hueco * 2) return null
            return when (i) {
                0 -> Lugar.Mazo
                1, 2 -> if (e.descarte.isNotEmpty()) Lugar.Descarte else null
                else -> if (e.bases[i - 3].isNotEmpty()) Lugar.Base(i - 3) else null
            }
        }
        val col = e.columnas[i]
        val y = p.y - yColumnas
        for (j in col.indices.reversed()) {
            if (y >= ys[i][j] && y <= ys[i][j] + alto) return if (col[j].bocaArriba) Lugar.Columna(i, j) else null
        }
        return null
    }

    /** Esquina de arriba a la izquierda de la carta que se arrastra. */
    fun esquinaDe(o: Lugar, e: Estado): Offset = when (o) {
        is Lugar.Columna -> Offset(x(o.i), yColumnas + ys[o.i][o.desde])
        Lugar.Descarte -> Offset(x(1) + abanico * (minOf(e.descarte.size, if (e.robar3) 3 else 1) - 1), 0f)
        is Lugar.Base -> Offset(x(3 + o.i), 0f)
        Lugar.Mazo -> Offset.Zero
    }

    /** Dónde caen las cartas soltadas, según el centro de la carta arrastrada. */
    fun destinoEn(centro: Offset, carta: Carta): Lugar? {
        if (centro.x < 0 || centro.x > x(7)) return null
        val i = lugarX(centro.x)
        // Arriba: cualquier base sirve, la carta va a la de su palo
        return if (centro.y < yColumnas) (if (i >= 3) Lugar.Base(carta.palo.ordinal) else null) else Lugar.Columna(i)
    }
}

/** La mesa con el mazo, el descarte, las bases y las 7 columnas. */
@Composable
private fun Mesa(juego: JuegoSolitario, tela: Tela, modifier: Modifier, sentir: (Boolean) -> Unit) {
    val e = juego.estado
    val pista = juego.pista
    var arrastre by remember { mutableStateOf<Arrastre?>(null) }
    val sentirActual by rememberUpdatedState(sentir)

    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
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
            val yColumnas = alto + 14.dp
            val abanico = ancho * 0.3f
            val anchoMesa = maxWidth
            val altoMesa = maxHeight
            val ys = e.columnas.map { posiciones(it, alto, maxHeight - yColumnas) }
            val geo = with(LocalDensity.current) {
                Geometria(ancho.toPx(), alto.toPx(), hueco.toPx(), yColumnas.toPx(), abanico.toPx(), ys.map { l -> l.map { it.toPx() } })
            }
            val geoActual by rememberUpdatedState(geo)
            val estadoActual by rememberUpdatedState(e)
            val a = arrastre

            // Aplica el movimiento del dedo a las cartas que se arrastran
            fun Modifier.siArrastra(si: Boolean): Modifier =
                if (si && a != null) zIndex(10f).graphicsLayer {
                    translationX = a.dx
                    translationY = a.dy
                    shadowElevation = 18f
                    shape = RoundedCornerShape(12)
                } else this

            fun xDp(i: Int) = (ancho + hueco) * i

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val abajo = awaitFirstDown()
                            val g = geoActual
                            val est = estadoActual
                            val lugar = g.lugarEn(abajo.position, est)
                            var movido = false
                            var arr: Arrastre? = null
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val dedo = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                                    val delta = dedo.position - abajo.position
                                    if (!dedo.pressed) {
                                        if (arr != null) {
                                            // Se soltó: se mueve si el lugar acepta las cartas
                                            val cartas = Reglas.cartasDe(est, arr.origen)
                                            val centro = g.esquinaDe(arr.origen, est) + delta + Offset(g.ancho / 2, g.alto / 2)
                                            val destino = cartas.firstOrNull()?.let { g.destinoEn(centro, it) }
                                            sentirActual(destino != null && juego.moverA(arr.origen, destino))
                                        } else if (!movido) {
                                            // Fue un toque
                                            when (lugar) {
                                                null -> {}
                                                Lugar.Mazo -> sentirActual(juego.robar())
                                                else -> lugar?.let { sentirActual(juego.tocar(it)) }
                                            }
                                        }
                                        break
                                    }
                                    if (!movido && delta.getDistance() > viewConfiguration.touchSlop) {
                                        movido = true
                                        if (lugar != null && lugar != Lugar.Mazo) {
                                            arr = Arrastre(lugar)
                                            arrastre = arr
                                        }
                                    }
                                    if (arr != null) {
                                        arr.dx = delta.x
                                        arr.dy = delta.y
                                        dedo.consume()
                                    }
                                }
                            } finally {
                                arrastre = null
                            }
                        }
                    }
            ) {
                // ---- Mazo ----
                val pistaMazo = pista?.origen == Lugar.Mazo
                if (e.mazo.isNotEmpty()) DorsoCarta(ancho, resaltada = pistaMazo)
                else Hueco(ancho, texto = if (e.descarte.isNotEmpty()) "↻" else "", resaltada = pistaMazo)

                // ---- Descarte en abanico ----
                val visibles = e.descarte.takeLast(if (e.robar3) 3 else 2)
                if (visibles.isEmpty()) Hueco(ancho, Modifier.offset(x = xDp(1)))
                visibles.forEachIndexed { k, c ->
                    val arriba = k == visibles.lastIndex
                    // Con 1 carta, la de abajo queda escondida debajo (se ve al arrastrar la de arriba)
                    val pos = if (e.robar3) k else 0
                    key(c.id) {
                        CartaVista(
                            c, ancho,
                            Modifier
                                .offset(x = xDp(1) + abanico * pos)
                                .siArrastra(arriba && a?.origen == Lugar.Descarte),
                            resaltada = arriba && pista?.origen == Lugar.Descarte,
                            voltearAlAparecer = true,
                        )
                    }
                }

                // ---- Bases, una por palo ----
                repeat(4) { i ->
                    val base = e.bases[i]
                    val res = pista?.origen == Lugar.Base(i) || pista?.destino == Lugar.Base(i)
                    val x = xDp(3 + i)
                    if (base.size < 2) Hueco(ancho, Modifier.offset(x = x), texto = Palo.entries[i].simbolo, resaltada = res && base.isEmpty())
                    else key(base[base.size - 2].id) { CartaVista(base[base.size - 2], ancho, Modifier.offset(x = x)) }
                    if (base.isNotEmpty()) key(base.last().id) {
                        CartaVista(base.last(), ancho, Modifier.offset(x = x).siArrastra(a?.origen == Lugar.Base(i)), resaltada = res)
                    }
                }

                // ---- Las 7 columnas ----
                e.columnas.forEachIndexed { i, col ->
                    val x = xDp(i)
                    if (col.isEmpty()) Hueco(ancho, Modifier.offset(x = x, y = yColumnas), texto = "K", resaltada = pista?.destino == Lugar.Columna(i))
                    val o = pista?.origen
                    val desdeArrastre = (a?.origen as? Lugar.Columna)?.takeIf { it.i == i }?.desde
                    col.forEachIndexed { j, c ->
                        val res = (o is Lugar.Columna && o.i == i && j >= o.desde) ||
                            (j == col.lastIndex && pista?.destino == Lugar.Columna(i))
                        key(c.id) {
                            CartaVista(
                                c, ancho,
                                Modifier
                                    .offset(x = x, y = yColumnas + ys[i][j])
                                    .siArrastra(desdeArrastre != null && j >= desdeArrastre),
                                resaltada = res,
                            )
                        }
                    }
                }

                // ---- Lugares que el tutorial puede señalar (no se ven ni se tocan) ----
                if (LocalMarcas.current != null) {
                    Box(Modifier.size(ancho, alto).marca("mazo"))
                    Box(Modifier.offset(x = xDp(1)).size(ancho, alto).marca("descarte"))
                    Box(Modifier.offset(x = xDp(3)).size(xDp(4) - hueco, alto).marca("bases"))
                    Box(Modifier.offset(y = yColumnas).size(anchoMesa, altoMesa - yColumnas).marca("columnas"))
                    e.columnas.forEachIndexed { i, col ->
                        if (col.isNotEmpty()) Box(Modifier.offset(x = xDp(i), y = yColumnas + ys[i].last()).size(ancho, alto).marca("arriba$i"))
                    }
                }
            }
        }
    }
}
