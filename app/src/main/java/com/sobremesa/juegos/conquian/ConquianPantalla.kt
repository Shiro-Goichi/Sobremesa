package com.sobremesa.juegos.conquian

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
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
import com.sobremesa.juegos.ui.TELAS
import com.sobremesa.juegos.ui.TextoBoton
import com.sobremesa.juegos.ui.fieltro
import com.sobremesa.juegos.ui.fondoMadera
import kotlinx.coroutines.delay

private val NOMBRES = listOf("Tú", "Compu 1", "Compu 2", "Compu 3")

// ------------------------------- PARTIDA -------------------------------

/** Partida en curso: aplica los pasos, guarda y avisa una vez cuando termina. */
class JuegoConquian(
    inicial: EstadoConquian,
    private val guardar: (EstadoConquian?) -> Unit,
    /** Ganador de la partida: 0 tú, otro número la compu, -1 nadie. */
    private val alTerminar: (Int) -> Unit,
) {
    var estado by mutableStateOf(inicial)
        private set

    fun poner(nuevo: EstadoConquian?): Boolean {
        nuevo ?: return false
        val antes = estado
        estado = nuevo
        if (!antes.terminada && nuevo.terminada) alTerminar(nuevo.ganador)
        guardar(if (nuevo.terminada) null else nuevo)
        return true
    }

    fun siguienteMano() = poner(ReglasConquian.siguienteMano(estado))
    fun nuevaPartida() = poner(ReglasConquian.nuevaPartida(estado.op))
}

// ------------------------------- PREPARAR -------------------------------

private val REGLAS = listOf(
    "Cada quien recibe 8 cartas. Ganas cuando tienes 9 cartas abajo: tus 8 y una más de la mesa.",
    "Un juego son 3 o 4 del mismo número, o 3 o más seguidas del mismo palo. Después del 7 sigue la sota.",
    "Se abre una carta del mazo. Si te sirve, la bajas con cartas de tu mano y tiras una. Si no, pasas y la ve el siguiente.",
    "La carta de la mesa nunca se va a tu mano.",
    "Al bajar también puedes acomodar lo que ya tenías abajo y bajar juegos completos de tu mano.",
    "Carta obligada: si le queda a lo que ya bajaste, la tomas aunque no quieras.",
    "La basura (4 jugadores): el cuarto espera sin cartas. Cuando se juntan 8 tiradas, esas son su mano y entra a jugar.",
    "Si se acaba el mazo, la mano no cuenta.",
)

@Composable
private fun ListaReglas() {
    REGLAS.forEach { Text("• $it", fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 20.sp) }
}

