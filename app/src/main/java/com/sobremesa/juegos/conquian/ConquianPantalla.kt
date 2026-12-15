package com.sobremesa.juegos.conquian

import androidx.activity.compose.BackHandler
import com.sobremesa.juegos.ui.BotonAprender
import com.sobremesa.juegos.ui.marca
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.key
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.sobremesa.juegos.Sonidos
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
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
import com.sobremesa.juegos.rememberSonidos
import com.sobremesa.juegos.ui.Barra
import com.sobremesa.juegos.ui.Boton3D
import com.sobremesa.juegos.ui.BotonPrincipal
import com.sobremesa.juegos.ui.BotonRedondo
import com.sobremesa.juegos.ui.BotonSecundario
import com.sobremesa.juegos.ui.Col
import com.sobremesa.juegos.ui.Letrero
import com.sobremesa.juegos.ui.Palanca
import com.sobremesa.juegos.ui.RellenoCrema
import com.sobremesa.juegos.ui.RellenoMadera
import com.sobremesa.juegos.ui.Selector
import com.sobremesa.juegos.ui.TELAS
import com.sobremesa.juegos.ui.TextoBoton
import com.sobremesa.juegos.ui.fieltro
import com.sobremesa.juegos.ui.fondoMadera
import kotlinx.coroutines.delay
import com.sobremesa.juegos.conquian.FaseConquian as F

private val NOMBRES = listOf("Tú", "Compu 1", "Compu 2", "Compu 3")

// ------------------------------- PARTIDA -------------------------------

/** Partida en curso: aplica los pasos, guarda, suena y avisa una vez cuando termina. */
class JuegoConquian(
    inicial: EstadoConquian,
    private val guardar: (EstadoConquian?) -> Unit,
    /** Ganador de la partida: 0 tú, otro número la compu, -1 nadie. */
    private val alTerminar: (Int) -> Unit,
) {
    var estado by mutableStateOf(inicial)
        private set
    /** Qué sonar cuando una carta se mueve. */
    var alSonar: (String) -> Unit = {}
    /** Sube cada vez que se reparte, para animar el reparto. */
    var repartos by mutableIntStateOf(0)
        private set

    fun poner(nuevo: EstadoConquian?): Boolean {
        nuevo ?: return false
        val antes = estado
        estado = nuevo
        val abajo = { e: EstadoConquian -> e.bajadas.sumOf { j -> j.sumOf { it.size } } }
        if ((nuevo.abierta != null && nuevo.abierta != antes.abierta) || abajo(nuevo) > abajo(antes)) alSonar("carta")
        if (!antes.terminada && nuevo.terminada) alTerminar(nuevo.ganador)
        guardar(if (nuevo.terminada) null else nuevo)
        return true
    }

    private fun repartir(e: EstadoConquian) = poner(e).also { repartos++ }
    fun siguienteMano() = repartir(ReglasConquian.siguienteMano(estado))
    fun nuevaPartida(op: OpcionesConquian = estado.op) = repartir(ReglasConquian.nuevaPartida(op))
}

// ------------------------------- PREPARAR -------------------------------

private val REGLAS = listOf(
    "Cada quien recibe 8 cartas. Ganas cuando tienes 9 cartas abajo: tus 8 y una más de la mesa.",
    "Un juego son 3 o 4 del mismo número, o 3 o más seguidas del mismo palo. Después del 7 sigue la sota.",
    "Al que le toca saca una carta del mazo y solo él la ve. Si le sirve, la baja con cartas de su mano y tira una.",
    "Si no le sirve, se va a la basura y cualquiera la puede reclamar. Si la piden varios, gana el más cercano a la derecha.",
    "Quien la reclama la juega, o se la clava a alguien a quien le entra en lo que tiene abajo. Al que se la clavan paga con una carta de su mano, y esa también se puede reclamar.",
    "La carta de la mesa nunca se va a la mano.",
    "Con reloj: 10 segundos para sacar, para decidir y para reclamar. Si se acaba, la carta se va a la basura.",
    "La basura (4 jugadores): el cuarto espera sin cartas. Cuando se juntan 8 en la basura, esas son su mano y entra a jugar.",
    "Si se acaba el mazo, la mano no cuenta.",
)

@Composable
private fun ListaReglas() {
    REGLAS.forEach { Text("• $it", fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 20.sp) }
}

