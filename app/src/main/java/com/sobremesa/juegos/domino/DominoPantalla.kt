package com.sobremesa.juegos.domino

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.sobremesa.juegos.cerca.CantoAzul
import com.sobremesa.juegos.cerca.RellenoAzul
import com.sobremesa.juegos.ui.Barra
import com.sobremesa.juegos.ui.Boton3D
import com.sobremesa.juegos.ui.BotonPrincipal
import com.sobremesa.juegos.ui.BotonRedondo
import com.sobremesa.juegos.ui.BotonSecundario
import com.sobremesa.juegos.ui.Col
import com.sobremesa.juegos.ui.Letrero
import com.sobremesa.juegos.ui.Selector
import com.sobremesa.juegos.ui.SombraTexto
import com.sobremesa.juegos.ui.TELAS
import com.sobremesa.juegos.ui.TextoBoton
import com.sobremesa.juegos.ui.fieltro
import com.sobremesa.juegos.ui.fondoMadera
import com.sobremesa.juegos.ui.marca
import com.sobremesa.juegos.ui.BotonAprender
import kotlinx.coroutines.delay

private val NIVELES = listOf("Fácil", "Medio", "Difícil")

// ------------------------------- PARTIDA -------------------------------

/** Partida en curso: aplica jugadas, lleva la bitácora y avisa para guardar. */
class JuegoDomino(
    inicial: EstadoDomino,
    private val guardar: (EstadoDomino?) -> Unit,
    /** Avisa cuando termina la partida: equipo ganador (-1 = empate). */
    private val alTerminarPartida: (Int) -> Unit,
) {
    var estado by mutableStateOf(inicial)
        private set
    /** Lo que ha jugado cada quien en esta mano. */
    val bitacora = mutableStateListOf<String>()

    fun nombre(j: Int): String = if (estado.modo == Modo.UNO) listOf("Tú", "Compu")[j]
    else listOf("Tú", "Rival 1", "Tu compa", "Rival 2")[j]

    fun hacer(a: Accion): Boolean {
        val antes = estado
        val nuevo = ReglasDomino.aplicar(antes, a) ?: return false
        val quien = nombre(antes.turno)
        bitacora += when (a) {
            is Accion.Jugar -> "$quien: ${a.f.a}|${a.f.b}"
            Accion.Robar -> "$quien robó"
            Accion.Pasar -> "$quien pasó"
        }
        estado = nuevo
        val fin = nuevo.ganadorPartida
        if (antes.resultado == null && fin != null) alTerminarPartida(fin)
        guardar(if (fin != null) null else nuevo)
        return true
    }

    fun siguienteMano() {
        estado = ReglasDomino.siguienteMano(estado)
        bitacora.clear()
        guardar(estado)
    }

    fun nuevaPartida(modo: Modo, nivel: Int, meta: Int) {
        estado = ReglasDomino.nuevaPartida(modo, nivel, meta)
        bitacora.clear()
        guardar(estado)
    }
}

// ------------------------------- PREPARAR -------------------------------