@Composable
fun PrepararConquian(prefs: Preferencias, alAtras: () -> Unit, alJugar: (nueva: Boolean) -> Unit) {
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
                    3 -> "Cada quien para sí. La carta pasa por los tres."
                    else -> "Tres empiezan y el cuarto espera sin cartas. Cuando se han tirado 8, esas son suyas y entra a jugar. En cada mano le toca esperar a otro."
                },
            )
            Etiqueta("Meta")
            Selector(listOf("Una mano", "Ganar 3 manos"), if (prefs.conquianMeta == 1) 0 else 1) { prefs.cambiarConquianMeta(if (it == 0) 1 else 3) }
            Etiqueta("Reglas de la casa")
            Interruptor("Cambio al empezar", "Todos pasan una carta que no quieran al de su derecha", prefs.conquianCambio, prefs::cambiarConquianCambio)
            Interruptor("Carta obligada", "Si la carta le queda a lo que ya bajaste, la tienes que tomar", prefs.conquianObligada, prefs::cambiarConquianObligada)
            Spacer(Modifier.height(20.dp))
            if (prefs.partidaConquian != null) {
                BotonPrincipal("Seguir partida") { alJugar(false) }
                Spacer(Modifier.height(10.dp))
                BotonSecundario("Partida nueva") { alJugar(true) }
            } else BotonPrincipal("Jugar") { alJugar(true) }
            Nota("📶 Jugar con gente cerca llegará cuando el dominó con gente cerca quede probado en teléfonos de verdad: usará la misma mesa.")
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
private fun Interruptor(titulo: String, detalle: String, activo: Boolean, cambiar: (Boolean) -> Unit) {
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

@Composable
fun ConquianPantalla(prefs: Preferencias, alSalir: () -> Unit) {
    val juego = remember {
        JuegoConquian(
            prefs.partidaConquian ?: ReglasConquian.nuevaPartida(prefs.opcionesConquian()),
            guardar = prefs::guardarConquian,
            alTerminar = { g -> if (g == 0) prefs.registrarGanada("conquian", 0, 0) else if (g > 0) prefs.registrarPerdida("conquian") },
        )
    }
    val e = juego.estado
    var elegidas by remember { mutableStateOf<List<Int>>(emptyList()) }
    var porPalo by remember { mutableStateOf(true) }
    var nota by remember { mutableStateOf<String?>(null) }
    var pausado by remember { mutableStateOf(false) }
    var verReglas by remember { mutableStateOf(false) }
    var confirmarNueva by remember { mutableStateOf(false) }
    var verFin by remember { mutableStateOf(false) }
    val vibrador = LocalHapticFeedback.current
    val yo = e.leToca == 0

    BackHandler { if (verReglas) verReglas = false else pausado = !pausado }
    val ciclo by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val activa = ciclo.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(activa) { if (!activa) pausado = true }
    LaunchedEffect(nota) { if (nota != null) { delay(2_500); nota = null } }
    LaunchedEffect(e.fase, e.fila, e.turno) { elegidas = emptyList() }
    LaunchedEffect(yo) { if (yo && prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.LongPress) }
    LaunchedEffect(e.fase) { verFin = false; if (e.fase == FaseConquian.FIN) { delay(1_000); verFin = true } }

    // Turno de la compu (y abrir el mazo)
    LaunchedEffect(e, pausado, activa) {
        if (pausado || !activa || yo || e.fase == FaseConquian.FIN) return@LaunchedEffect
        val entro = e.avisos.contains("¡Entro!") && e.fase == FaseConquian.ABRIR
        delay(if (entro) 1_800 else 950)
        juego.poner(ReglasConquian.avanzar(e))
    }

    fun hacer(nuevo: EstadoConquian?) {
        if (juego.poner(nuevo) && prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val abierta = e.abierta
    val formas = remember(e) { if (yo && e.fase == FaseConquian.OFERTA) ReglasConquian.formas(e, 0, abierta!!.carta) else emptyList() }
    val sirven = remember(formas) { formas.flatMap { it.deMano }.toSet() }
    val obligada = yo && e.fase == FaseConquian.OFERTA && ReglasConquian.esObligada(e, 0)
    val puedeBajar = yo && e.fase == FaseConquian.OFERTA && formas.any { it.deMano.toSet() == elegidas.toSet() }

    fun tocar(c: Int) {
        if (!yo) return
        elegidas = when (e.fase) {
            FaseConquian.OFERTA -> if (c in elegidas) elegidas - c else elegidas + c
            FaseConquian.TIRAR, FaseConquian.CAMBIO -> if (elegidas == listOf(c)) emptyList() else listOf(c)
            else -> elegidas
        }
    }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // En pantallas bajitas todo se achica un poco
            val bajita = maxHeight < 690.dp
            Column(Modifier.fillMaxSize()) {
                Barra(if (e.jugadores == 4) "Conquián · La basura" else "Conquián con ${e.jugadores}", izquierda = { BotonRedondo("☰", "Pausa") { pausado = true } })
                if (e.op.meta > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    e.victorias.forEachIndexed { j, v ->
                        Text(
                            "${NOMBRES[j]} $v/${e.op.meta}", Modifier.weight(1f).background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(9.dp)).padding(4.dp),
                            fontSize = 12.sp, textAlign = TextAlign.Center, color = Col.Crema,
                        )
                    }
                }
                Mesa(e, prefs, bajita, Modifier.weight(1f))
                Text(
                    nota ?: estado(e, obligada, formas.isNotEmpty(), puedeBajar),
                    Modifier.fillMaxWidth().heightIn(min = if (bajita) 28.dp else 36.dp).padding(horizontal = 14.dp, vertical = 3.dp),
                    textAlign = TextAlign.Center, fontSize = if (bajita) 13.sp else 14.sp,
                    fontWeight = if (yo || nota != null) FontWeight.Bold else FontWeight.Normal,
                    color = if (yo || nota != null) Col.Oro else Col.TextoSuave,
                )
                Mano(e, elegidas, sirven, porPalo, bajita, ::tocar)
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        yo && e.fase == FaseConquian.CAMBIO -> Accion("Pasar esta carta", elegidas.size == 1, true) {
                            hacer(ReglasConquian.cambiar(e, elegidas[0]))
                        }
                        yo && e.fase == FaseConquian.TIRAR -> Accion("Tirar", elegidas.size == 1, true) { hacer(ReglasConquian.tirar(e, elegidas[0])) }
                        else -> {
                            Accion("Bajar", puedeBajar, true) { hacer(ReglasConquian.bajar(e, elegidas)) }
                            Accion("Pasar", yo && e.fase == FaseConquian.OFERTA && !obligada, false) { hacer(ReglasConquian.pasar(e)) }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = if (bajita) 8.dp else 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (prefs.pistas) Chica("💡 Pista", yo && e.fase != FaseConquian.FIN) {
                        when (e.fase) {
                            FaseConquian.OFERTA -> {
                                val m = ReglasConquian.mejor(e, 0)
                                if (m == null) nota = "Esta carta no te sirve: mejor pasa" else elegidas = m.deMano
                            }
                            else -> elegidas = listOf(ReglasConquian.peor(e, 0, kotlin.random.Random(0)))
                        }
                    }
                    Chica(if (porPalo) "🔃 Por número" else "🔃 Por palo") { porPalo = !porPalo }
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
            e.fase == FaseConquian.FIN && verFin -> FinMano(e, alSalir, otra = { juego.nuevaPartida() }, seguir = { juego.siguienteMano() })
            confirmarNueva -> Letrero(onFuera = { confirmarNueva = false }) {
                Text("¿Empezar otra partida?", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Esta cuenta como perdida.", fontSize = 14.sp, color = Col.TextoSuave)
                BotonPrincipal("Sí, otra") { confirmarNueva = false; prefs.abandonarConquian(); juego.poner(ReglasConquian.nuevaPartida(prefs.opcionesConquian())) }
                BotonSecundario("No, seguir") { confirmarNueva = false }
            }
            pausado -> Letrero(onFuera = { pausado = false }) {
                Text("Pausa", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Tu partida se guarda sola.", fontSize = 14.sp, color = Col.TextoSuave)
                BotonPrincipal("Seguir jugando") { pausado = false }
                BotonSecundario("Partida nueva") { pausado = false; confirmarNueva = true }
                BotonSecundario("Salir al inicio", alSalir)
            }
        }
    }
}

private fun estado(e: EstadoConquian, obligada: Boolean, sirve: Boolean, puedeBajar: Boolean): String = when {
    e.fase == FaseConquian.FIN -> "Fin de la mano"
    e.leToca == 0 && e.fase == FaseConquian.CAMBIO -> "Escoge una carta que no quieras para ${NOMBRES[e.siguiente(0)]}"
    e.leToca == 0 && e.fase == FaseConquian.TIRAR -> "Ahora tira una carta de tu mano"
    e.leToca == 0 && obligada -> if (puedeBajar) "Carta obligada: bájala" else "Carta obligada: le queda a lo que ya bajaste"
    e.leToca == 0 && puedeBajar -> "Forma juego: ya la puedes bajar"
    e.leToca == 0 && sirve -> "Te sirve: toca las cartas con brillo"
    e.leToca == 0 -> "Esta carta no te sirve: pasa"
    e.espera == 0 -> "Esperas la basura: van ${e.tiradas.size} de 8 cartas tiradas"
    e.fase == FaseConquian.OFERTA -> "${NOMBRES[e.fila[0]]} está viendo la carta…"
    else -> "Un momento…"
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Accion(texto: String, habilitado: Boolean, principal: Boolean, onClick: () -> Unit) {
    if (principal) Boton3D(onClick, Modifier.weight(1f).heightIn(min = 48.dp), habilitado = habilitado, rellenoInterno = PaddingValues(8.dp)) { TextoBoton(texto, 16) }
    else Boton3D(onClick, Modifier.weight(1f).heightIn(min = 48.dp), relleno = RellenoCrema, canto = Col.CremaCanto, habilitado = habilitado, rellenoInterno = PaddingValues(8.dp)) {
        TextoBoton(texto, 16, Col.TextoOscuro)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Chica(texto: String, habilitado: Boolean = true, onClick: () -> Unit) {
    Boton3D(
        onClick, Modifier.weight(1f).heightIn(min = 40.dp), habilitado = habilitado, grosor = 4.dp,
        relleno = com.sobremesa.juegos.ui.RellenoMadera, canto = Col.MaderaCanto, rellenoInterno = PaddingValues(6.dp),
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

/** Lo que alguien ya bajó, en cartas chicas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Juegos(juegos: List<List<Int>>, ancho: Dp, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        juegos.forEach { j ->
            Row(horizontalArrangement = Arrangement.spacedBy(-(ancho * 0.22f))) { j.forEach { CartaEspanola(it, ancho, chica = true) } }
        }
    }
}

/** Fila de un jugador en la mesa. */
@Composable
private fun Fila(e: EstadoConquian, j: Int, bajita: Boolean) {
    val toca = e.leToca == j || (e.fase == FaseConquian.FIN && e.ganador == j)
    val chica = if (bajita) 23.dp else 27.dp
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (bajita) 40.dp else 50.dp)
            .background(if (toca) Col.Oro.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(12.dp))
            .then(if (toca) Modifier.border(2.dp, Col.Oro, RoundedCornerShape(12.dp)) else Modifier)
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Avatar(if (j == 0) "🙂" else "🤖", toca, if (bajita) 26.dp else 30.dp)
        Column(Modifier.width(66.dp)) {
            Text(NOMBRES[j], fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                if (j == 0) "${e.bajadas[0].sumOf { it.size }} de 9" else if (j == e.espera) "espera" else "${e.manos[j].size} cartas",
                fontSize = 11.sp, color = Color(0xFFDCEBDF), maxLines = 1,
            )
        }
        Box(Modifier.weight(1f)) {
            when {
                j == e.espera -> Text(
                    if (j == 0) "Esperas tus 8 cartas" else "🗑️ Entra al juntarse 8 tiradas (${e.tiradas.size})",
                    fontSize = 11.sp, color = Color(0xFFCFE3D6),
                )
                e.bajadas[j].isEmpty() -> Text(if (j == 0) "Aquí bajas tus juegos" else "Nada abajo", fontSize = 11.sp, color = Color(0xFFCFE3D6))
                else -> Juegos(e.bajadas[j], chica)
            }
        }
        if (e.avisos[j].isNotEmpty()) Burbuja(e.avisos[j])
    }
}

@Composable
private fun Mesa(e: EstadoConquian, prefs: Preferencias, bajita: Boolean, modifier: Modifier) {
    val forma = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).shadow(12.dp, RoundedCornerShape(20.dp))
            .background(Col.MaderaClara, RoundedCornerShape(20.dp)).padding(6.dp).fieltro(TELAS[prefs.tela], forma).padding(6.dp),
    ) {
        (1 until e.jugadores).forEach { Fila(e, it, bajita) }
        // Centro: mazo, carta abierta y tiradas
        val pila = if (bajita) 40.dp else 52.dp
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Centro(if (e.mazo.isEmpty()) "Mazo vacío" else "Mazo: ${e.mazo.size}") {
                if (e.mazo.isEmpty()) Hueco(pila) else Box { repeat(minOf(3, e.mazo.size)) { DorsoEspanol(pila, Modifier.offset(y = (-2 * it).dp)) } }
            }
            val a = e.abierta
            Centro(
                when { a == null -> ""; a.delMazo -> "Del mazo"; a.de == 0 -> "La tiraste"; else -> "La tiró ${NOMBRES[a.de]}" }, Col.Oro,
            ) { if (a == null) Hueco(pila) else key(a) { CartaEspanola(a.carta, if (bajita) 50.dp else 68.dp, borde = Col.Oro) } }
            Centro(if (e.espera >= 0) "🗑️ Basura: ${e.tiradas.size} de 8" else "Tiradas: ${e.tiradas.size}") {
                if (e.tiradas.isEmpty()) Hueco(pila) else CartaEspanola(e.tiradas.last(), pila)
            }
        }
        Fila(e, 0, bajita)
    }
}

@Composable
private fun key(a: Abierta, f: @Composable () -> Unit) = androidx.compose.runtime.key(a.carta, a.de, a.delMazo) { f() }

@Composable
private fun Centro(texto: String, color: Color = Col.Crema, contenido: @Composable () -> Unit) {
    Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        contenido()
        Text(texto, fontSize = 11.sp, color = color, textAlign = TextAlign.Center, fontWeight = if (color == Col.Oro) FontWeight.Bold else FontWeight.Normal, lineHeight = 13.sp)
    }
}

@Composable
private fun Hueco(ancho: Dp) {
    Box(Modifier.size(ancho, ancho * ALTO_CARTA).border(2.dp, Color.White.copy(alpha = 0.27f), RoundedCornerShape(6.dp)))
}

/** Tu mano, en un atril de madera. Las que te sirven brillan; las elegidas suben. */
@Composable
private fun Mano(e: EstadoConquian, elegidas: List<Int>, sirven: Set<Int>, porPalo: Boolean, bajita: Boolean, alTocar: (Int) -> Unit) {
    val forma = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).shadow(10.dp, forma).fondoMadera()
            .padding(top = if (bajita) 12.dp else 16.dp, bottom = 8.dp, start = 6.dp, end = 6.dp)
            .heightIn(min = if (bajita) 80.dp else 90.dp),
        contentAlignment = Alignment.Center,
    ) {
        val mano = e.manos[0].sortedWith(if (porPalo) compareBy { it } else compareBy({ it % 10 }, { it }))
        val ancho = if (bajita) 49.dp else 53.dp
        if (mano.isEmpty()) {
            Text(
                if (e.espera == 0) "🗑️ Todavía no tienes cartas. Las primeras 8 que se tiren serán tuyas." else "Sin cartas en la mano",
                fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
            )
            return@BoxWithConstraints
        }
        // Se enciman solo lo necesario para que quepan
        val hueco = if (mano.size < 2) 0.dp else minOf(5.dp, (maxWidth - ancho * mano.size) / (mano.size - 1))
        Row(horizontalArrangement = Arrangement.spacedBy(hueco)) {
            mano.forEach { c ->
                val sube by animateDpAsState(if (c in elegidas) (-14).dp else 0.dp, tween(150), label = "sube")
                CartaEspanola(
                    c, ancho, Modifier.offset(y = sube).clickable(null, null) { alTocar(c) },
                    borde = if (c in elegidas) Col.Oro else if (c in sirven) Col.Oro.copy(alpha = 0.55f) else null,
                )
            }
        }
    }
}

/** Fin de la mano o de la partida. */
@Composable
private fun FinMano(e: EstadoConquian, alSalir: () -> Unit, otra: () -> Unit, seguir: () -> Unit) {
    val g = e.ganador
    Letrero {
        Text(if (g < 0) "🤝" else if (g == 0) "🏆" else "😕", fontSize = 44.sp)
        Text(
            when {
                g < 0 -> "Se acabó el mazo"
                g == 0 && e.terminada -> "¡Conquián! ¡Ganaste!"
                g == 0 -> "¡Conquián! Ganaste la mano"
                else -> "${NOMBRES[g]} hizo conquián"
            }, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Text(if (g < 0) "Nadie bajó 9 cartas: esta mano no cuenta." else "Bajó 9 cartas:", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
        if (g >= 0) Juegos(e.bajadas[g], 30.dp)
        if (e.op.meta > 1) Text(
            e.victorias.mapIndexed { j, v -> "${NOMBRES[j]}: $v" }.joinToString(" · "),
            fontSize = 14.sp, color = Col.Oro, textAlign = TextAlign.Center,
        )
        if (e.terminada) BotonPrincipal("Otra partida", otra) else BotonPrincipal("Siguiente mano", seguir)
        BotonSecundario("Salir al inicio", alSalir)
    }
}