@Composable
fun PrepararConquian(prefs: Preferencias, alAtras: () -> Unit, alCerca: () -> Unit, alAprender: () -> Unit, alJugar: (nueva: Boolean) -> Unit) {
    var verReglas by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Barra("Conquián", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
        Box(
            Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(140.dp)
                .shadow(14.dp, RoundedCornerShape(20.dp)).fieltro(TELAS[prefs.tela], RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                listOf(0, 17, 28, 39).forEachIndexed { i, c ->
                    CartaEspanola(c, 60.dp, Modifier.offset(y = (if (i == 0 || i == 3) 6 else 0).dp).rotate((i - 1.5f) * 9))
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(
                "Con la baraja española. Cada quien recibe 8 cartas. Gana quien primero baje 9 cartas en juegos de 3 o más.",
                fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 20.sp,
            )
            val est = prefs.estadisticas("conquian")
            if (est.jugadas > 0) Text(
                "🏆 Ganadas ${est.ganadas} · Perdidas ${est.perdidas} · ${est.porcentaje} %",
                Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Col.Oro, fontWeight = FontWeight.SemiBold,
            )
            Etiqueta("¿Cuántos juegan?")
            Selector(listOf("2", "3", "4 · La basura"), prefs.conquianJugadores - 2) { prefs.cambiarConquianJugadores(it + 2) }
            Nota(
                when (prefs.conquianJugadores) {
                    2 -> "Tú contra la compu. Es como más se juega."
                    3 -> "Cada quien para sí: uno a tu derecha y otro a tu izquierda."
                    else -> "Tres empiezan y el cuarto espera sin cartas. Cuando se juntan 8 en la basura, esas son suyas y entra a jugar. En cada mano le toca esperar a otro."
                },
            )
            Etiqueta("Meta")
            Selector(listOf("Una mano", "Ganar 3 manos"), if (prefs.conquianMeta == 1) 0 else 1) { prefs.cambiarConquianMeta(if (it == 0) 1 else 3) }
            Etiqueta("Reglas de la casa")
            Interruptor("Cambio al empezar", "Todos pasan una carta que no quieran al de su derecha", prefs.conquianCambio, prefs::cambiarConquianCambio)
            Interruptor("Con reloj", "10 segundos para sacar del mazo, decidir y reclamar", prefs.conquianReloj, prefs::cambiarConquianReloj)
            Interruptor("Sonidos", "Barajeo al repartir y golpe de carta", prefs.sonidos, prefs::cambiarSonidos)
            Spacer(Modifier.height(20.dp))
            if (prefs.partidaConquian != null) {
                BotonPrincipal("Seguir partida") { alJugar(false) }
                Spacer(Modifier.height(10.dp))
                BotonSecundario("Partida nueva") { alJugar(true) }
            } else BotonPrincipal("Jugar") { alJugar(true) }
            Boton3D(
                onClick = alCerca, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), relleno = RellenoAzul, canto = CantoAzul,
            ) { TextoBoton("📶 Jugar con gente cerca", 14) }
            BotonAprender(alAprender)
            Text(
                if (verReglas) "📖 Ocultar reglas" else "📖 Cómo se juega",
                Modifier.fillMaxWidth().clickable { verReglas = !verReglas }.padding(12.dp),
                textAlign = TextAlign.Center, color = Col.TextoSuave, fontSize = 14.sp,
            )
            if (verReglas) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { ListaReglas() }
        }
    }
}

@Composable
private fun Etiqueta(texto: String) {
    Text(texto, Modifier.padding(top = 16.dp, bottom = 8.dp), fontSize = 13.sp, color = Col.TextoTenue, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Nota(texto: String) {
    Text(
        texto, Modifier.padding(top = 8.dp).fillMaxWidth().background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(10.dp)).padding(10.dp),
        fontSize = 13.sp, color = Col.TextoTenue, lineHeight = 18.sp,
    )
}

@Composable
internal fun Interruptor(titulo: String, detalle: String, activo: Boolean, cambiar: (Boolean) -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).fillMaxWidth().background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .clickable { cambiar(!activo) }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(detalle, fontSize = 12.sp, color = Col.TextoTenue, lineHeight = 16.sp)
        }
        Palanca(activo, cambiar)
    }
}

// ------------------------------- JUEGO -------------------------------

/** Dónde se sienta cada rival: el 1 a tu derecha y se sigue alrededor de la mesa. */
private enum class Lugar { ARRIBA, IZQUIERDA, DERECHA }

private fun lugares(n: Int): Map<Lugar, Int> = when (n) {
    2 -> mapOf(Lugar.ARRIBA to 1)
    3 -> mapOf(Lugar.DERECHA to 1, Lugar.IZQUIERDA to 2)
    else -> mapOf(Lugar.DERECHA to 1, Lugar.ARRIBA to 2, Lugar.IZQUIERDA to 3)
}

/** Fases en las que corre el reloj de 10 segundos (solo para ti). */
private val CON_RELOJ = setOf(F.CAMBIO, F.SACAR, F.MIRAR, F.RECLAMO, F.DECIDIR)

/** Segundos para el cambio al empezar: da tiempo de acomodar las cartas. */
private const val SEGUNDOS_CAMBIO = 30

/** La mano acaba de repartirse y nadie ha jugado. */
internal fun fresca(e: EstadoConquian) = e.tiradas.isEmpty() && e.bajadas.all { it.isEmpty() } && e.abierta == null &&
    e.mazo.size == 40 - ReglasConquian.EN_MANO * e.manos.count { it.isNotEmpty() }

/** Nombres y caras de cada lugar (0 eres tú), para toda la mesa. */
internal val LocalNombres = staticCompositionLocalOf { NOMBRES }
internal val LocalCaras = staticCompositionLocalOf { listOf("🙂", "🤖", "🤖", "🤖") }

/** Lo que tarda en repartirse una mano en la pantalla (para que la compu y el reloj esperen). */
fun duracionReparto(e: EstadoConquian, conSonido: Boolean): Long =
    (if (conSonido) Sonidos.BARAJEO_MS + 150 else 400L) + 230L * ReglasConquian.EN_MANO * e.manos.count { it.isNotEmpty() } + 300

