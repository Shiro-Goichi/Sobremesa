package com.sobremesa.juegos.cerca

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobremesa.juegos.Preferencias
import com.sobremesa.juegos.ajedrez.Etiqueta
import com.sobremesa.juegos.domino.Accion
import com.sobremesa.juegos.domino.Atril
import com.sobremesa.juegos.domino.Avatar
import com.sobremesa.juegos.domino.CadenaVista
import com.sobremesa.juegos.domino.DorsoCompa
import com.sobremesa.juegos.domino.DorsoFicha
import com.sobremesa.juegos.domino.DorsoRival
import com.sobremesa.juegos.domino.EstadoDomino
import com.sobremesa.juegos.domino.Ficha
import com.sobremesa.juegos.domino.FichaVista
import com.sobremesa.juegos.domino.Herramienta
import com.sobremesa.juegos.domino.Modo
import com.sobremesa.juegos.domino.ReglasDomino
import com.sobremesa.juegos.ui.Barra
import com.sobremesa.juegos.ui.Boton3D
import com.sobremesa.juegos.ui.BotonPrincipal
import com.sobremesa.juegos.ui.BotonRedondo
import com.sobremesa.juegos.ui.BotonSecundario
import com.sobremesa.juegos.ui.Col
import com.sobremesa.juegos.ui.Letrero
import com.sobremesa.juegos.ui.Selector
import com.sobremesa.juegos.ui.TELAS
import com.sobremesa.juegos.ui.TextoBoton
import com.sobremesa.juegos.ui.fieltro
import com.sobremesa.juegos.ui.reloj
import kotlinx.coroutines.delay

private val Alerta = Color(0xFFFF9C8E)
/** Colores de los dos equipos, en parejas. */
private val EQUIPOS = listOf(Col.Oro, Color(0xFF6EC1FF))

/** Todo lo de "Dominó con gente cerca": menú, sala, búsqueda y partida. */
@Composable
fun DominoCercaPantalla(prefs: Preferencias, alAtras: () -> Unit, alInicio: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val red = remember { RedAndroid(ctx, JuegoCerca.DOMINO) }
    val sesion = remember {
        val principal = Handler(Looper.getMainLooper())
        SesionDomino(
            red,
            despachar = { principal.post(it) },
            programar = { ms, f -> principal.postDelayed(f, ms) },
            guardar = prefs::guardarDominoCerca,
        )
    }
    DisposableEffect(Unit) { onDispose { sesion.salir() } }

    // Mientras se espera o se juega, la pantalla no se apaga (se cortaría la conexión)
    val pantalla = LocalView.current
    val despierta = sesion.fase != FaseDomino.MENU && sesion.vista?.ganadorPartida == null
    DisposableEffect(despierta) {
        pantalla.keepScreenOn = despierta
        onDispose { pantalla.keepScreenOn = false }
    }

    val prep = rememberPreparativos(prefs, red, sesion::reiniciarRed)

    BackHandler(enabled = sesion.fase != FaseDomino.JUGANDO) {
        when {
            prep.editando -> prep.cerrarNombre()
            sesion.fase == FaseDomino.MENU -> alAtras()
            sesion.fase == FaseDomino.CONECTANDO -> sesion.cancelar()
            else -> sesion.salir()
        }
    }
    LaunchedEffect(sesion.aviso) { if (sesion.aviso != null) { delay(4_000); sesion.aviso = null } }

    Box(Modifier.fillMaxSize()) {
        when (sesion.fase) {
            FaseDomino.MENU -> Menu(
                prefs, alAtras, prep::abrirNombre,
                alPoner = { prep.preparar { sesion.crearMesa(prefs.nombre, prefs.dominoModo == 1, prefs.dominoMeta != 0, prefs.dominoNivel) } },
                alSentarme = { prep.preparar { sesion.buscarMesas(prefs.nombre) } },
                alSeguir = { g -> prep.preparar { sesion.seguirGuardada(prefs.nombre, g) } },
            )
            FaseDomino.SALA -> Sala(sesion, prep)
            FaseDomino.BUSCANDO, FaseDomino.CONECTANDO -> Mesas(sesion, prep)
            FaseDomino.JUGANDO -> {
                val e = sesion.vista
                if (e == null) Volviendo(sesion, prep, alInicio) else Partida(prefs, sesion, e, prep, alInicio)
            }
        }
        prep.Ventana()
    }
}

