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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobremesa.juegos.Preferencias
import com.sobremesa.juegos.ajedrez.Etiqueta
import com.sobremesa.juegos.conquian.EstadoConquian
import com.sobremesa.juegos.conquian.FaseConquian
import com.sobremesa.juegos.conquian.FinMano
import com.sobremesa.juegos.conquian.Interruptor
import com.sobremesa.juegos.conquian.LocalCaras
import com.sobremesa.juegos.conquian.LocalNombres
import com.sobremesa.juegos.conquian.SonarCartas
import com.sobremesa.juegos.conquian.TableroConquian
import com.sobremesa.juegos.conquian.rememberReparto
import com.sobremesa.juegos.rememberSonidos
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

private val Rojo = Color(0xFFFF9C8E)

/** Todo lo de "Conquián con gente cerca": menú, sala, búsqueda y partida. */
@Composable
fun ConquianCercaPantalla(prefs: Preferencias, alAtras: () -> Unit, alInicio: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val red = remember { RedAndroid(ctx, JuegoCerca.CONQUIAN) }
    val sesion = remember {
        val principal = Handler(Looper.getMainLooper())
        SesionConquian(
            red,
            despachar = { principal.post(it) },
            programar = { ms, f -> principal.postDelayed(f, ms) },
            guardar = prefs::guardarConquianCerca,
        )
    }
    DisposableEffect(Unit) { onDispose { sesion.salir() } }

    // Mientras se espera o se juega, la pantalla no se apaga (se cortaría la conexión)
    val pantalla = LocalView.current
    val despierta = sesion.fase != FaseDomino.MENU && sesion.vista?.terminada != true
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
                alPoner = { prep.preparar { sesion.crearMesa(prefs.nombre, prefs.conquianMeta, prefs.conquianCambio, prefs.conquianReloj) } },
                alSentarme = { prep.preparar { sesion.buscarMesas(prefs.nombre) } },
                alSeguir = { g -> prep.preparar { sesion.seguirGuardada(prefs.nombre, g) } },
            )
            FaseDomino.SALA -> Sala(sesion, prep)
            FaseDomino.BUSCANDO, FaseDomino.CONECTANDO -> Mesas(sesion, prep)
            FaseDomino.JUGANDO -> {
                val e = sesion.vista
                if (e == null) {
                    BackHandler { sesion.salir() }
                    SinMesa(sesion, prep, "Buscando la mesa de ${sesion.duenio}", alInicio)
                } else Partida(prefs, sesion, e, prep, alInicio)
            }
        }
        prep.Ventana()
    }
}

// ------------------------------- MENÚ -------------------------------