/** La jugada que se hace sola cuando se acaba tu tiempo. */
internal fun jugadaTarde(e: EstadoConquian): Jugada? = when (e.fase) {
    F.CAMBIO -> e.manos[0].randomOrNull()?.let { Jugada.Cambio(it) }
    F.SACAR -> Jugada.SacarTarde
    F.MIRAR -> Jugada.NoSirve
    F.RECLAMO -> Jugada.Reclamo(false)
    F.DECIDIR -> Jugada.Soltar
    else -> null
}

/**
 * Reparto carta por carta: primero el barajeo y luego un golpe por carta, cuando llega.
 * Devuelve cuántas cartas se ven de cada quien mientras se reparte (null cuando ya acabó).
 */
@Composable
internal fun rememberReparto(e: EstadoConquian, prefs: Preferencias, sonidos: Sonidos): List<Int>? {
    var vistas by remember { mutableStateOf<List<Int>?>(null) }
    val nueva = fresca(e)
    LaunchedEffect(e.numMano, nueva) {
        if (!nueva) { vistas = null; return@LaunchedEffect }
        try {
            vistas = List(e.jugadores) { 0 }
            if (prefs.sonidos) { sonidos.listos(); sonidos.barajear(); delay(Sonidos.BARAJEO_MS + 150) } else delay(400)
            val orden = (0 until ReglasConquian.EN_MANO).flatMap { listOf(e.turno) + e.vuelta(e.turno) }.filter { e.manos[it].isNotEmpty() }
            for (j in orden) {
                vistas = vistas?.mapIndexed { k, v -> if (k == j) v + 1 else v }
                if (prefs.sonidos) { if (j == 0) launch { delay(VUELO_MS); sonidos.carta() } else sonidos.carta() }
                delay(230)
            }
        } finally { vistas = null }
    }
    return vistas
}

/** Suena un golpe de carta cuando una carta se mueve. */
@Composable
internal fun SonarCartas(e: EstadoConquian, prefs: Preferencias, sonidos: Sonidos) {
    val antes = remember { arrayOf(e) }
    LaunchedEffect(e) {
        val a = antes[0]
        antes[0] = e
        val abajo = { x: EstadoConquian -> x.bajadas.sumOf { j -> j.sumOf { it.size } } }
        if (a !== e && prefs.sonidos && ((e.abierta != null && e.abierta != a.abierta) || abajo(e) > abajo(a))) sonidos.carta()
    }
}