// ------------------------------- MENÚ -------------------------------

@Composable
private fun Menu(
    prefs: Preferencias, alAtras: () -> Unit, alNombre: () -> Unit,
    alPoner: () -> Unit, alSentarme: () -> Unit, alSeguir: (GuardadaDomino) -> Unit,
) {
    var confirmar by remember { mutableStateOf<(() -> Unit)?>(null) }
    val guardada = prefs.dominoCerca
    // Empezar otra borra la que estaba guardada: mejor avisar
    fun nueva(accion: () -> Unit) { if (guardada == null) accion() else confirmar = accion }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Dominó con gente cerca", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
                Text(
                    "De 2 a 4 personas, cada quien con sus fichas en su teléfono. Una pone la mesa y las demás se sientan.",
                    fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 20.sp,
                )
                Etiqueta("Así te verán los demás")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .clickable(onClick = alNombre)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🙂 " + prefs.nombre.ifEmpty { "Elige tu nombre" }, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("✏️ Cambiar", fontSize = 13.sp, color = Col.Oro)
                }
                Spacer(Modifier.height(14.dp))
                if (guardada != null) {
                    Opcion(
                        "▶️", if (guardada.anfitrion) "Seguir con ${guardada.con}" else "Seguir en la mesa de ${guardada.con}",
                        if (guardada.anfitrion) "Tú pones la mesa. Los demás también tocan Seguir" else "Recuperas tu lugar y tus fichas", true,
                    ) { alSeguir(guardada) }
                    Spacer(Modifier.height(10.dp))
                }
                Opcion("🪑", "Poner la mesa", "Tu teléfono reparte y esperas a los demás", guardada == null) { nueva(alPoner) }
                Spacer(Modifier.height(10.dp))
                Opcion("🔎", "Sentarme en una mesa", "Busca las mesas de dominó que hay cerca", false) { nueva(alSentarme) }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Via("📶", "Mismo Wi-Fi", "o zona Wi-Fi del celular", Modifier.weight(1f))
                    Via("🔵", "Bluetooth", "a unos 10 metros, Android 12 o más", Modifier.weight(1f))
                }
                Nota("🔒 No usa internet ni servidores. Cada teléfono recibe solo sus fichas, nunca las de los demás. Todos necesitan la misma versión de Sobremesa.")
                Spacer(Modifier.height(20.dp))
            }
        }
        confirmar?.let { hacer ->
            Letrero(onFuera = { confirmar = null }) {
                Text("¿Empezar otra?", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Si juegas una nueva, se borra la partida guardada con ${guardada?.con ?: ""}.",
                    fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
                )
                BotonPrincipal("Sí, otra") { confirmar = null; hacer() }
                BotonSecundario("No, dejarla") { confirmar = null }
            }
        }
    }
}

// ------------------------------- SALA -------------------------------

