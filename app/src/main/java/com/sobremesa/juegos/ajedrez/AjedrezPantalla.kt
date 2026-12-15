package com.sobremesa.juegos.ajedrez

import androidx.activity.compose.BackHandler
import com.sobremesa.juegos.ui.BotonAprender
import com.sobremesa.juegos.ui.marca
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
import com.sobremesa.juegos.ui.Palanca
import com.sobremesa.juegos.ui.RellenoCrema
import com.sobremesa.juegos.ui.Selector
import com.sobremesa.juegos.ui.SombraTexto
import com.sobremesa.juegos.ui.TELAS
import com.sobremesa.juegos.ui.TextoBoton
import com.sobremesa.juegos.ui.fieltro
import com.sobremesa.juegos.ui.fondoMadera
import com.sobremesa.juegos.ui.reloj
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.random.Random

private val NIVELES = listOf("Fácil", "Medio", "Difícil")

/** Una pieza dibujada suelta (para botones y la tapa). */
@Composable
fun PiezaSuelta(tipo: Int, blanca: Boolean, tam: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(tam)) {
        val u = size.width
        dibujarPieza(tipo, blanca, Offset(u / 2, u * 0.95f), u * 0.85f)
    }
}

// ------------------------------- PREPARAR -------------------------------

@Composable
fun PrepararAjedrez(prefs: Preferencias, alAtras: () -> Unit, alCerca: () -> Unit, alAprender: () -> Unit, alJugar: (nueva: Boolean) -> Unit) {
    var verReglas by remember { mutableStateOf(false) }
    val flota by rememberInfiniteTransition(label = "flota").animateFloat(
        0f, -6f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "y",
    )
    Column(Modifier.fillMaxSize()) {
        Barra("Ajedrez", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
        Box(
            Modifier
                .padding(horizontal = 14.dp)
                .fillMaxWidth()
                .height(140.dp)
                .shadow(14.dp, RoundedCornerShape(20.dp))
                .fieltro(TELAS[prefs.tela], RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-14).dp), verticalAlignment = Alignment.Bottom) {
                PiezaSuelta(TORRE, false, 64.dp)
                PiezaSuelta(CABALLO, true, 96.dp, Modifier.graphicsLayer { translationY = flota * density })
                PiezaSuelta(REY, false, 72.dp)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(
                "El clásico de siempre. Lleva tus piezas a dar jaque mate al rey contrario.",
                fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 20.sp,
            )
            val est = prefs.estadisticas("ajedrez")
            if (est.jugadas > 0) {
                Text(
                    "🏆 Ganadas ${est.ganadas} · Perdidas ${est.perdidas} · Tablas ${est.tablas}",
                    Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Col.Oro, fontWeight = FontWeight.SemiBold,
                )
            }
            Etiqueta("Cómo jugar")
            Selector(listOf("🤖 Contra la compu", "👥 2 en este teléfono"), prefs.ajedrezModo) { prefs.cambiarAjedrezModo(it) }
            Boton3D(
                onClick = alCerca, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                relleno = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF3A9BD8), Color(0xFF1C5E94))),
                canto = Color(0xFF123F66),
            ) { TextoBoton("📶 Jugar con alguien cerca", 14) }
            if (prefs.ajedrezModo == CONTRA_COMPU) {
                Etiqueta("Nivel de la computadora")
                Selector(NIVELES, prefs.ajedrezNivel) { prefs.cambiarAjedrezNivel(it) }
                Etiqueta("Tus piezas")
                Selector(listOf("♔ Blancas", "♚ Negras", "🎲 Al azar"), prefs.ajedrezColor) { prefs.cambiarAjedrezColor(it) }
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🔄 Girar el tablero en cada turno", Modifier.weight(1f), fontSize = 14.sp, color = Col.TextoSuave)
                    Palanca(prefs.ajedrezGirar) { prefs.cambiarAjedrezGirar(it) }
                }
                Text(
                    "Ideal para jugar frente a frente con el teléfono en la mesa: cada quien ve sus piezas de su lado. " +
                        "Las partidas entre 2 personas no cuentan en el historial.",
                    Modifier.padding(top = 8.dp).fillMaxWidth().background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(10.dp)).padding(10.dp),
                    fontSize = 13.sp, color = Col.TextoTenue, lineHeight = 18.sp,
                )
            }
            Spacer(Modifier.height(22.dp))
            if (prefs.partidaAjedrez != null) {
                BotonPrincipal("Seguir partida") { alJugar(false) }
                Spacer(Modifier.height(10.dp))
                BotonSecundario("Partida nueva") { alJugar(true) }
            } else {
                BotonPrincipal("Jugar") { alJugar(true) }
            }
            BotonAprender(alAprender)
            Text(
                if (verReglas) "📖 Ocultar" else "📖 Cómo se mueve cada pieza",
                Modifier.fillMaxWidth().clickable { verReglas = !verReglas }.padding(12.dp),
                textAlign = TextAlign.Center, color = Col.TextoSuave, fontSize = 14.sp,
            )
            if (verReglas) {
                Text(
                    "• Peón: avanza 1 (o 2 la primera vez) y come en diagonal. Si llega al final, se convierte en otra pieza.\n" +
                        "• Caballo: salta en forma de L, por encima de las demás.\n" +
                        "• Alfil: en diagonal, lo que quiera.\n" +
                        "• Torre: en línea recta, lo que quiera.\n" +
                        "• Dama: como torre y alfil juntos.\n" +
                        "• Rey: 1 casilla a cualquier lado. Nunca puede quedar en jaque.\n" +
                        "• Enroque: el rey se mueve 2 hacia una torre que no se haya movido, y la torre salta a su lado.\n" +
                        "• Gana quien da jaque mate: el rey contrario está atacado y no tiene escapatoria.\n" +
                        "• Al tocar una pieza verás puntos donde puede moverse.",
                    fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 21.sp,
                )
            }
        }
    }
}