@Composable
fun ConquianPantalla(
    prefs: Preferencias,
    alSalir: () -> Unit,
    /** Partida armada para el tutorial (no se guarda); null = partida normal. */
    practica: JuegoConquian? = null,
    /** Lo que va encima de la mesa (la capa del tutorial). */
    tutorial: @Composable () -> Unit = {},
) {
    val sonidos = rememberSonidos()
    val juego = remember {
        practica ?: JuegoConquian(
            prefs.partidaConquian ?: ReglasConquian.nuevaPartida(prefs.opcionesConquian()),
            guardar = prefs::guardarConquian,
            alTerminar = { g -> if (g == 0) prefs.registrarGanada("conquian", 0, 0) else if (g > 0) prefs.registrarPerdida("conquian") },
        )
    }
    val e = juego.estado
    var pausado by remember { mutableStateOf(false) }
    var confirmarNueva by remember { mutableStateOf(false) }
    val vistas = rememberReparto(e, prefs, sonidos)
    SonarCartas(e, prefs, sonidos)

    val ciclo by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val activa = ciclo.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(activa) { if (!activa && practica == null) pausado = true }

    // Turno de la compu. En el reclamo las compus contestan primero y luego esperan tu respuesta.
    val paso = remember(e) { ReglasConquian.avanzar(e, humano = 0) }
    LaunchedEffect(e, pausado, activa, vistas == null) {
        if (pausado || !activa || paso == null || vistas != null) return@LaunchedEffect
        delay(
            when {
                e.avisos.contains("¡Entro!") && e.fase == F.SACAR -> 1_800L
                e.fase == F.RECLAMO && 0 in e.pendientes -> 600L
                e.fase == F.RECLAMO || e.fase == F.MIRAR -> 1_300L
                else -> 950L
            },
        )
        juego.poner(paso)
    }

    fun hacer(a: Jugada): Boolean {
        val ahora = juego.estado
        return juego.poner(if (a is Jugada.Cambio) ReglasConquian.cambiar(ahora, a.carta) else ReglasConquian.aplicar(ahora, 0, a))
    }

    TableroConquian(
        e, prefs, vistas,
        titulo = if (e.jugadores == 4) "Conquián · La basura" else "Conquián con ${e.jugadores}",
        puedeJugar = !pausado && activa, relojManda = true,
        hacer = ::hacer,
        alMenu = { if (practica != null) alSalir() else pausado = true },
        alAtras = { if (practica != null) alSalir() else pausado = !pausado },
        fin = { FinMano(e) { if (e.terminada) BotonPrincipal("Otra partida") { juego.nuevaPartida() } else BotonPrincipal("Siguiente mano") { juego.siguienteMano() }; BotonSecundario("Salir al inicio", alSalir) } },
    ) {
        when {
            confirmarNueva -> Letrero(onFuera = { confirmarNueva = false }) {
                Text("¿Empezar otra partida?", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Esta cuenta como perdida.", fontSize = 14.sp, color = Col.TextoSuave)
                BotonPrincipal("Sí, otra") { confirmarNueva = false; prefs.abandonarConquian(); juego.nuevaPartida(prefs.opcionesConquian()) }
                BotonSecundario("No, seguir") { confirmarNueva = false }
            }
            pausado -> Letrero(onFuera = { pausado = false }) {
                Text("Pausa", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Tu partida se guarda sola.", fontSize = 14.sp, color = Col.TextoSuave)
                BotonPrincipal("Seguir jugando") { pausado = false }
                BotonSecundario(if (prefs.sonidos) "🔊 Sonidos: sí" else "🔇 Sonidos: no") { prefs.cambiarSonidos(!prefs.sonidos) }
                BotonSecundario("Partida nueva") { pausado = false; confirmarNueva = true }
                BotonSecundario("Salir al inicio", alSalir)
            }
            else -> tutorial()
        }
    }
}

/**
 * La mesa de Conquián vista desde tu lugar (el 0): sirve igual contra la compu y con gente cerca.
 * [puedeJugar]: false si la partida está en pausa, sin conexión o esperando a alguien.
 * [relojManda]: si al acabarse tu tiempo se juega sola la jugada (con gente cerca lo decide quien puso la mesa).
 * [yaCambie]: ya mandaste tu carta del cambio y esperas a los demás.
 */
@Composable
internal fun TableroConquian(
    e: EstadoConquian, prefs: Preferencias, vistas: List<Int>?,
    titulo: String, puedeJugar: Boolean, relojManda: Boolean,
    hacer: (Jugada) -> Boolean, alMenu: () -> Unit, alAtras: () -> Unit,
    fin: @Composable () -> Unit,
    yaCambie: Boolean = false,
    conexion: (@Composable () -> Unit)? = null,
    extra: Pair<String, () -> Unit>? = null,
    encima: @Composable () -> Unit = {},
) {
    val nombres = LocalNombres.current
    var elegidas by remember { mutableStateOf<List<Int>>(emptyList()) }
    var porPalo by remember { mutableStateOf(true) }
    var nota by remember { mutableStateOf<String?>(null) }
    var verReglas by remember { mutableStateOf(false) }
    var verFin by remember { mutableStateOf(false) }
    var verClavar by remember { mutableStateOf(false) }
    var quedan by remember { mutableIntStateOf(ReglasConquian.SEGUNDOS) }
    /** Tu mano en el orden que tú quieras. */
    var miOrden by remember { mutableStateOf<List<Int>>(emptyList()) }
    val vibrador = LocalHapticFeedback.current
    val repartiendo = vistas != null
    val yo = e.leToca == 0 && puedeJugar && !repartiendo && !(e.fase == F.CAMBIO && yaCambie)
    val actual by rememberUpdatedState(e)
    val hacerActual by rememberUpdatedState(hacer)

    BackHandler { if (verReglas) verReglas = false else if (verClavar) verClavar = false else alAtras() }
    LaunchedEffect(nota) { if (nota != null) { delay(2_500); nota = null } }
    LaunchedEffect(e.fase, e.turno, e.dueno, e.abierta) { elegidas = emptyList(); verClavar = false }
    LaunchedEffect(yo) { if (yo && prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.LongPress) }
    LaunchedEffect(e.fase) { verFin = false; if (e.fase == F.FIN) { delay(1_000); verFin = true } }

    // Tu reloj: 30 s para el cambio y 10 para lo demás. Si se acaba, la carta se va a la basura.
    val corre = e.op.reloj && yo && e.fase in CON_RELOJ
    LaunchedEffect(corre, e.fase, e.turno, e.dueno, e.abierta) {
        quedan = if (e.fase == F.CAMBIO) SEGUNDOS_CAMBIO else ReglasConquian.SEGUNDOS
        if (!corre) return@LaunchedEffect
        while (quedan > 0) { delay(1_000); quedan-- }
        if (relojManda && actual.leToca == 0) jugadaTarde(actual)?.let { hacerActual(it) }
    }

    fun jugar(a: Jugada, siNo: String? = null) {
        if (hacer(a)) { if (prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        else if (siNo != null) nota = siNo
    }

    fun tocar(c: Int) {
        // Siempre la partida de este momento, no la del dibujo anterior
        val ahora = actual
        if (!yo || c !in ahora.manos[0]) return
        elegidas = when (ahora.fase) {
            F.MIRAR, F.DECIDIR -> if (c in elegidas) elegidas - c else elegidas + c
            F.TIRAR, F.PAGAR, F.CAMBIO -> if (elegidas == listOf(c)) emptyList() else listOf(c)
            else -> elegidas
        }
    }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // En pantallas bajitas todo se achica un poco
            val bajita = maxHeight < 690.dp
            Column(Modifier.fillMaxSize()) {
                Barra(titulo, izquierda = { BotonRedondo("☰", "Menú", alMenu) })
                if (e.op.meta > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    e.victorias.forEachIndexed { j, v ->
                        Text(
                            "${nombres[j]} $v/${e.op.meta}", Modifier.weight(1f).background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(9.dp)).padding(4.dp),
                            fontSize = 12.sp, textAlign = TextAlign.Center, color = Col.Crema, maxLines = 1,
                        )
                    }
                }
                Mesa(e, vistas, prefs, bajita, Modifier.weight(1f).marca("mesa")) { if (yo) jugar(Jugada.Sacar) }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = if (bajita) 28.dp else 36.dp).padding(horizontal = 14.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        nota ?: when {
                            repartiendo -> "Repartiendo…"
                            e.fase == F.CAMBIO && yaCambie -> "Esperando a que los demás pasen su carta…"
                            else -> estado(e, nombres)
                        }, Modifier.weight(1f, fill = false),
                        textAlign = TextAlign.Center, fontSize = if (bajita) 13.sp else 14.sp,
                        fontWeight = if (yo || nota != null) FontWeight.Bold else FontWeight.Normal,
                        color = if (yo || nota != null) Col.Oro else Col.TextoSuave,
                    )
                    if (corre) Text(
                        "⏱ $quedan", Modifier.padding(start = 8.dp).background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 1.dp),
                        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (quedan <= 3) Color(0xFFFF8A65) else Col.Crema,
                    )
                    conexion?.let { Box(Modifier.padding(start = 8.dp)) { it() } }
                }
                val orden = miOrden.filter { it in e.manos[0] } + e.manos[0].filter { it !in miOrden }
                Box(Modifier.marca("mano")) { Mano(
                    if (vistas != null) orden.take(vistas[0]) else orden, e.espera == 0, elegidas, bajita, repartiendo,
                    alTocar = { tocar(it) },
                    alMover = { c, a -> miOrden = orden.toMutableList().apply { remove(c); add(a.coerceIn(0, size), c) } },
                ) }
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp).marca("acciones"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        repartiendo -> Accion("Repartiendo…", false) {}
                        e.fase == F.CAMBIO && yaCambie -> Accion("Esperando…", false) {}
                        yo && e.fase == F.CAMBIO -> Accion("Pasar esta carta", elegidas.size == 1) { jugar(Jugada.Cambio(elegidas[0])) }
                        yo && e.fase == F.SACAR -> Accion("Sacar del mazo") { jugar(Jugada.Sacar) }
                        yo && e.fase == F.MIRAR -> {
                            Accion("Bajar") { jugar(Jugada.Bajar(elegidas), "Esas cartas no forman juego con esta") }
                            Accion("No me sirve", principal = false) { jugar(Jugada.NoSirve) }
                        }
                        yo && e.fase == F.RECLAMO -> {
                            Accion("¡La quiero!") { jugar(Jugada.Reclamo(true)) }
                            Accion("No la quiero", principal = false) { jugar(Jugada.Reclamo(false)) }
                        }
                        yo && e.fase == F.DECIDIR -> {
                            Accion("Bajar") { jugar(Jugada.Bajar(elegidas), "Esas cartas no forman juego con esta") }
                            Accion("Clavar", principal = false) { verClavar = true }
                            Accion("Soltarla", principal = false) { jugar(Jugada.Soltar) }
                        }
                        yo && e.fase == F.TIRAR -> Accion("Tirar", elegidas.size == 1) { jugar(Jugada.Tirar(elegidas[0])) }
                        yo && e.fase == F.PAGAR -> Accion("Pagar con esta", elegidas.size == 1) { jugar(Jugada.Pagar(elegidas[0])) }
                        else -> {
                            Accion("Bajar", false) {}
                            Accion("Pasar", false, principal = false) {}
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = if (bajita) 8.dp else 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (extra != null) Chica(extra.first, onClick = extra.second)
                    Chica(if (porPalo) "🔃 Por palo" else "🔃 Por número") {
                        miOrden = e.manos[0].sortedWith(if (porPalo) compareBy { it } else compareBy({ it % 10 }, { it }))
                        porPalo = !porPalo
                    }
                    Chica("📖 Reglas") { verReglas = true }
                }
            }
        }

        // Ventanas encima
        when {
            verReglas -> Letrero(onFuera = { verReglas = false }) {
                Text("Cómo se juega", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { ListaReglas() }
                BotonPrincipal("Entendido") { verReglas = false }
            }
            verClavar && e.fase == F.DECIDIR && yo -> Letrero(onFuera = { verClavar = false }) {
                Text("¿A quién se la clavas?", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Se va directo a lo que tiene abajo y paga con una carta de su mano.", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
                val conJuegos = (1 until e.jugadores).filter { e.juega(it) && e.bajadas[it].isNotEmpty() }
                if (conJuegos.isEmpty()) Text("Nadie tiene nada abajo todavía.", fontSize = 14.sp, color = Col.TextoSuave)
                conJuegos.forEach { k ->
                    BotonSecundario(nombres[k]) { verClavar = false; jugar(Jugada.Clavar(k), "No le entra a ${nombres[k]}") }
                }
                BotonSecundario("Mejor no") { verClavar = false }
            }
            e.fase == F.FIN && verFin -> fin()
            else -> encima()
        }
    }
}