@Composable
private fun Sala(sesion: SesionDomino, prep: Preparativos) {
    var levantar by remember { mutableStateOf<Int?>(null) }
    val soyDuenio = sesion.anfitrion
    val hay = sesion.sala.count { it != null }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Mesa de ${sesion.duenio}", izquierda = { BotonRedondo("←", "Atrás") { sesion.salir() } })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
                Sillas(sesion) { i ->
                    val s = sesion.sala[i]
                    if (soyDuenio && s != null && !s.compu) levantar = i else sesion.tocarSilla(i)
                }
                Centrado(
                    sesion.aviso ?: when {
                        !soyDuenio -> "Ya estás en la mesa. Empiezan cuando ${sesion.duenio} reparta."
                        hay == 1 -> "Esperando a los demás… Que abran Dominó → Jugar con gente cerca → Sentarme y elijan “Mesa de ${sesion.duenio}”"
                        sesion.parejas && hay < 4 -> "Para parejas faltan ${4 - hay}. Toca una silla libre para poner a la compu."
                        hay < 4 -> "Ya pueden empezar $hay. Toca una silla libre si quieren sumar a la compu."
                        else -> "¡Mesa llena! Ya pueden empezar."
                    }, 14, if (sesion.aviso != null) Col.Oro else Col.TextoSuave,
                )
                if (soyDuenio) {
                    if (sesion.parejas && hay > 2) {
                        Text(
                            "🔄 Cambiar de compañero", Modifier.fillMaxWidth().clickable { sesion.cambiarCompa() }.padding(10.dp),
                            textAlign = TextAlign.Center, fontSize = 14.sp, color = Col.Oro, fontWeight = FontWeight.Bold,
                        )
                    }
                    Etiqueta("Cómo jugar")
                    Selector(listOf("Cada quien para sí", "En parejas"), if (sesion.parejas) 1 else 0) { sesion.cambiarParejas(it == 1) }
                    Etiqueta("Meta")
                    Selector(listOf("A 100 puntos", "Una mano"), if (sesion.a100) 0 else 1) { sesion.cambiarMeta(it == 0) }
                } else {
                    Centrado("${if (sesion.parejas) "En parejas" else "Cada quien para sí"} · ${if (sesion.a100) "A 100 puntos" else "Una mano"}", 15, Col.Oro, true)
                }
                Nota(
                    when {
                        sesion.parejas -> "🤝 Compañeros enfrente: amarillos contra azules. No se roba: si no tienes ficha, pasas."
                        hay == 4 -> "7 fichas cada quien y no sobra ninguna: si no tienes, pasas."
                        else -> "7 fichas cada quien. Si no tienes, robas del montón."
                    },
                )
                AvisoBluetooth(prep.estadoBt, prep::arreglarBt)
                Spacer(Modifier.height(16.dp))
            }
            Box(Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 14.dp)) {
                if (soyDuenio) Boton3D(sesion::repartir, Modifier.fillMaxWidth().heightIn(min = 56.dp), habilitado = sesion.puedeRepartir) {
                    TextoBoton(if (sesion.puedeRepartir) "Repartir ($hay jugadores)" else "Repartir")
                } else BotonSecundario("Levantarme") { sesion.salir() }
            }
        }
        levantar?.let { i ->
            val s = sesion.sala[i]
            if (s == null || s.compu) levantar = null
            else Letrero(onFuera = { levantar = null }) {
                Text("¿Quitar a ${s.nombre} de la mesa?", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                BotonPrincipal("Sí, quitar") { levantar = null; sesion.levantar(i) }
                BotonSecundario("No, que se quede") { levantar = null }
            }
        }
    }
}