@Composable
private fun Menu(
    prefs: Preferencias, alAtras: () -> Unit, alNombre: () -> Unit,
    alPoner: () -> Unit, alSentarme: () -> Unit, alSeguir: (GuardadaConquian) -> Unit,
) {
    var confirmar by remember { mutableStateOf<(() -> Unit)?>(null) }
    val guardada = prefs.conquianCerca
    fun nueva(accion: () -> Unit) { if (guardada == null) accion() else confirmar = accion }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Conquián con gente cerca", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
                Text(
                    "De 2 a 4 personas, cada quien con sus cartas en su teléfono. Una pone la mesa y las demás se sientan.",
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
                        if (guardada.anfitrion) "Tú pones la mesa. Los demás también tocan Seguir" else "Recuperas tu lugar y tus cartas", true,
                    ) { alSeguir(guardada) }
                    Spacer(Modifier.height(10.dp))
                }
                Opcion("🪑", "Poner la mesa", "Tu teléfono baraja y esperas a los demás", guardada == null) { nueva(alPoner) }
                Spacer(Modifier.height(10.dp))
                Opcion("🔎", "Sentarme en una mesa", "Busca las mesas de Conquián que hay cerca", false) { nueva(alSentarme) }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Via("📶", "Mismo Wi-Fi", "o zona Wi-Fi del celular", Modifier.weight(1f))
                    Via("🔵", "Bluetooth", "a unos 10 metros, Android 12 o más", Modifier.weight(1f))
                }
                Nota("🔒 No usa internet ni servidores. Cada teléfono recibe solo sus cartas, nunca las de los demás. Todos necesitan la misma versión de Sobremesa.")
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
private fun Sala(sesion: SesionConquian, prep: Preparativos) {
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
                        hay == 1 -> "Esperando a los demás… Que abran Conquián → Jugar con gente cerca → Sentarme y elijan “Mesa de ${sesion.duenio}”"
                        hay < 4 -> "Ya pueden empezar $hay. Toca una silla libre si quieren sumar a la compu."
                        else -> "¡Mesa llena! Ya pueden empezar."
                    }, 14, if (sesion.aviso != null) Col.Oro else Col.TextoSuave,
                )
                if (soyDuenio) {
                    Etiqueta("Meta")
                    Selector(listOf("Una mano", "Ganar 3 manos"), if (sesion.meta == 1) 0 else 1) { sesion.cambiarMeta(if (it == 0) 1 else 3) }
                    Etiqueta("Reglas de la casa")
                    Interruptor("Cambio al empezar", "Todos pasan una carta que no quieran al de su derecha", sesion.cambio, sesion::cambiarCambio)
                    Interruptor("Con reloj", "10 segundos para sacar del mazo, decidir y reclamar", sesion.conReloj, sesion::cambiarReloj)
                } else {
                    Centrado(
                        listOfNotNull(
                            if (sesion.meta == 1) "Una mano" else "Ganar 3 manos",
                            "Con cambio".takeIf { sesion.cambio }, "Con reloj".takeIf { sesion.conReloj },
                        ).joinToString(" · "), 15, Col.Oro, true,
                    )
                }
                Nota(
                    if (hay == 4) "Con 4, tres empiezan y el cuarto espera sin cartas: cuando se juntan 8 en la basura, esas son suyas."
                    else "8 cartas cada quien. Gana quien baje 9.",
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
private fun Sillas(sesion: SesionConquian, alTocar: (Int) -> Unit) {
    Box(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(290.dp)) {
        Box(
            Modifier.align(Alignment.Center).size(130.dp).shadow(12.dp, RoundedCornerShape(20.dp))
                .background(Col.MaderaClara, RoundedCornerShape(20.dp)).padding(6.dp).fieltro(TELAS[0], RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) { Text("Conquián", fontSize = 15.sp, color = Col.Crema, fontWeight = FontWeight.Bold) }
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
                        .border(3.dp, if (s == null) Col.TextoTenue.copy(alpha = 0.5f) else Col.MaderaClara, CircleShape),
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
private fun Mesas(sesion: SesionConquian, prep: Preparativos) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Mesas de Conquián cerca", izquierda = { BotonRedondo("←", "Atrás") { sesion.salir() } })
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
                    val d = MesaConquian.deNumero(m.color)
                    val vieja = m.version != VERSION_CONQUIAN
                    val abierta = !vieja && !d.jugando && d.sentados < 4
                    Row(
                        Modifier
                            .padding(bottom = 10.dp).fillMaxWidth().alpha(if (abierta) 1f else 0.5f)
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                            .clickable(enabled = abierta) { sesion.sentarme(m) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text("🂠", fontSize = 30.sp)
                        Column(Modifier.weight(1f)) {
                            Text("Mesa de ${m.nombre}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (vieja) Text("Tiene otra versión de Sobremesa", fontSize = 12.sp, color = Col.TextoTenue)
                            else {
                                Text(if (d.meta == 1) "Una mano" else "Ganar 3 manos", fontSize = 12.sp, color = Col.TextoTenue)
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

@Composable
private fun SinMesa(sesion: SesionConquian, prep: Preparativos, titulo: String, alInicio: () -> Unit) {
    val segundos = segundosAqui()
    Letrero {
        Text("📡", fontSize = 42.sp)
        Text(titulo, fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(
            "Tu lugar y tus cartas siguen guardados. Se conecta solo cuando ${sesion.duenio} tenga la mesa puesta.",
            fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
        )
        Text(reloj(segundos), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Col.Oro)
        sesion.aviso?.let { Text(it, fontSize = 13.sp, color = Rojo, textAlign = TextAlign.Center) }
        AvisoBluetooth(prep.estadoBt, prep::arreglarBt)
        BotonSecundario("Guardar y salir", alInicio)
    }
}

@Composable
private fun segundosAqui(): Int {
    var s by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1_000); s++ } }
    return s
}

// ------------------------------- PARTIDA -------------------------------

private fun juntar(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " y " + l.last()

@Composable
private fun Partida(prefs: Preferencias, sesion: SesionConquian, e: EstadoConquian, prep: Preparativos, alInicio: () -> Unit) {
    val sonidos = rememberSonidos()
    var menu by remember { mutableStateOf(false) }
    var saludar by remember { mutableStateOf(false) }
    var esperar by remember { mutableStateOf(false) }
    val faltan = sesion.sentados.indices.filter { sesion.sentados[it].falta != 0 }
    val nombresFaltan = juntar(faltan.map { sesion.sentados[it].nombre })
    val vistas = rememberReparto(e, prefs, sonidos)
    SonarCartas(e, prefs, sonidos)
    LaunchedEffect(faltan) { esperar = false }

    // Nombre y cara de cada lugar; lo que dice cada quien sale junto a su nombre
    val nombres = sesion.sentados.mapIndexed { j, s ->
        val dicho = sesion.dichos[j]
        val base = if (j == 0) "Tú" else s.nombre
        when {
            s.falta != 0 -> "$base 📡"
            dicho != null -> "$base: $dicho"
            else -> base
        }
    } + List(4) { "" }
    val caras = sesion.sentados.mapIndexed { j, s -> if (s.compu) "🤖" else if (j == 0) "🙂" else "🧑" } + List(4) { "🧑" }
    val mal = faltan.isNotEmpty() || (!sesion.anfitrion && !sesion.conectado)

    CompositionLocalProvider(LocalNombres provides nombres, LocalCaras provides caras) {
        TableroConquian(
            e, prefs, vistas,
            titulo = "Conquián con ${e.jugadores}",
            puedeJugar = sesion.puedoJugar && !menu, relojManda = true,
            hacer = sesion::hacer, alMenu = { menu = true },
            alAtras = { if (saludar) saludar = false else menu = !menu },
            yaCambie = 0 in sesion.cambiaron,
            conexion = {
                Text(
                    if (faltan.isNotEmpty()) "⚠️" else if (mal) "⚠️ Sin conexión" else if (sesion.anfitrion || sesion.porWifi) "📶" else "🔵",
                    Modifier.clickable(enabled = esperar) { esperar = false },
                    fontSize = 12.sp, color = if (mal) Rojo else Verde,
                )
            },
            extra = "💬 Decir" to { saludar = true },
            fin = {
                FinMano(e) {
                    when {
                        !sesion.anfitrion && !sesion.conectado -> Text(
                            "⚠️ " + if (sesion.duenioSalio) "${sesion.duenio} quitó la mesa" else "Sin conexión con ${sesion.duenio}",
                            fontSize = 14.sp, color = Rojo, textAlign = TextAlign.Center,
                        )
                        !sesion.anfitrion -> Text("Esperando a que ${sesion.duenio} reparta…", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
                        e.terminada -> BotonPrincipal("Otra partida") { sesion.otraPartida() }
                        else -> BotonPrincipal("Siguiente mano") { sesion.siguienteMano() }
                    }
                    if (e.terminada || (!sesion.anfitrion && !sesion.conectado)) BotonSecundario("Salir al inicio", alInicio)
                }
            },
        ) {
            when {
                menu -> Letrero(onFuera = { menu = false }) {
                    Text("Pausa", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (sesion.anfitrion) "Los demás siguen en la mesa. Si te levantas, se quita la mesa y la partida queda guardada para seguirla otro día."
                        else "Los demás siguen en la mesa. Si te levantas, ${sesion.duenio} decide si la compu juega por ti o guardan la partida.",
                        fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
                    )
                    BotonPrincipal("Seguir jugando") { menu = false }
                    BotonSecundario(if (prefs.sonidos) "🔊 Sonidos: sí" else "🔇 Sonidos: no") { prefs.cambiarSonidos(!prefs.sonidos) }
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
                        Text("Nadie pierde sus cartas. Si ${if (uno) "regresa, recupera su lugar" else "regresan, recuperan su lugar"}.", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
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
}