/** Qué está pasando, sin ayudas: solo dice qué toca hacer. */
private fun estado(e: EstadoConquian, nombres: List<String>): String {
    val a = e.abierta
    return when {
        e.fase == F.FIN -> "Fin de la mano"
        e.leToca == 0 -> when (e.fase) {
            F.CAMBIO -> "Acomoda tus cartas y escoge una para ${nombres[e.siguiente(0)]}"
            F.SACAR -> "Te toca sacar del mazo"
            F.MIRAR -> "¿Te sirve? Bájala o di que no"
            F.RECLAMO -> "Se fue a la basura: ¿la quieres?"
            F.DECIDIR -> "Es tuya: bájala o clávasela a alguien"
            F.TIRAR -> "Tira una carta de tu mano"
            F.PAGAR -> "Te la clavaron: paga con una carta de tu mano"
            else -> ""
        }
        e.espera == 0 -> "Esperas la basura: van ${e.tiradas.size} de 8"
        e.fase == F.CAMBIO -> "Todos pasan una carta…"
        e.fase == F.SACAR -> "${nombres[e.turno]} saca del mazo…"
        e.fase == F.MIRAR -> "${nombres[e.turno]} está viendo su carta…"
        e.fase == F.RECLAMO -> "¿Alguien la quiere?"
        e.fase == F.DECIDIR && a != null -> "${nombres[e.dueno]} la pidió…"
        e.fase == F.PAGAR -> "${nombres[e.turno]} paga con una carta…"
        e.fase == F.TIRAR -> "${nombres[e.turno]} va a tirar…"
        else -> "Un momento…"
    }
}