/** La mesa vista desde arriba con sus 4 sillas. La mía siempre queda abajo. */
@Composable
private fun Sillas(sesion: SesionDomino, alTocar: (Int) -> Unit) {
    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(290.dp)) {
        Box(
            Modifier.align(Alignment.Center).size(130.dp).shadow(12.dp, RoundedCornerShape(20.dp))
                .background(Col.MaderaClara, RoundedCornerShape(20.dp)).padding(6.dp).fieltro(TELAS[0], RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (sesion.parejas) "Parejas" else "Cada quien\npara sí",
                fontSize = 14.sp, color = Col.Crema, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
        }
        val sitios = listOf(Alignment.BottomCenter, Alignment.CenterEnd, Alignment.TopCenter, Alignment.CenterStart)
        sesion.sala.forEachIndexed { i, s ->
            val yo = i == sesion.miSilla
            Column(
                Modifier.align(sitios[(i - sesion.miSilla + 4) % 4]).width(92.dp).clickable(enabled = sesion.anfitrion && !yo) { alTocar(i) }.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.size(54.dp)
                        .background(if (s == null) Color.Black.copy(alpha = 0.25f) else Color(0xFF5A361F), CircleShape)
                        .border(3.dp, if (sesion.parejas) EQUIPOS[i % 2] else if (s == null) Col.TextoTenue.copy(alpha = 0.5f) else Col.MaderaClara, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text(if (s == null) "＋" else if (s.compu) "🤖" else if (yo) "🙂" else "🧑", fontSize = 25.sp) }
                Text(
                    if (s == null) "Libre" else if (yo) "Tú" else s.nombre, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (s == null) Col.TextoTenue else Col.Crema, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// ------------------------------- BUSCAR MESA -------------------------------

@Composable
private fun Mesas(sesion: SesionDomino, prep: Preparativos) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Mesas de dominó cerca", izquierda = { BotonRedondo("←", "Atrás") { sesion.salir() } })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
                val late by rememberInfiniteTransition(label = "busca").animateFloat(
                    0.3f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "punto",
                )
                Row(
                    Modifier.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(12.dp).background(Verde.copy(alpha = late), CircleShape))
                    Text(
                        sesion.aviso ?: if (prep.estadoBt == EstadoBluetooth.LISTO) "Buscando por Wi-Fi y Bluetooth…" else "Buscando por Wi-Fi…",
                        fontSize = 14.sp, color = if (sesion.aviso != null) Col.Oro else Col.TextoSuave,
                    )
                }
                sesion.mesas.forEach { m ->
                    val d = MesaDomino.deNumero(m.color)
                    val vieja = m.version != VERSION_DOMINO
                    val abierta = !vieja && !d.jugando && d.sentados < 4
                    Row(
                        Modifier
                            .padding(bottom = 10.dp).fillMaxWidth().alpha(if (abierta) 1f else 0.5f)
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                            .clickable(enabled = abierta) { sesion.sentarme(m) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        FichaVista(d.sentados.coerceIn(0, 6), 4, 20.dp, true)
                        Column(Modifier.weight(1f)) {
                            Text("Mesa de ${m.nombre}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (vieja) Text("Tiene otra versión de Sobremesa", fontSize = 12.sp, color = Col.TextoTenue)
                            else {
                                Text("${if (d.parejas) "En parejas" else "Cada quien para sí"} · ${if (d.a100) "A 100" else "Una mano"}", fontSize = 12.sp, color = Col.TextoTenue)
                                Text(
                                    if (d.jugando) "Ya están jugando" else if (d.sentados >= 4) "Mesa llena" else "${d.sentados} de 4 sentados",
                                    fontSize = 12.sp, color = if (abierta) Col.Oro else Col.TextoTenue,
                                )
                            }
                        }
                        Text(if (m.wifi) "📶 Wi-Fi" else "🔵 Bluetooth", fontSize = 12.sp, color = Verde)
                    }
                }
                Nota("¿No aparece la mesa? Revisen que estén en el mismo Wi-Fi o acérquense para Bluetooth. Algunos Wi-Fi públicos no dejan que los teléfonos se vean entre sí.")
                AvisoBluetooth(prep.estadoBt, prep::arreglarBt)
                Spacer(Modifier.height(20.dp))
            }
        }
        if (sesion.fase == FaseDomino.CONECTANDO) Letrero {
            Text("🪑", fontSize = 42.sp)
            Text("Mesa de ${sesion.duenio}", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Conectando…", fontSize = 14.sp, color = Col.TextoSuave)
            BotonSecundario("Cancelar") { sesion.cancelar() }
        }
    }
}

/** Invitado que sigue una partida guardada y todavía no encuentra la mesa. */
@Composable
private fun Volviendo(sesion: SesionDomino, prep: Preparativos, alInicio: () -> Unit) {
    BackHandler { sesion.salir() }
    SinMesa(sesion, prep, "Buscando la mesa de ${sesion.duenio}", alInicio)
}

@Composable
private fun SinMesa(sesion: SesionDomino, prep: Preparativos, titulo: String, alInicio: () -> Unit) {
    val segundos = segundosAqui()
    Letrero {
        Text("📡", fontSize = 42.sp)
        Text(titulo, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            "Tu lugar y tus fichas siguen guardados. Se conecta solo cuando ${sesion.duenio} tenga la mesa puesta.",
            fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
        )
        Text(reloj(segundos), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Col.Oro)
        sesion.aviso?.let { Text(it, fontSize = 13.sp, color = Alerta, textAlign = TextAlign.Center) }
        AvisoBluetooth(prep.estadoBt, prep::arreglarBt)
        BotonSecundario("Guardar y salir", alInicio)
    }
}

/** Segundos desde que esto apareció en la pantalla. */
@Composable
private fun segundosAqui(): Int {
    var s by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); s++ } }
    return s
}