@Composable
internal fun Etiqueta(texto: String) {
    Text(texto, Modifier.padding(top = 16.dp, bottom = 8.dp), fontSize = 13.sp, color = Col.TextoTenue, fontWeight = FontWeight.SemiBold)
}

// ------------------------------- PARTIDA -------------------------------

@Composable
fun AjedrezPantalla(
    prefs: Preferencias,
    alSalir: () -> Unit,
    /** Partida armada para el tutorial (no se guarda); null = partida normal. */
    practica: JuegoAjedrez? = null,
    /** Lo que va encima del tablero (la capa del tutorial). */
    encima: @Composable () -> Unit = {},
) {
    val juego = remember {
        practica ?: JuegoAjedrez(
            prefs.partidaAjedrez ?: prefs.nuevaAjedrez(),
            guardar = prefs::guardarAjedrez,
            alTerminar = { p ->
                if (p.modo == CONTRA_COMPU) {
                    val g = p.final!!.ganador
                    when {
                        g == 0 -> prefs.registrarTablas("ajedrez")
                        (g == 1) == p.jugadorBlancas -> prefs.registrarGanada("ajedrez", p.segundos, p.movs.size)
                        else -> prefs.registrarPerdida("ajedrez")
                    }
                }
            },
        )
    }
    val partida = juego.partida
    val pos = juego.pos
    val contraCompu = partida.modo == CONTRA_COMPU

    var elegida by remember { mutableStateOf<Int?>(null) }
    var pista by remember { mutableStateOf<Mov?>(null) }
    var buscandoPista by remember { mutableStateOf(false) }
    var coronando by remember { mutableStateOf<List<Mov>?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var pausado by remember { mutableStateOf(false) }
    var verJugadas by remember { mutableStateOf(false) }
    var confirmarRendirse by remember { mutableStateOf(false) }
    var confirmarTablas by remember { mutableStateOf(false) }
    var confirmarNueva by remember { mutableStateOf(false) }
    var pasarTelefono by remember { mutableStateOf(false) }
    var verMesa by remember { mutableStateOf(false) }
    val vibrador = LocalHapticFeedback.current
    val alcance = rememberCoroutineScope()

    BackHandler { if (practica != null) alSalir() else pausado = !pausado }
    val ciclo by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val activa = ciclo.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(activa) { if (!activa && practica == null) pausado = true }

    // Reloj de la partida
    LaunchedEffect(pausado, activa, juego.terminada) {
        while (!pausado && activa && !juego.terminada) {
            delay(1000)
            juego.tick()
        }
    }

    // Turno de la computadora (piensa en segundo plano para no trabar la pantalla)
    val turnoCompu = contraCompu && !juego.terminada && pos.blancas != partida.jugadorBlancas
    LaunchedEffect(partida.movs.size, turnoCompu, pausado, activa) {
        if (!turnoCompu || pausado || !activa) return@LaunchedEffect
        val inicio = System.currentTimeMillis()
        val historia = juego.posiciones
        val m = withContext(Dispatchers.Default) {
            val ctx = coroutineContext
            CompuAjedrez.elegir(pos, partida.nivel, historia = historia) { !ctx.isActive }
        } ?: return@LaunchedEffect
        // Que no conteste al instante: se siente más natural
        val falta = 700 - (System.currentTimeMillis() - inicio)
        if (falta > 0) delay(falta)
        juego.jugar(m)
    }
    LaunchedEffect(aviso) { if (aviso != null) { delay(2500); aviso = null } }

    fun jugarPersona(m: Mov) {
        juego.jugar(m)
        elegida = null
        pista = null
        coronando = null
        if (prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val p = juego.partida
        if (p.modo == DOS_JUGADORES && p.girar && !juego.terminada) pasarTelefono = true
    }

    fun tocar(c: Int) {
        if (!juego.turnoPersona || pausado) return
        // Siempre la posición de ahora (no la que había cuando se dibujó el tablero)
        val pos = juego.pos
        val sel = elegida
        if (sel != null) {
            val ms = ReglasAjedrez.legales(pos).filter { it.de == sel && it.a == c }
            if (ms.size > 1) { coronando = ms; return }
            if (ms.size == 1) { jugarPersona(ms[0]); return }
        }
        val pz = pos.t[c]
        val propia = pz != 0 && (pz > 0) == pos.blancas
        elegida = when {
            !propia || c == sel -> null
            ReglasAjedrez.legalesDesde(pos, c).isEmpty() -> { aviso = "Esa pieza no se puede mover ahora"; null }
            else -> c
        }
    }

    // Abajo va quien juega: en contra la compu, tu color; entre 2, quien tiene el turno (si se gira)
    val volteado = if (contraCompu) !partida.jugadorBlancas else partida.girar && !pos.blancas
    val abajoBlancas = !volteado
    val destinos = elegida?.let { e -> ReglasAjedrez.legalesDesde(pos, e) } ?: emptyList()

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra(
                if (contraCompu) "Ajedrez" else "Ajedrez · 2 jugadores",
                izquierda = { BotonRedondo("⏸", "Pausa") { if (practica != null) alSalir() else pausado = true } },
            )
            FilaJugador(juego, blancas = !abajoBlancas)
            Box(
                Modifier
                    .padding(horizontal = 8.dp)
                    .fillMaxWidth()
                    .shadow(12.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .fondoMadera()
                    .padding(7.dp)
            ) {
                TableroAjedrez(
                    pos = pos, volteado = volteado, elegida = elegida, destinos = destinos,
                    ultima = juego.ultima, pista = pista, alTocar = ::tocar,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).marca("tablero"),
                )
            }
            FilaJugador(juego, blancas = abajoBlancas)
            Text(
                aviso ?: estadoTexto(juego, elegida != null, turnoCompu),
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                textAlign = TextAlign.Center, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                color = if (ReglasAjedrez.enJaque(pos) && !juego.terminada) Color(0xFFFF9C8E) else Col.Oro,
            )
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (juego.terminada) {
                    Herramienta("♞", "Otra partida", Modifier.weight(1f)) { verMesa = false; nuevaTrasFin(prefs, juego) }
                    Herramienta("🏠", "Salir", Modifier.weight(1f), onClick = alSalir)
                    Herramienta("📜", "Jugadas", Modifier.weight(1f)) { verJugadas = true }
                } else {
                    Herramienta("↶", "Deshacer", Modifier.weight(1f), juego.turnoPersona && juego.puedeDeshacer()) {
                        juego.deshacer(); elegida = null; pista = null
                    }
                    if (contraCompu) {
                        if (prefs.pistas && practica == null) Herramienta(if (buscandoPista) "⏳" else "💡", "Pista", Modifier.weight(1f), juego.turnoPersona && !buscandoPista) {
                            buscandoPista = true
                            val historia = juego.posiciones
                            alcance.launch {
                                val p = withContext(Dispatchers.Default) { CompuAjedrez.pista(pos, historia) }
                                buscandoPista = false
                                if (p != null && juego.pos === pos) {
                                    pista = p; elegida = p.de
                                    aviso = "💡 Prueba mover esta pieza al cuadro azul"
                                }
                            }
                        }
                    } else {
                        Herramienta("🤝", "Tablas", Modifier.weight(1f)) { confirmarTablas = true }
                    }
                    Herramienta("📜", "Jugadas", Modifier.weight(1f)) { verJugadas = true }
                    Herramienta("🏳", "Rendirse", Modifier.weight(1f), juego.turnoPersona) { confirmarRendirse = true }
                }
            }
        }

        encima()

        // Ventanas encima
        val fin = partida.final
        val nombreTurno = if (pos.blancas) "Blancas" else "Negras"
        when {
            coronando != null -> Letrero(onFuera = { coronando = null }) {
                Text("¡Tu peón llegó al final!", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Elige en qué se convierte:", fontSize = 14.sp, color = Col.TextoSuave)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (tipo in listOf(DAMA, TORRE, ALFIL, CABALLO)) {
                        val m = coronando!!.first { it.corona == tipo }
                        Boton3D(
                            { jugarPersona(m) }, Modifier.weight(1f).heightIn(min = 72.dp),
                            relleno = RellenoCrema, canto = Col.CremaCanto, rellenoInterno = PaddingValues(4.dp),
                        ) { PiezaSuelta(tipo, pos.blancas, 52.dp) }
                    }
                }
                Text("Casi siempre conviene la dama", fontSize = 12.sp, color = Col.TextoTenue)
            }
            fin != null && !verMesa -> Letrero {
                val gano = when {
                    fin.ganador == 0 -> null
                    contraCompu -> (fin.ganador == 1) == partida.jugadorBlancas
                    else -> true
                }
                Text(if (gano == true) "🏆" else if (gano == null) "🤝" else "😕", fontSize = 48.sp)
                Text(
                    when {
                        fin.ganador == 0 -> "Tablas"
                        !contraCompu -> "¡Ganan las ${if (fin.ganador == 1) "blancas" else "negras"}!"
                        gano == true -> "¡Ganaste!"
                        else -> "Esta vez ganó la compu"
                    },
                    fontSize = 23.sp, fontWeight = FontWeight.Bold, style = SombraTexto,
                )
                Text(fin.motivo, fontSize = 15.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
                Text(
                    "${if (contraCompu) "Contra la compu (${NIVELES[partida.nivel].lowercase()}) · " else ""}" +
                        "${(partida.movs.size + 1) / 2} jugadas · ${reloj(juego.segundos)}",
                    fontSize = 13.sp, color = Col.TextoTenue, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Otra partida") { nuevaTrasFin(prefs, juego) }
                BotonSecundario("Ver cómo terminó") { verMesa = true }
                BotonSecundario("Salir al inicio", alSalir)
            }
            pasarTelefono -> Letrero(onFuera = { pasarTelefono = false }) {
                PiezaSuelta(REY, pos.blancas, 64.dp)
                Text("Turno de las $nombreTurno", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Pásale el teléfono a tu rival (o gíralo en la mesa).", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Listo, ya lo tengo") { pasarTelefono = false }
            }
            confirmarRendirse -> Letrero(onFuera = { confirmarRendirse = false }) {
                Text(if (contraCompu) "¿Te rindes?" else "¿Se rinden las $nombreTurno?", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                if (contraCompu) Text("Cuenta como perdida.", fontSize = 14.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Sí, me rindo") { confirmarRendirse = false; elegida = null; juego.rendirse() }
                BotonSecundario("No, seguir") { confirmarRendirse = false }
            }
            confirmarTablas -> Letrero(onFuera = { confirmarTablas = false }) {
                Text("¿Tablas?", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("Si los dos están de acuerdo, la partida termina empatada.", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Sí, tablas") { confirmarTablas = false; elegida = null; juego.tablas() }
                BotonSecundario("No, seguir jugando") { confirmarTablas = false }
            }
            confirmarNueva -> Letrero(onFuera = { confirmarNueva = false }) {
                Text("¿Empezar otra partida?", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (contraCompu) Text("Esta cuenta como perdida.", fontSize = 14.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Sí, otra") {
                    confirmarNueva = false
                    elegida = null; pista = null
                    prefs.abandonarAjedrez()
                    nuevaTrasFin(prefs, juego)
                }
                BotonSecundario("No, seguir") { confirmarNueva = false }
            }
            verJugadas -> Letrero(onFuera = { verJugadas = false }) {
                Text("Jugadas", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                val filas = juego.notas.chunked(2).mapIndexed { i, par -> "${i + 1}.  ${par.joinToString("   ")}" }
                if (filas.isEmpty()) Text("Todavía no hay jugadas.", fontSize = 14.sp, color = Col.TextoSuave)
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState(Int.MAX_VALUE))) {
                    filas.forEach { Text(it, fontSize = 15.sp, color = Col.TextoSuave) }
                }
                Text("R rey · D dama · T torre · A alfil · C caballo · x come · + jaque", fontSize = 11.sp, color = Col.TextoTenue, textAlign = TextAlign.Center)
                BotonPrincipal("Cerrar") { verJugadas = false }
            }
            pausado -> Letrero(onFuera = { pausado = false }) {
                Text("Pausa", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Tu partida se guarda sola.", fontSize = 14.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Seguir jugando") { pausado = false }
                BotonSecundario("Partida nueva") { pausado = false; confirmarNueva = true }
                BotonSecundario("Salir al inicio") { alSalir() }
            }
        }
    }
}

/** Empieza otra partida con las opciones de Preparar (el color "al azar" se vuelve a sortear). */
private fun nuevaTrasFin(prefs: Preferencias, juego: JuegoAjedrez) {
    val color = when (prefs.ajedrezColor) { 0 -> true; 1 -> false; else -> Random.nextBoolean() }
    juego.otra(if (juego.partida.modo == CONTRA_COMPU) color else true)
}

private fun estadoTexto(juego: JuegoAjedrez, eligiendo: Boolean, piensa: Boolean): String {
    val p = juego.partida
    val pos = juego.pos
    p.final?.let { return "Partida terminada: ${it.motivo.lowercase()}" }
    if (piensa) return "La compu está pensando…"
    val jaque = ReglasAjedrez.enJaque(pos)
    val quien = if (p.modo == CONTRA_COMPU) "Tu turno" else "Turno de las ${if (pos.blancas) "blancas" else "negras"}"
    return when {
        jaque -> "¡Jaque! Protege a tu rey"
        eligiendo -> "Toca un punto para mover"
        else -> "$quien: toca una pieza"
    }
}

/** Nombre, avatar y piezas comidas de un bando. */
@Composable
private fun FilaJugador(juego: JuegoAjedrez, blancas: Boolean) {
    val p = juego.partida
    val pos = juego.pos
    val juega = !juego.terminada && pos.blancas == blancas
    val (emoji, nombre, detalle) = when {
        p.modo == DOS_JUGADORES -> Triple(if (blancas) "♔" else "♚", if (blancas) "Blancas" else "Negras", if (juega) "su turno" else "")
        blancas == p.jugadorBlancas -> Triple("🙂", "Tú", if (blancas) "Blancas" else "Negras")
        else -> Triple("🤖", "Compu", "Nivel ${NIVELES[p.nivel].lowercase()} · ${if (blancas) "blancas" else "negras"}")
    }
    // Piezas que este bando le ha comido al otro
    val faltan = remember(pos) { comidas(pos.t, !blancas) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(34.dp)
                .then(if (juega) Modifier.border(3.dp, Col.Oro, CircleShape) else Modifier)
                .shadow(4.dp, CircleShape)
                .background(Color(0xFF5A361F), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(emoji, fontSize = 17.sp, color = Col.Crema) }
        Column {
            Text(nombre, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (juega) Col.Oro else Col.Crema)
            if (detalle.isNotEmpty()) Text(detalle, fontSize = 11.sp, color = Col.TextoTenue)
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
            faltan.forEach { PiezaSuelta(it, !blancas, 20.dp) }
        }
    }
}

/** Tipos de pieza que le faltan al bando [blancas] (comparado con el inicio), de mayor a menor valor. */
internal fun comidas(t: IntArray, blancas: Boolean): List<Int> {
    val inicio = intArrayOf(0, 8, 2, 2, 2, 1, 1)
    val hay = IntArray(7)
    for (pz in t) if (pz != 0 && (pz > 0) == blancas) hay[abs(pz)]++
    // Si un peón coronó, la pieza extra no cuenta como "comida"
    val res = ArrayList<Int>()
    for (tipo in listOf(DAMA, TORRE, ALFIL, CABALLO, PEON)) repeat(maxOf(0, inicio[tipo] - hay[tipo])) { res.add(tipo) }
    return res
}

@Composable
internal fun Herramienta(icono: String, texto: String, modifier: Modifier, habilitado: Boolean = true, onClick: () -> Unit) {
    Boton3D(onClick, modifier.heightIn(min = 60.dp), habilitado = habilitado, rellenoInterno = PaddingValues(vertical = 6.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icono, fontSize = 19.sp, color = Color.White)
            Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        }
    }
}