@Composable
private fun RowScope.Accion(texto: String, habilitado: Boolean = true, principal: Boolean = true, onClick: () -> Unit) {
    if (principal) Boton3D(onClick, Modifier.weight(1f).heightIn(min = 48.dp), habilitado = habilitado, rellenoInterno = PaddingValues(8.dp)) { TextoBoton(texto, 16) }
    else Boton3D(onClick, Modifier.weight(1f).heightIn(min = 48.dp), relleno = RellenoCrema, canto = Col.CremaCanto, habilitado = habilitado, rellenoInterno = PaddingValues(8.dp)) {
        TextoBoton(texto, 16, Col.TextoOscuro)
    }
}

@Composable
private fun RowScope.Chica(texto: String, habilitado: Boolean = true, onClick: () -> Unit) {
    Boton3D(
        onClick, Modifier.weight(1f).heightIn(min = 40.dp), habilitado = habilitado, grosor = 4.dp,
        relleno = RellenoMadera, canto = Col.MaderaCanto, rellenoInterno = PaddingValues(6.dp),
    ) { TextoBoton(texto, 13) }
}

/** Avatar redondo; brilla si le toca. */
@Composable
private fun Avatar(emoji: String, brilla: Boolean, tam: Dp) {
    Box(
        Modifier.size(tam).then(if (brilla) Modifier.border(2.dp, Col.Oro, CircleShape) else Modifier)
            .shadow(3.dp, CircleShape).background(Color(0xFF5A361F), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(emoji, fontSize = (tam.value * 0.52f).sp) }
}

@Composable
private fun Burbuja(texto: String) {
    Text(
        texto, Modifier.background(Col.Crema, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
        fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Col.TextoOscuro, maxLines = 1,
    )
}

/** Un juego bajado, en cartas chicas encimadas. */
@Composable
private fun Juego(j: List<Int>, ancho: Dp, encime: Float = 0.22f) {
    Row(horizontalArrangement = Arrangement.spacedBy(-(ancho * encime))) { j.forEach { CartaEspanola(it, ancho, chica = true) } }
}

/** Lo que alguien ya bajó, en cartas chicas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Juegos(juegos: List<List<Int>>, ancho: Dp, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        juegos.forEach { Juego(it, ancho) }
    }
}

private fun Modifier.ilumina(si: Boolean) = this
    .background(if (si) Col.Oro.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(12.dp))
    .then(if (si) Modifier.border(2.dp, Col.Oro, RoundedCornerShape(12.dp)) else Modifier)

/** Fila de un jugador (tú abajo, o el de enfrente arriba). */
@Composable
private fun Fila(e: EstadoConquian, vistas: List<Int>?, j: Int, bajita: Boolean) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (bajita) 40.dp else 50.dp).ilumina(e.actua == j).padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Avatar(LocalCaras.current[j], e.actua == j, if (bajita) 26.dp else 30.dp)
        Column(Modifier.width(66.dp)) {
            Text(LocalNombres.current[j], fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(cuenta(e, vistas, j), fontSize = 11.sp, color = Color(0xFFDCEBDF), maxLines = 1)
        }
        Box(Modifier.weight(1f)) {
            when {
                j == e.espera -> Text(
                    if (j == 0) "Esperas tus 8 cartas" else "🗑️ Entra al juntarse 8 en la basura (${e.tiradas.size})",
                    fontSize = 11.sp, color = Color(0xFFCFE3D6),
                )
                e.bajadas[j].isEmpty() -> Text(if (j == 0) "Aquí bajas tus juegos" else "Nada abajo", fontSize = 11.sp, color = Color(0xFFCFE3D6))
                else -> Juegos(e.bajadas[j], if (bajita) 23.dp else 27.dp)
            }
        }
        if (e.avisos[j].isNotEmpty()) Burbuja(e.avisos[j])
    }
}