@Composable
fun PrepararDomino(prefs: Preferencias, alAtras: () -> Unit, alCerca: () -> Unit, alAprender: () -> Unit, alJugar: (nueva: Boolean) -> Unit) {
    var verReglas by remember { mutableStateOf(false) }
    val flota by rememberInfiniteTransition(label = "flota").animateFloat(
        0f, -6f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "y",
    )
    Column(Modifier.fillMaxSize()) {
        Barra("Dominó", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
        Box(
            Modifier
                .padding(horizontal = 14.dp)
                .fillMaxWidth()
                .height(140.dp)
                .shadow(14.dp, RoundedCornerShape(20.dp))
                .fieltro(TELAS[prefs.tela], RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            FichaVista(6, 6, 30.dp, true, Modifier.graphicsLayer { translationY = flota * density; rotationZ = 12f + flota })
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(
                "Une fichas con el mismo número en las puntas. Gana la mano quien se quede sin fichas " +
                    "y se lleva los puntos que les quedaron a los rivales.",
                fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 20.sp,
            )
            val est = prefs.estadisticas("domino")
            if (est.jugadas > 0) {
                Text(
                    "🏆 Ganadas ${est.ganadas} · Perdidas ${est.perdidas} · ${est.porcentaje} %",
                    Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Col.Oro, fontWeight = FontWeight.SemiBold,
                )
            }
            Etiqueta("Cómo jugar")
            Selector(listOf("1 contra 1", "En parejas"), prefs.dominoModo) { prefs.cambiarDominoModo(it) }
            Text(
                if (prefs.dominoModo == 0) "🤖 Juegas contra la computadora. Si no tienes ficha, robas del montón."
                else "🤝 Tú y tu compa (enfrente) contra 2 computadoras. No se roba: si no tienes ficha, pasas. Los puntos son por pareja.",
                Modifier.padding(top = 8.dp).fillMaxWidth().background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(10.dp)).padding(10.dp),
                fontSize = 13.sp, color = Col.TextoTenue, lineHeight = 18.sp,
            )
            Etiqueta("Nivel de la computadora")
            Selector(NIVELES, prefs.dominoNivel) { prefs.cambiarDominoNivel(it) }
            Etiqueta("Meta")
            Selector(listOf("Una mano", "A 100 puntos"), if (prefs.dominoMeta == 0) 0 else 1) {
                prefs.cambiarDominoMeta(if (it == 0) 0 else 100)
            }
            Spacer(Modifier.height(22.dp))
            if (prefs.partidaDomino != null) {
                BotonPrincipal("Seguir partida") { alJugar(false) }
                Spacer(Modifier.height(10.dp))
                BotonSecundario("Partida nueva") { alJugar(true) }
            } else {
                BotonPrincipal("Jugar") { alJugar(true) }
            }
            Boton3D(
                onClick = alCerca, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), relleno = RellenoAzul, canto = CantoAzul,
            ) { TextoBoton("📶 Jugar con gente cerca", 14) }
            BotonAprender(alAprender)
            Text(
                if (verReglas) "📖 Ocultar reglas" else "📖 Cómo se juega",
                Modifier.fillMaxWidth().clickable { verReglas = !verReglas }.padding(12.dp),
                textAlign = TextAlign.Center, color = Col.TextoSuave, fontSize = 14.sp,
            )
            if (verReglas) {
                Text(
                    "• Cada quien recibe 7 fichas. La primera mano la abre quien tenga la mula más alta.\n" +
                        "• En tu turno pon una ficha que tenga el número de alguna punta. " +
                        "Si cabe en las dos, toca el lugar dorado donde la quieras.\n" +
                        "• Si no tienes: en 1 contra 1 robas del montón; en parejas pasas.\n" +
                        "• Gana la mano quien se quede sin fichas (¡dominó!) y suma los puntos de los rivales.\n" +
                        "• Si nadie puede jugar (tranque), gana quien tenga menos puntos.\n" +
                        "• La partida la gana quien llegue primero a 100. Se guarda sola.",
                    fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 21.sp,
                )
            }
        }
    }
}

@Composable
private fun Etiqueta(texto: String) {
    Text(texto, Modifier.padding(top = 16.dp, bottom = 8.dp), fontSize = 13.sp, color = Col.TextoTenue, fontWeight = FontWeight.SemiBold)
}

// ------------------------------- JUEGO -------------------------------