// ------------------------------- PARTIDA -------------------------------

@Composable
private fun Partida(prefs: Preferencias, sesion: SesionDomino, e: EstadoDomino, prep: Preparativos, alInicio: () -> Unit) {
    var elegida by remember { mutableStateOf<Ficha?>(null) }
    var nota by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var saludar by remember { mutableStateOf(false) }
    var verJugadas by remember { mutableStateOf(false) }
    /** Quien puso la mesa escogió esperar: se quita el letrero para ver la mesa. */
    var esperar by remember { mutableStateOf(false) }
    // Al terminar una mano se deja ver un momento cómo quedó la mesa
    var verFin by remember { mutableStateOf(false) }
    val vibrador = LocalHapticFeedback.current
    val n = e.jugadores
    val parejas = e.modo == Modo.PAREJAS
    val miTurno = sesion.miTurno
    val faltan = sesion.sentados.indices.filter { sesion.sentados[it].falta != 0 }
    val nombresFaltan = juntar(faltan.map { sesion.sentados[it].nombre })

    BackHandler {
        when {
            saludar -> saludar = false
            verJugadas -> verJugadas = false
            else -> menu = !menu
        }
    }
    LaunchedEffect(nota) { if (nota != null) { delay(2_500); nota = null } }
    LaunchedEffect(miTurno) {
        if (!miTurno) elegida = null
        else if (prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    LaunchedEffect(e.resultado) { verFin = false; if (e.resultado != null) { delay(1_200); verFin = true } }
    LaunchedEffect(faltan) { esperar = false }

    fun hacer(a: Accion) {
        if (!sesion.hacer(a)) return
        elegida = null
        if (prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    fun tocarFicha(f: Ficha) {
        // Siempre la partida de este momento, no la del dibujo anterior
        val e = sesion.vista ?: return
        if (!sesion.miTurno) return
        val lados = ReglasDomino.lados(e, f)
        when {
            lados.isEmpty() -> nota = "Esa ficha no cabe en ninguna punta"
            lados.size == 1 -> hacer(Accion.Jugar(f, lados[0]))
            else -> elegida = if (elegida == f) null else f
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra(if (parejas) "Dominó en parejas" else "Dominó con $n", izquierda = { BotonRedondo("☰", "Menú") { menu = true } })
            Marcador(sesion, e)

            // Con 2, el rival va enfrente; con 3, uno a cada lado; con 4, alrededor
            if (n != 3) DeFrente(sesion, e, if (n == 2) 1 else 2)
            Box(
                Modifier
                    .weight(1f).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
                    .shadow(12.dp, RoundedCornerShape(20.dp))
                    .background(Col.MaderaClara, RoundedCornerShape(20.dp)).padding(6.dp)
                    .fieltro(TELAS[prefs.tela], RoundedCornerShape(16.dp))
            ) {
                CadenaVista(
                    cadena = e.cadena,
                    elegir = elegida?.takeIf { miTurno }?.let { ReglasDomino.lados(e, it) } ?: emptyList(),
                    alElegir = { lado -> elegida?.let { hacer(Accion.Jugar(it, lado)) } },
                    modifier = Modifier.padding(horizontal = if (n > 2) 58.dp else 6.dp, vertical = 6.dp),
                )
                if (n > 2) {
                    DeLado(sesion, e, 1, Modifier.align(Alignment.CenterEnd))
                    DeLado(sesion, e, if (n == 3) 2 else 3, Modifier.align(Alignment.CenterStart))
                }
                if (e.monton.isNotEmpty()) Column(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box { repeat(minOf(3, e.monton.size)) { k -> DorsoFicha(13.dp, false, DorsoRival, Modifier.offset(y = (-3 * k).dp)) } }
                    Text("Montón: ${e.monton.size}", fontSize = 11.sp, color = Col.Crema)
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    sesion.aviso ?: nota ?: estado(sesion, e, elegida != null, nombresFaltan),
                    Modifier.weight(1f), fontSize = 14.sp, fontWeight = if (miTurno) FontWeight.Bold else FontWeight.Normal,
                    color = if (miTurno || nota != null) Col.Oro else Col.TextoSuave,
                )
                val dicho = sesion.dichos[0]
                val mal = faltan.isNotEmpty() || (!sesion.anfitrion && !sesion.conectado)
                if (dicho != null) Burbuja(dicho)
                else Text(
                    if (faltan.isNotEmpty()) "⚠️ Falta $nombresFaltan" else if (mal) "⚠️ Sin conexión" else if (sesion.anfitrion || sesion.porWifi) "📶 Conectados" else "🔵 Conectados",
                    Modifier.clickable(enabled = esperar) { esperar = false }.padding(vertical = 4.dp),
                    fontSize = 12.sp, color = if (mal) Alerta else Verde,
                )
            }

            Atril(e, elegida, miTurno, ::tocarFicha)

            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!parejas && e.monton.isNotEmpty()) Herramienta("🀰", "Robar", Modifier.weight(1f), miTurno && ReglasDomino.puedeRobar(e)) { hacer(Accion.Robar) }
                else Herramienta("⏭", "Pasar", Modifier.weight(1f), miTurno && ReglasDomino.puedePasar(e)) { hacer(Accion.Pasar) }
                Herramienta("💬", "Saludar", Modifier.weight(1f), sesion.anfitrion || sesion.conectado) { saludar = true }
                Herramienta("📜", "Jugadas", Modifier.weight(1f)) { verJugadas = true }
            }
        }

        // ---------- Ventanas encima ----------
        when {
            menu -> Letrero(onFuera = { menu = false }) {
                Text("Pausa", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (sesion.anfitrion) "Los demás te esperan. Si te levantas, se quita la mesa y la partida queda guardada para seguirla otro día."
                    else "Los demás te esperan. Si te levantas, ${sesion.duenio} decide si la compu juega por ti o guardan la partida.",
                    fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
                )
                BotonPrincipal("Seguir jugando") { menu = false }
                BotonSecundario("Levantarme de la mesa", alInicio)
            }
            saludar -> Letrero(onFuera = { saludar = false }) {
                Text("Decir algo", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                FRASES.withIndex().chunked(2).forEach { fila ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        fila.forEach { (i, f) -> Box(Modifier.weight(1f)) { BotonSecundario(f) { saludar = false; sesion.saludar(i) } } }
                    }
                }
                BotonPrincipal("Cerrar") { saludar = false }
            }
            verJugadas -> Letrero(onFuera = { verJugadas = false }) {
                Text("Jugadas de esta mano", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Desplazable {
                    if (sesion.bitacora.isEmpty()) Text("Todavía nadie juega.", fontSize = 14.sp, color = Col.TextoSuave)
                    sesion.bitacora.reversed().forEach { Text("${nombre(sesion, it.lugar)}: ${it.texto}", fontSize = 14.sp, color = Col.TextoSuave) }
                }
                BotonPrincipal("Cerrar") { verJugadas = false }
            }
            e.resultado != null -> if (verFin) FinMano(sesion, e, alInicio)
            !sesion.anfitrion && !sesion.conectado -> SinMesa(
                sesion, prep, if (sesion.duenioSalio) "${sesion.duenio} guardó y quitó la mesa" else "Sin conexión con ${sesion.duenio}", alInicio,
            )
            sesion.anfitrion && faltan.isNotEmpty() && !esperar -> {
                val segundos = segundosAqui()
                val uno = faltan.size == 1
                Letrero {
                    Text("📡", fontSize = 42.sp)
                    Text(
                        if (faltan.all { sesion.sentados[it].falta == 2 }) "$nombresFaltan se ${if (uno) "levantó" else "levantaron"} de la mesa"
                        else "Falta que se ${if (uno) "conecte" else "conecten"} $nombresFaltan",
                        fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    )
                    Text("Nadie pierde sus fichas. Si ${if (uno) "regresa, recupera su lugar" else "regresan, recuperan su lugar"}.", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
                    Text(reloj(segundos), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Col.Oro)
                    BotonPrincipal("Esperar a $nombresFaltan") { esperar = true }
                    BotonSecundario("🤖 Que juegue la compu") { sesion.ponerCompu() }
                    BotonSecundario("💾 Guardar y seguir otro día", alInicio)
                    AvisoBluetooth(prep.estadoBt, prep::arreglarBt)
                }
            }
        }
    }
}

private fun juntar(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " y " + l.last()

private fun nombre(sesion: SesionDomino, j: Int) = if (j == 0) "Tú" else sesion.sentados.getOrNull(j)?.nombre ?: ""
private fun cara(s: Sentado, j: Int) = if (s.compu) "🤖" else if (j == 0) "🙂" else "🧑"
private fun nombreEquipo(sesion: SesionDomino, e: EstadoDomino, t: Int) =
    if (e.modo == Modo.PAREJAS) listOf("Ustedes", "Ellos")[t] else "${cara(sesion.sentados[t], t)} ${nombre(sesion, t)}"

private fun estado(sesion: SesionDomino, e: EstadoDomino, eligiendo: Boolean, faltan: String): String = when {
    e.resultado != null -> "Fin de la mano"
    faltan.isNotEmpty() -> "La mesa espera a $faltan"
    e.turno != 0 -> "Turno de ${nombre(sesion, e.turno)}"
    !sesion.miTurno -> "Un momento…"
    e.cadena.isEmpty() && e.salida != null -> "Tú sales: pon la ${e.salida.a}-${e.salida.b}"
    eligiendo -> "Toca el lugar dorado donde la quieres"
    ReglasDomino.puedeRobar(e) -> "No tienes: roba"
    ReglasDomino.puedePasar(e) -> "No tienes: pasa"
    else -> "Tu turno: toca una ficha"
}

/** Puntos de cada jugador (o de cada pareja). */
@Composable
private fun Marcador(sesion: SesionDomino, e: EstadoDomino) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        e.puntos.forEachIndexed { t, p ->
            Column(
                Modifier.weight(1f).background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(10.dp)).padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(nombreEquipo(sesion, e, t), fontSize = 12.sp, color = Col.Crema, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (e.meta > 0) "$p / ${e.meta}" else "$p", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Col.Oro)
            }
        }
    }
}

@Composable
private fun Burbuja(texto: String, tam: Int = 12) {
    Text(
        texto, Modifier.background(Col.Crema, RoundedCornerShape(9.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
        fontSize = tam.sp, fontWeight = FontWeight.Bold, color = Col.TextoOscuro, maxLines = 1,
    )
}

/** Lo que dice el globo de un jugador, o null si no dice nada. */
private fun globo(sesion: SesionDomino, e: EstadoDomino, j: Int): String? = when {
    sesion.sentados[j].falta != 0 -> "📡 Falta"
    sesion.dichos[j] != null -> sesion.dichos[j]
    e.turno == j && e.resultado == null && !e.avisos[j].startsWith("Robó") -> "…"
    else -> e.avisos[j].ifEmpty { null }
}

/** Jugador de enfrente. */
@Composable
private fun DeFrente(sesion: SesionDomino, e: EstadoDomino, j: Int) {
    val s = sesion.sentados[j]
    val compa = e.modo == Modo.PAREJAS
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).alpha(if (s.falta != 0) 0.6f else 1f),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Avatar(cara(s, j), e.turno == j && e.resultado == null)
        Column(Modifier.weight(1f)) {
            Text(s.nombre + if (compa) " · tu compa" else "", fontSize = 13.sp, color = Col.Crema, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.padding(top = 2.dp)) {
                repeat(minOf(e.manos[j].size, 12)) { DorsoFicha(7.dp, true, if (compa) DorsoCompa else DorsoRival) }
            }
        }
        globo(sesion, e, j)?.let { Burbuja(it) }
        Text("${e.manos[j].size} fichas", fontSize = 12.sp, color = Col.TextoTenue)
    }
}

/** Jugador a un lado de la mesa. */
@Composable
private fun DeLado(sesion: SesionDomino, e: EstadoDomino, j: Int, modifier: Modifier) {
    val s = sesion.sentados[j]
    Column(
        modifier.width(60.dp).alpha(if (s.falta != 0) 0.6f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        globo(sesion, e, j)?.let { Burbuja(it, 9) }
        Avatar(cara(s, j), e.turno == j && e.resultado == null, 34.dp)
        Text(s.nombre, fontSize = 11.sp, color = Col.Crema, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
        repeat(minOf(e.manos[j].size, 7)) { DorsoFicha(8.dp, false, DorsoRival) }
        Text("${e.manos[j].size}", fontSize = 11.sp, color = Col.Crema)
    }
}

/** Contenido que se desplaza si no cabe en el letrero. */
@Composable
private fun Desplazable(contenido: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = contenido,
    )
}

/** Fin de la mano o de la partida, con las fichas que le quedaron a cada quien. */
@Composable
private fun FinMano(sesion: SesionDomino, e: EstadoDomino, alInicio: () -> Unit) {
    val r = e.resultado ?: return
    val parejas = e.modo == Modo.PAREJAS
    val campeon = e.ganadorPartida
    val quien = when { r.ganador < 0 -> "Nadie"; parejas -> listOf("Ustedes", "Ellos")[r.ganador]; else -> nombre(sesion, r.ganador) }
    Letrero {
        Text(if (campeon != null && campeon >= 0) "🏆" else if (r.tranque) "🔒" else "🎉", fontSize = 40.sp)
        Text(
            when {
                campeon == -1 -> "¡Empate!"
                campeon == 0 -> if (parejas) "¡Ganaron la partida!" else "¡Ganaste la partida!"
                campeon != null -> if (parejas) "Ellos ganaron la partida" else "${nombre(sesion, campeon)} ganó la partida"
                r.tranque -> "Tranque: ya nadie puede"
                r.cerro == 0 -> "¡Dominó!"
                else -> "${nombre(sesion, r.cerro)} dominó"
            }, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Text(
            when {
                r.ganador < 0 -> "Quedaron iguales: nadie suma puntos."
                parejas -> "$quien se llevan ${r.puntos} puntos"
                r.ganador == 0 -> "Te llevas ${r.puntos} puntos"
                else -> "$quien se lleva ${r.puntos} puntos"
            }, fontSize = 15.sp, color = Col.Oro, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Desplazable {
            e.manos.forEachIndexed { j, m ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${cara(sesion.sentados[j], j)} ${nombre(sesion, j)}", Modifier.width(88.dp), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (m.isEmpty()) Text("sin fichas", fontSize = 12.sp, color = Col.TextoTenue)
                        m.forEach { FichaVista(it.a, it.b, 10.dp, false) }
                    }
                    Text("${m.sumOf { it.puntos }}", fontSize = 13.sp, color = Col.TextoSuave)
                }
            }
            Spacer(Modifier.height(4.dp))
            e.puntos.forEachIndexed { t, p ->
                Row(Modifier.fillMaxWidth()) {
                    Text(nombreEquipo(sesion, e, t), Modifier.weight(1f), fontSize = 15.sp, color = if (t == r.ganador) Col.Oro else Col.Crema)
                    Text("$p${if (e.meta > 0) " / ${e.meta}" else ""}", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        when {
            !sesion.anfitrion && !sesion.conectado -> Text(
                "⚠️ " + if (sesion.duenioSalio) "${sesion.duenio} quitó la mesa" else "Sin conexión con ${sesion.duenio}",
                fontSize = 14.sp, color = Alerta, textAlign = TextAlign.Center,
            )
            !sesion.anfitrion -> Text("Esperando a que ${sesion.duenio} reparta…", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
            campeon != null -> BotonPrincipal("Otra partida") { sesion.otraPartida() }
            else -> BotonPrincipal("Siguiente mano") { sesion.siguienteMano() }
        }
        if (campeon != null || (!sesion.anfitrion && !sesion.conectado)) BotonSecundario("Salir al inicio", alInicio)
    }
}