private fun cuenta(e: EstadoConquian, vistas: List<Int>?, j: Int) = when {
    j == 0 -> "${e.bajadas[0].sumOf { it.size }} de 9"
    j == e.espera -> "espera"
    else -> "${vistas?.get(j) ?: e.manos[j].size} cartas"
}

/** Un rival sentado a un lado: todo en columna. */
@Composable
private fun Lado(e: EstadoConquian, vistas: List<Int>?, j: Int) {
    Column(
        Modifier.width(80.dp).fillMaxHeight().ilumina(e.actua == j).padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Avatar(LocalCaras.current[j], e.actua == j, 28.dp)
        Text(LocalNombres.current[j], fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(cuenta(e, vistas, j), fontSize = 11.sp, color = Color(0xFFDCEBDF), maxLines = 1)
        if (e.avisos[j].isNotEmpty()) Burbuja(e.avisos[j])
        when {
            j == e.espera -> Text("🗑️ Entra al juntarse 8 (${e.tiradas.size})", fontSize = 11.sp, color = Color(0xFFCFE3D6), textAlign = TextAlign.Center)
            e.bajadas[j].isEmpty() -> Text("Nada abajo", fontSize = 11.sp, color = Color(0xFFCFE3D6))
            else -> e.bajadas[j].forEach { Juego(it, 22.dp, encime = 0.55f) }
        }
    }
}

@Composable
private fun Mesa(e: EstadoConquian, vistas: List<Int>?, prefs: Preferencias, bajita: Boolean, modifier: Modifier, alSacar: () -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    val lugar = lugares(e.jugadores)
    val conLados = e.jugadores > 2
    Column(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).shadow(12.dp, RoundedCornerShape(20.dp))
            .background(Col.MaderaClara, RoundedCornerShape(20.dp)).padding(6.dp).fieltro(TELAS[prefs.tela], forma).padding(6.dp),
    ) {
        lugar[Lugar.ARRIBA]?.let { Fila(e, vistas, it, bajita) }
        Row(Modifier.weight(1f).fillMaxWidth()) {
            lugar[Lugar.IZQUIERDA]?.let { Lado(e, vistas, it) }
            Centro(e, vistas, bajita, conLados, Modifier.weight(1f).fillMaxHeight(), alSacar)
            lugar[Lugar.DERECHA]?.let { Lado(e, vistas, it) }
        }
        Fila(e, vistas, 0, bajita)
    }
}

/** Mazo, la carta en juego y la basura. */
@Composable
private fun Centro(e: EstadoConquian, vistas: List<Int>?, bajita: Boolean, conLados: Boolean, modifier: Modifier, alSacar: () -> Unit) {
    val pila = if (bajita || conLados) 42.dp else 52.dp
    val grande = if (bajita || conLados) 52.dp else 68.dp
    val ancho = if (conLados) 62.dp else 96.dp
    val a = e.abierta
    val sacoYo = e.fase == F.SACAR && e.leToca == 0
    val tocar by rememberUpdatedState(alSacar)
    Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        // Mientras se reparte, el mazo todavía tiene las cartas que faltan por dar
        val enMazo = e.mazo.size + if (vistas != null) e.manos.sumOf { it.size } - vistas.sum() else 0
        Montoncito(if (sacoYo) "¡Toca el mazo!" else if (enMazo == 0) "Mazo vacío" else "Mazo: $enMazo", ancho, if (sacoYo) Col.Oro else Col.Crema) {
            if (enMazo == 0) Hueco(pila)
            else Box(
                (if (sacoYo) Modifier.border(3.dp, Col.Oro, RoundedCornerShape(7.dp)).clickable { tocar() } else Modifier).padding(2.dp),
            ) { repeat(minOf(3, enMazo)) { DorsoEspanol(pila, Modifier.offset(y = (-2 * it).dp)) } }
        }
        when {
            a != null && e.fase == F.MIRAR -> Montoncito(if (e.turno == 0) "Solo tú la ves" else "${LocalNombres.current[e.turno]} la ve", ancho, Col.Oro) {
                key(a) { if (e.turno == 0) CartaEspanola(a.carta, grande, borde = Col.Oro) else DorsoEspanol(grande) }
            }
            a != null && e.fase == F.DECIDIR -> Montoncito(if (e.dueno == 0) "La pediste" else "La pidió ${LocalNombres.current[e.dueno]}", ancho, Col.Oro) {
                key(a) { CartaEspanola(a.carta, grande, borde = Col.Oro) }
            }
            else -> Montoncito("", ancho) { Hueco(grande) }
        }
        val reclamo = a != null && e.fase == F.RECLAMO
        Montoncito(
            when { reclamo -> "¿Alguien la quiere?"; e.espera >= 0 -> "🗑️ Basura: ${e.tiradas.size} de 8"; else -> "Basura: ${e.tiradas.size}" },
            ancho, if (reclamo) Col.Oro else Col.Crema,
        ) {
            when {
                reclamo -> key(a) { CartaEspanola(a!!.carta, pila, borde = Col.Oro) }
                e.tiradas.isEmpty() -> Hueco(pila)
                else -> CartaEspanola(e.tiradas.last(), pila)
            }
        }
    }
}