@Composable
fun DominoPantalla(
    prefs: Preferencias,
    alSalir: () -> Unit,
    /** Partida armada para el tutorial (no se guarda); null = partida normal. */
    practica: JuegoDomino? = null,
    /** En el tutorial la compu solo juega cuando el paso lo pide. */
    compuPuede: Boolean = true,
    /** Lo que va encima de la mesa (la capa del tutorial). */
    encima: @Composable () -> Unit = {},
) {
    val juego = remember {
        practica ?: JuegoDomino(
            prefs.partidaDomino ?: ReglasDomino.nuevaPartida(prefs.modoDomino(), prefs.dominoNivel, prefs.dominoMeta),
            guardar = prefs::guardarDomino,
            alTerminarPartida = { g ->
                if (g == 0) prefs.registrarGanada("domino", 0, 0) else if (g == 1) prefs.registrarPerdida("domino")
            },
        )
    }
    val e = juego.estado
    var pausado by remember { mutableStateOf(false) }
    var verJugadas by remember { mutableStateOf(false) }
    var confirmarNueva by remember { mutableStateOf(false) }
    var elegida by remember { mutableStateOf<Ficha?>(null) }
    var ladosPista by remember { mutableStateOf<List<Lado>?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    val vibrador = LocalHapticFeedback.current
    val miTurno = e.turno == 0 && e.resultado == null

    fun hacer(a: Accion) {
        if (juego.hacer(a)) {
            elegida = null
            ladosPista = null
            if (prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // Tocar una ficha de tu atril
    fun tocarFicha(f: Ficha) {
        // Siempre la partida de este momento, no la del dibujo anterior
        val e = juego.estado
        if (e.turno != 0 || e.resultado != null) return
        val lados = ReglasDomino.lados(e, f)
        when {
            lados.isEmpty() -> aviso = "Esa ficha no cabe en ninguna punta"
            lados.size == 1 -> hacer(Accion.Jugar(f, lados[0]))
            elegida == f -> { elegida = null; ladosPista = null }
            else -> { elegida = f; ladosPista = null }
        }
    }

    BackHandler { if (practica != null) alSalir() else pausado = !pausado }
    val ciclo by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val activa = ciclo.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(activa) { if (!activa && practica == null) pausado = true }

    // Turno de la computadora
    LaunchedEffect(e, pausado, activa, compuPuede) {
        if (pausado || !activa || !compuPuede || e.resultado != null || e.turno == 0) return@LaunchedEffect
        delay(if (e.avisos[e.turno].startsWith("Robó")) 450 else 900)
        juego.hacer(ReglasDomino.decidir(e))
    }
    LaunchedEffect(aviso) { if (aviso != null) { delay(2500); aviso = null } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra(
                if (e.modo == Modo.UNO) "Dominó" else "Dominó en parejas",
                izquierda = { BotonRedondo("⏸", "Pausa") { if (practica != null) alSalir() else pausado = true } },
            )
            Marcador(e)

            // Rival (1 contra 1) o compa (parejas) arriba
            if (e.modo == Modo.UNO) Box(Modifier.marca("compu")) { Jugador(juego, 1, "🤖", "Compu · ${NIVELES[e.nivel]}", DorsoRival) }
            else Jugador(juego, 2, "🧑", "Tu compa", DorsoCompa)

            // Mesa de fieltro
            val forma = RoundedCornerShape(16.dp)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .marca("mesa")
                    .shadow(12.dp, RoundedCornerShape(20.dp))
                    .background(Col.MaderaClara, RoundedCornerShape(20.dp))
                    .padding(6.dp)
                    .fieltro(TELAS[prefs.tela], forma)
            ) {
                val lados = when {
                    elegida != null -> ladosPista ?: ReglasDomino.lados(e, elegida!!)
                    else -> emptyList()
                }
                CadenaVista(
                    cadena = e.cadena,
                    elegir = if (miTurno) lados else emptyList(),
                    alElegir = { lado -> elegida?.let { hacer(Accion.Jugar(it, lado)) } },
                    modifier = Modifier.padding(horizontal = if (e.modo == Modo.PAREJAS) 46.dp else 6.dp, vertical = 6.dp),
                )
                if (e.modo == Modo.PAREJAS) {
                    Lateral(juego, 3, Modifier.align(Alignment.CenterStart))
                    Lateral(juego, 1, Modifier.align(Alignment.CenterEnd))
                } else if (e.monton.isNotEmpty()) {
                    Column(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            repeat(minOf(3, e.monton.size)) { k ->
                                DorsoFicha(13.dp, false, DorsoRival, Modifier.offset(y = (-3 * k).dp))
                            }
                        }
                        Text("Montón: ${e.monton.size}", fontSize = 11.sp, color = Col.Crema)
                    }
                }
            }

            // Línea de estado
            Text(
                aviso ?: estadoTexto(juego, elegida != null),
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                fontSize = 14.sp, fontWeight = if (miTurno) FontWeight.Bold else FontWeight.Normal,
                color = if (miTurno || aviso != null) Col.Oro else Col.TextoSuave,
            )

            // Tus fichas en el atril
            Atril(e, elegida, miTurno, ::tocarFicha)

            // Herramientas
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (e.modo == Modo.UNO && e.monton.isNotEmpty()) {
                    Herramienta("🀰", "Robar", Modifier.weight(1f).marca("robar"), miTurno && ReglasDomino.puedeRobar(e)) { hacer(Accion.Robar) }
                } else {
                    Herramienta("⏭", "Pasar", Modifier.weight(1f), miTurno && ReglasDomino.puedePasar(e)) { hacer(Accion.Pasar) }
                }
                if (prefs.pistas && practica == null) {
                    Herramienta("💡", "Pista", Modifier.weight(1f), miTurno) {
                        when (val p = ReglasDomino.pista(e)) {
                            is Accion.Jugar -> { elegida = p.f; ladosPista = listOf(p.lado) }
                            Accion.Robar -> aviso = "No tienes ficha que quepa: roba del montón"
                            Accion.Pasar -> aviso = "No tienes ficha que quepa: pasa"
                        }
                    }
                }
                Herramienta("📜", "Jugadas", Modifier.weight(1f)) { verJugadas = true }
            }
        }

        encima()

        // Ventanas encima
        val fin = e.ganadorPartida
        val r = e.resultado
        when {
            fin != null -> FinPartida(juego, fin, alSalir) { juego.nuevaPartida(e.modo, e.nivel, e.meta) }
            r != null -> FinMano(juego, r) { juego.siguienteMano() }
            confirmarNueva -> Letrero(onFuera = { confirmarNueva = false }) {
                Text("¿Empezar otra partida?", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Esta cuenta como perdida.", fontSize = 14.sp, color = Col.TextoSuave)
                Spacer(Modifier.height(4.dp))
                BotonPrincipal("Sí, otra") {
                    confirmarNueva = false
                    prefs.abandonarDomino()
                    juego.nuevaPartida(e.modo, e.nivel, e.meta)
                }
                BotonSecundario("No, seguir") { confirmarNueva = false }
            }
            verJugadas -> Letrero(onFuera = { verJugadas = false }) {
                Text("Jugadas de esta mano", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                val ultimas = juego.bitacora.takeLast(14)
                if (ultimas.isEmpty()) Text("Todavía nadie juega.", fontSize = 14.sp, color = Col.TextoSuave)
                ultimas.forEach { Text(it, fontSize = 14.sp, color = Col.TextoSuave) }
                Spacer(Modifier.height(4.dp))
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

/** Texto de abajo de la mesa según de quién es el turno. */
private fun estadoTexto(juego: JuegoDomino, eligiendo: Boolean): String {
    val e = juego.estado
    if (e.resultado != null) return "Fin de la mano"
    if (e.turno != 0) return "Turno de ${juego.nombre(e.turno).lowercase().replaceFirstChar { it.uppercase() }}…"
    return when {
        e.cadena.isEmpty() && e.salida != null -> "Tú sales: pon la mula ${e.salida.a}|${e.salida.b}"
        eligiendo -> "Toca el lugar dorado donde la quieres"
        ReglasDomino.puedeRobar(e) -> "No tienes ficha que quepa: roba"
        ReglasDomino.puedePasar(e) -> "No tienes ficha que quepa: pasa"
        else -> "Tu turno: toca una ficha"
    }
}

/** Puntos de cada equipo con barra hacia la meta. */
@Composable
private fun Marcador(e: EstadoDomino) {
    val nombres = if (e.modo == Modo.UNO) listOf("🙂 Tú", "🤖 Compu") else listOf("🙂🧑 Nosotros", "🤖🤖 Ellos")
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        nombres.forEachIndexed { t, n ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.25f)).padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(n, Modifier.weight(1f), fontSize = 12.sp, color = Col.Crema)
                    Text("${e.puntos[t]}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Col.Oro)
                }
                if (e.meta > 0) {
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f))) {
                        Box(Modifier.fillMaxWidth((e.puntos[t].toFloat() / e.meta).coerceIn(0f, 1f)).height(6.dp).background(Col.Oro))
                    }
                }
            }
        }
    }
}