@Composable
private fun Montoncito(texto: String, ancho: Dp, color: Color = Col.Crema, contenido: @Composable () -> Unit) {
    Column(Modifier.width(ancho), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        contenido()
        Text(texto, fontSize = 11.sp, color = color, textAlign = TextAlign.Center, fontWeight = if (color == Col.Oro) FontWeight.Bold else FontWeight.Normal, lineHeight = 13.sp)
    }
}

@Composable
private fun Hueco(ancho: Dp) {
    Box(Modifier.size(ancho, ancho * ALTO_CARTA).border(2.dp, Color.White.copy(alpha = 0.27f), RoundedCornerShape(6.dp)))
}

/** Lo que tarda una carta repartida en caer a tu atril. */
private const val VUELO_MS = 180L

/**
 * Tu mano, en un atril de madera, en el orden que tú quieras: arrastra una carta a los lados
 * para acomodarla; si solo la tocas, la escoges. Las elegidas suben.
 */
@Composable
private fun Mano(
    cartas: List<Int>, esperas: Boolean, elegidas: List<Int>, bajita: Boolean, animarLlegada: Boolean,
    alTocar: (Int) -> Unit, alMover: (carta: Int, aDonde: Int) -> Unit,
) {
    val forma = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    val tocar by rememberUpdatedState(alTocar)
    val mover by rememberUpdatedState(alMover)
    val lista by rememberUpdatedState(cartas)
    var arrastrada by remember { mutableStateOf<Int?>(null) }
    var dx by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).shadow(10.dp, forma).fondoMadera()
            .padding(top = if (bajita) 12.dp else 16.dp, bottom = 8.dp, start = 6.dp, end = 6.dp)
            .heightIn(min = if (bajita) 80.dp else 90.dp),
        contentAlignment = Alignment.Center,
    ) {
        val ancho = if (bajita) 49.dp else 53.dp
        if (cartas.isEmpty()) {
            Text(
                if (esperas) "🗑️ Todavía no tienes cartas. Las primeras 8 de la basura serán tuyas." else if (animarLlegada) "" else "Sin cartas en la mano",
                fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
            )
            return@BoxWithConstraints
        }
        // Se enciman solo lo necesario para que quepan
        val hueco = if (cartas.size < 2) 0.dp else minOf(5.dp, (maxWidth - ancho * cartas.size) / (cartas.size - 1))
        val paso = with(LocalDensity.current) { (ancho + hueco).toPx() }
        val pasoActual by rememberUpdatedState(paso)
        Row(horizontalArrangement = Arrangement.spacedBy(hueco)) {
            cartas.forEach { c ->
                key(c) {
                    val sube by animateDpAsState(if (c in elegidas || c == arrastrada) (-14).dp else 0.dp, tween(150), label = "sube")
                    // Al repartir, la carta cae desde arriba
                    val caida = remember { Animatable(if (animarLlegada) -1f else 0f) }
                    LaunchedEffect(Unit) { caida.animateTo(0f, tween(VUELO_MS.toInt())) }
                    val alto = with(LocalDensity.current) { 160.dp.toPx() }
                    CartaEspanola(
                        c, ancho,
                        Modifier.zIndex(if (c == arrastrada) 1f else 0f).offset(y = sube)
                            .offset { IntOffset(if (c == arrastrada) dx.roundToInt() else 0, (caida.value * alto).roundToInt()) }
                            .pointerInput(c) {
                                detectHorizontalDragGestures(
                                    onDragStart = { arrastrada = c; dx = 0f },
                                    onDragEnd = { mover(c, lista.indexOf(c) + (dx / pasoActual).roundToInt()); arrastrada = null; dx = 0f },
                                    onDragCancel = { arrastrada = null; dx = 0f },
                                ) { cambio, d -> cambio.consume(); dx += d }
                            }
                            .clickable(null, null) { tocar(c) },
                        borde = if (c in elegidas) Col.Oro else null,
                    )
                }
            }
        }
    }
}

/** Fin de la mano o de la partida. [botones]: qué se puede hacer después. */
@Composable
internal fun FinMano(e: EstadoConquian, botones: @Composable () -> Unit) {
    val nombres = LocalNombres.current
    val g = e.ganador
    Letrero {
        Text(if (g < 0) "🤝" else if (g == 0) "🏆" else "😕", fontSize = 44.sp)
        Text(
            when {
                g < 0 -> "Se acabó el mazo"
                g == 0 && e.terminada -> "¡Conquián! ¡Ganaste!"
                g == 0 -> "¡Conquián! Ganaste la mano"
                else -> "${nombres[g]} hizo conquián"
            }, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Text(if (g < 0) "Nadie bajó 9 cartas: esta mano no cuenta." else "Bajó 9 cartas:", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
        if (g >= 0) Juegos(e.bajadas[g], 30.dp)
        if (e.op.meta > 1) Text(
            e.victorias.mapIndexed { j, v -> "${nombres[j]}: $v" }.joinToString(" · "),
            fontSize = 14.sp, color = Col.Oro, textAlign = TextAlign.Center,
        )
        botones()
    }
}