/** Avatar redondo; brilla si es su turno. */
@Composable
internal fun Avatar(emoji: String, juega: Boolean, tam: Dp = 32.dp) {
    Box(
        Modifier
            .size(tam)
            .then(if (juega) Modifier.border(3.dp, Col.Oro, CircleShape) else Modifier)
            .shadow(4.dp, CircleShape)
            .background(Color(0xFF5A361F), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = (tam.value * 0.5f).sp) }
}

/** Globo con lo último que hizo (o "Pensando…"). */
@Composable
private fun Globo(juego: JuegoDomino, j: Int) {
    val e = juego.estado
    val texto = if (e.turno == j && e.resultado == null) "Pensando…" else e.avisos[j]
    if (texto.isNotEmpty()) {
        Text(
            texto, Modifier.background(Col.Crema, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
            fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Col.TextoOscuro,
        )
    }
}

/** Jugador de arriba: compu (1 contra 1) o compa (parejas). */
@Composable
private fun Jugador(juego: JuegoDomino, j: Int, emoji: String, nombre: String, dorso: List<Color>) {
    val e = juego.estado
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avatar(emoji, e.turno == j && e.resultado == null)
        Column(Modifier.weight(1f)) {
            Text(nombre, fontSize = 13.sp, color = Col.Crema)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 2.dp)) {
                repeat(minOf(e.manos[j].size, 14)) { DorsoFicha(7.dp, true, dorso) }
            }
        }
        Globo(juego, j)
        Text("${e.manos[j].size} fichas", fontSize = 12.sp, color = Col.TextoTenue)
    }
}

/** Rival a un lado de la mesa (parejas). */
@Composable
private fun Lateral(juego: JuegoDomino, j: Int, modifier: Modifier) {
    val e = juego.estado
    Column(modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Avatar("🤖", e.turno == j && e.resultado == null, 30.dp)
        Globo(juego, j)
        repeat(minOf(e.manos[j].size, 7)) { DorsoFicha(9.dp, false, DorsoRival) }
        Text("${e.manos[j].size}", fontSize = 11.sp, color = Col.Crema)
    }
}

/** Atril de madera con tus fichas de pie. */
@Composable
internal fun Atril(e: EstadoDomino, elegida: Ficha?, miTurno: Boolean, alTocar: (Ficha) -> Unit) {
    val tocar by androidx.compose.runtime.rememberUpdatedState(alTocar)
    val forma = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .shadow(10.dp, forma)
            .clip(forma)
            .fondoMadera()
            .padding(top = 16.dp, bottom = 10.dp, start = 6.dp, end = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            e.manos[0].forEach { f ->
                val cabe = miTurno && ReglasDomino.lados(e, f).isNotEmpty()
                val sube by animateDpAsState(if (f == elegida) (-12).dp else 0.dp, tween(150), label = "sube")
                FichaVista(
                    f.a, f.b, 24.dp, true,
                    Modifier
                        .offset(y = sube)
                        .marca("ficha${f.a}${f.b}")
                        .alpha(if (!miTurno || cabe) 1f else 0.5f)
                        .clickable(null, null) { tocar(f) },
                    borde = if (f == elegida) Col.Oro else if (cabe) Col.Oro.copy(alpha = 0.45f) else null,
                )
            }
        }
    }
}

/** Botón de herramienta con ícono arriba y texto abajo. */
@Composable
internal fun Herramienta(icono: String, texto: String, modifier: Modifier, habilitado: Boolean = true, onClick: () -> Unit) {
    Boton3D(onClick, modifier.heightIn(min = 60.dp), habilitado = habilitado, rellenoInterno = PaddingValues(vertical = 6.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icono, fontSize = 19.sp, color = Color.White)
            Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

/** Ventana de fin de mano. */
@Composable
private fun FinMano(juego: JuegoDomino, r: ResultadoMano, alSeguir: () -> Unit) {
    val e = juego.estado
    val nosotros = r.ganador == 0
    Letrero {
        Text(
            when {
                r.tranque && r.ganador < 0 -> "¡Tranque! Empate"
                r.tranque -> "¡Tranque!"
                r.cerro == 0 -> "¡Dominó! 🎉"
                else -> "Dominó de ${juego.nombre(r.cerro).lowercase()}"
            },
            fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Text(
            when {
                r.ganador < 0 -> "Nadie puede jugar y quedaron con los mismos puntos. Nadie suma."
                r.tranque -> "Nadie puede jugar. Gana quien tenga menos puntos: ${if (nosotros) "¡ustedes!" else "ellos."}"
                nosotros -> "Te llevas los puntos que les quedaron a los rivales:"
                else -> "Se llevan los puntos que les quedaron a ustedes:"
            },
            fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
        )
        // Fichas que quedaron en las manos del equipo que perdió la mano
        if (r.ganador >= 0) {
            val restantes = (0 until e.jugadores).filter { e.equipo(it) != r.ganador }.flatMap { e.manos[it] }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) { restantes.forEach { FichaVista(it.a, it.b, 11.dp, false) } }
            Text("+ ${r.puntos} puntos", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Col.Oro)
        }
        val nombres = if (e.modo == Modo.UNO) listOf("🙂 Tú", "🤖 Compu") else listOf("Nosotros", "Ellos")
        nombres.forEachIndexed { t, n ->
            Row(Modifier.fillMaxWidth()) {
                Text(n, Modifier.weight(1f), fontSize = 15.sp)
                Text("${e.puntos[t]}${if (e.meta > 0) " / ${e.meta}" else ""}", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
        // La partida sigue: cuántos puntos les faltan a ustedes para ganar
        if (e.meta > 0) {
            val faltan = (e.meta - e.puntos[0]).coerceAtLeast(0)
            Text(
                "Partida a ${e.meta} · ${if (e.modo == Modo.UNO) "te faltan" else "les faltan"} $faltan para ganar",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Col.Oro, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(4.dp))
        BotonPrincipal("Siguiente mano", alSeguir)
    }
}

/** Ventana de fin de partida. */
@Composable
private fun FinPartida(juego: JuegoDomino, ganador: Int, alSalir: () -> Unit, alOtra: () -> Unit) {
    val e = juego.estado
    Letrero {
        Text(if (ganador == 0) "🏆" else if (ganador < 0) "🤝" else "😕", fontSize = 48.sp)
        Text(
            when {
                ganador < 0 -> "¡Empate!"
                ganador == 0 && e.modo == Modo.PAREJAS -> "¡Ganaron la partida!"
                ganador == 0 -> "¡Ganaste la partida!"
                else -> "Esta vez ganó la compu"
            },
            fontSize = 23.sp, fontWeight = FontWeight.Bold, style = SombraTexto,
        )
        val nombres = if (e.modo == Modo.UNO) listOf("🙂 Tú", "🤖 Compu") else listOf("Nosotros", "Ellos")
        nombres.forEachIndexed { t, n ->
            Row(Modifier.fillMaxWidth()) {
                Text(n, Modifier.weight(1f), fontSize = 15.sp)
                Text("${e.puntos[t]}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (t == ganador) Col.Oro else Col.Crema)
            }
        }
        Text("Manos: ${e.numMano} (ganaste ${e.manosGanadas[0]})", fontSize = 14.sp, color = Col.TextoSuave)
        Spacer(Modifier.height(4.dp))
        BotonPrincipal("Otra partida", alOtra)
        BotonSecundario("Salir al inicio", alSalir)
    }
}
