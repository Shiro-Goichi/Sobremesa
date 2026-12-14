package com.sobremesa.juegos.cerca

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobremesa.juegos.Preferencias
import com.sobremesa.juegos.ajedrez.ALFIL
import com.sobremesa.juegos.ajedrez.CABALLO
import com.sobremesa.juegos.ajedrez.DAMA
import com.sobremesa.juegos.ajedrez.Herramienta
import com.sobremesa.juegos.ajedrez.JuegoAjedrez
import com.sobremesa.juegos.ajedrez.Mov
import com.sobremesa.juegos.ajedrez.PiezaSuelta
import com.sobremesa.juegos.ajedrez.ReglasAjedrez
import com.sobremesa.juegos.ajedrez.TORRE
import com.sobremesa.juegos.ajedrez.TableroAjedrez
import com.sobremesa.juegos.ajedrez.comidas
import com.sobremesa.juegos.ui.Barra
import com.sobremesa.juegos.ui.Boton3D
import com.sobremesa.juegos.ui.BotonPrincipal
import com.sobremesa.juegos.ui.BotonRedondo
import com.sobremesa.juegos.ui.BotonSecundario
import com.sobremesa.juegos.ui.Col
import com.sobremesa.juegos.ui.Letrero
import com.sobremesa.juegos.ui.RellenoCrema
import com.sobremesa.juegos.ui.fondoMadera
import com.sobremesa.juegos.ui.reloj
import kotlinx.coroutines.delay

private val Alerta = Color(0xFFFF9C8E)

/** Partida de ajedrez con cada quien en su teléfono. */
@Composable
internal fun PartidaCerca(
    prefs: Preferencias, sesion: SesionCerca, juego: JuegoAjedrez,
    estadoBt: EstadoBluetooth, arreglarBt: () -> Unit, alInicio: () -> Unit,
) {
    val partida = juego.partida
    val pos = juego.pos
    val soyBlancas = partida.jugadorBlancas
    val rival = sesion.rival

    // Al empezar otra partida (juego nuevo) todo esto vuelve a cero
    var elegida by remember(juego) { mutableStateOf<Int?>(null) }
    var coronando by remember(juego) { mutableStateOf<List<Mov>?>(null) }
    var verMesa by remember(juego) { mutableStateOf(false) }
    var confirmarRendirse by remember(juego) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var saludar by remember { mutableStateOf(false) }
    var nota by remember { mutableStateOf<String?>(null) }
    val vibrador = LocalHapticFeedback.current

    BackHandler { if (saludar) saludar = false else menu = !menu }
    LaunchedEffect(nota) { if (nota != null) { delay(2_500); nota = null } }
    LaunchedEffect(sesion.saludo) { if (sesion.saludo != null) { delay(4_000); sesion.saludo = null } }
    LaunchedEffect(juego, juego.terminada, sesion.conectado) {
        while (!juego.terminada && sesion.conectado) { delay(1_000); juego.tick() }
    }
    // Avisa con una vibración cuando el rival movió
    LaunchedEffect(partida.movs.size) {
        if (partida.movs.isNotEmpty() && juego.turnoPersona && prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun mover(m: Mov) {
        sesion.jugar(m)
        elegida = null
        coronando = null
        if (prefs.vibracion) vibrador.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun tocar(c: Int) {
        if (!juego.turnoPersona || !sesion.conectado) return
        // Siempre la posición de ahora (no la que había cuando se dibujó el tablero)
        val p = juego.pos
        val sel = elegida
        if (sel != null) {
            val ms = ReglasAjedrez.legales(p).filter { it.de == sel && it.a == c }
            if (ms.size > 1) { coronando = ms; return }
            if (ms.size == 1) { mover(ms[0]); return }
        }
        val pz = p.t[c]
        elegida = when {
            pz == 0 || (pz > 0) != p.blancas || c == sel -> null
            ReglasAjedrez.legalesDesde(p, c).isEmpty() -> { nota = "Esa pieza no se puede mover ahora"; null }
            else -> c
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Ajedrez con $rival", izquierda = { BotonRedondo("☰", "Menú") { menu = true } })
            Fila(juego, !soyBlancas, "🙂", rival, "${if (soyBlancas) "Negras" else "Blancas"} · en su teléfono") {
                val saludo = sesion.saludo
                when {
                    saludo != null -> Globo(saludo)
                    sesion.conectado -> Text(if (sesion.porWifi) "📶 Conexión lista" else "🔵 Conexión lista", fontSize = 12.sp, color = Verde)
                    else -> Text("⚠️ Sin conexión", fontSize = 12.sp, color = Alerta)
                }
            }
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
                    pos = pos, volteado = !soyBlancas, elegida = elegida,
                    destinos = elegida?.let { ReglasAjedrez.legalesDesde(pos, it) } ?: emptyList(),
                    ultima = juego.ultima, pista = null, alTocar = ::tocar,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                )
            }
            Fila(juego, soyBlancas, "😎", if (juego.turnoPersona) "Tú · tu turno" else "Tú", if (soyBlancas) "Blancas" else "Negras") {}
            Text(
                sesion.aviso ?: nota ?: estado(sesion, juego, elegida != null),
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                textAlign = TextAlign.Center, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                color = if (ReglasAjedrez.enJaque(pos) && !juego.terminada) Alerta else Col.Oro,
            )
            if (partida.movs.isEmpty()) Nota(
                "En red no hay “Deshacer” ni “Pista”, para que sea parejo. Se puede ofrecer tablas o rendirse.",
                Modifier.padding(horizontal = 14.dp),
            )
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (juego.terminada) {
                    Herramienta(
                        "♞", if (sesion.quieroOtra) "Esperando…" else "Otra partida", Modifier.weight(1f),
                        sesion.conectado && !sesion.quieroOtra,
                    ) { sesion.otraPartida() }
                    Herramienta("💬", "Saludar", Modifier.weight(1f), sesion.conectado) { saludar = true }
                    Herramienta("🏠", "Salir", Modifier.weight(1f), onClick = alInicio)
                } else {
                    Herramienta(
                        "🤝", if (sesion.ofreciTablas) "Ofrecidas" else "Ofrecer tablas", Modifier.weight(1f), sesion.puedeOfrecer,
                    ) { sesion.ofrecerTablas() }
                    Herramienta("💬", "Saludar", Modifier.weight(1f), sesion.conectado) { saludar = true }
                    Herramienta("🏳", "Rendirse", Modifier.weight(1f), sesion.conectado) { confirmarRendirse = true }
                }
            }
        }

        val fin = partida.final
        val opciones = coronando
        when {
            menu -> Letrero(onFuera = { menu = false }) {
                Text("Partida con $rival", fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (fin == null) Text(
                    "Si sales, queda guardada en los dos teléfonos para seguirla después.",
                    fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
                )
                BotonPrincipal("Seguir aquí") { menu = false }
                BotonSecundario(if (fin == null) "Guardar y salir" else "Salir al inicio", alInicio)
            }
            saludar -> Letrero(onFuera = { saludar = false }) {
                Text("Saludar a $rival", fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Column(
                    Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SALUDOS.forEachIndexed { i, s -> BotonSecundario(s) { saludar = false; sesion.saludar(i); nota = "Enviaste: $s" } }
                }
            }
            fin != null && !verMesa -> LetreroFinal(sesion, juego, alVer = { verMesa = true }, alInicio = alInicio)
            fin != null -> {}
            !sesion.conectado -> {
                var segundos by remember { mutableIntStateOf(0) }
                LaunchedEffect(Unit) { while (true) { delay(1_000); segundos++ } }
                Letrero {
                    Text("📡", fontSize = 42.sp)
                    Text(
                        if (sesion.rivalSalio) "$rival guardó y salió" else "Sin conexión con $rival",
                        fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    )
                    Text(
                        if (sesion.rivalSalio) "La partida queda guardada en los dos teléfonos para seguirla después."
                        else "Tal vez se apagó su pantalla o se alejó. La partida queda guardada en los dos teléfonos.",
                        fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
                    )
                    Text(reloj(segundos), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Col.Oro)
                    Text(
                        sesion.aviso ?: "Esperando a que regrese… Se conectan solos, no hace falta tocar nada.",
                        fontSize = 12.sp, color = Col.TextoTenue, textAlign = TextAlign.Center,
                    )
                    AvisoBluetooth(estadoBt, arreglarBt)
                    BotonSecundario("Guardar y salir", alInicio)
                }
            }
            sesion.meOfrecenTablas -> Letrero {
                Text("🤝", fontSize = 42.sp)
                Text("$rival ofrece tablas", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Si aceptas, la partida termina empatada.", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
                BotonPrincipal("Aceptar tablas") { sesion.responderTablas(true) }
                BotonSecundario("No, seguir jugando") { sesion.responderTablas(false) }
            }
            opciones != null -> Letrero(onFuera = { coronando = null }) {
                Text("¡Tu peón llegó al final!", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("Elige en qué se convierte:", fontSize = 14.sp, color = Col.TextoSuave)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (tipo in listOf(DAMA, TORRE, ALFIL, CABALLO)) {
                        val m = opciones.first { it.corona == tipo }
                        Boton3D(
                            { mover(m) }, Modifier.weight(1f).heightIn(min = 72.dp),
                            relleno = RellenoCrema, canto = Col.CremaCanto, rellenoInterno = PaddingValues(4.dp),
                        ) { PiezaSuelta(tipo, soyBlancas, 52.dp) }
                    }
                }
            }
            confirmarRendirse -> Letrero(onFuera = { confirmarRendirse = false }) {
                Text("¿Te rindes?", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("Gana $rival.", fontSize = 14.sp, color = Col.TextoSuave)
                BotonPrincipal("Sí, me rindo") { confirmarRendirse = false; elegida = null; sesion.rendirse() }
                BotonSecundario("No, seguir") { confirmarRendirse = false }
            }
        }
    }
}

@Composable
private fun LetreroFinal(sesion: SesionCerca, juego: JuegoAjedrez, alVer: () -> Unit, alInicio: () -> Unit) {
    val fin = juego.partida.final ?: return
    val rival = sesion.rival
    val gane = if (fin.ganador == 0) null else (fin.ganador == 1) == juego.partida.jugadorBlancas
    Letrero {
        Text(when (gane) { true -> "🏆"; null -> "🤝"; else -> "😕" }, fontSize = 48.sp)
        Text(
            when (gane) { true -> "¡Ganaste!"; null -> "Tablas"; else -> "Ganó $rival" },
            fontSize = 23.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        )
        Text(
            if (fin.motivo == SesionCerca.RENDICION) (if (gane == true) "$rival se rindió" else "Te rendiste") else fin.motivo,
            fontSize = 15.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
        )
        Text("${(juego.partida.movs.size + 1) / 2} jugadas · ${reloj(juego.segundos)}", fontSize = 13.sp, color = Col.TextoTenue)
        when {
            !sesion.conectado -> Text("$rival ya no está en la mesa.", fontSize = 13.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
            sesion.quieroOtra -> Text("Esperando a que $rival también quiera otra…", fontSize = 14.sp, color = Col.Oro, textAlign = TextAlign.Center)
            else -> {
                if (sesion.rivalQuiereOtra) Text("¡$rival quiere otra!", fontSize = 14.sp, color = Col.Oro, fontWeight = FontWeight.Bold)
                BotonPrincipal("Otra partida") { sesion.otraPartida() }
            }
        }
        BotonSecundario("Ver cómo terminó", alVer)
        BotonSecundario("Salir al inicio", alInicio)
    }
}

private fun estado(sesion: SesionCerca, juego: JuegoAjedrez, eligiendo: Boolean): String = when {
    juego.terminada -> "Partida terminada"
    !juego.turnoPersona -> "Le toca a ${sesion.rival}"
    ReglasAjedrez.enJaque(juego.pos) -> "¡Jaque! Protege a tu rey"
    eligiendo -> "Toca un punto para mover"
    else -> "Tu turno: toca una pieza"
}

@Composable
private fun Globo(texto: String) {
    Text(
        texto, Modifier.background(Col.Crema, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
        fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Col.TextoOscuro,
    )
}

/** Nombre, color y piezas comidas de un bando, con algo a la derecha (conexión o saludo). */
@Composable
private fun Fila(juego: JuegoAjedrez, blancas: Boolean, emoji: String, nombre: String, detalle: String, derecha: @Composable () -> Unit) {
    val pos = juego.pos
    val juega = !juego.terminada && pos.blancas == blancas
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
        ) { Text(emoji, fontSize = 17.sp) }
        Column(Modifier.weight(1f)) {
            Text(
                nombre, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (juega) Col.Oro else Col.Crema,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(detalle, fontSize = 11.sp, color = Col.TextoTenue, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            derecha()
            Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) { faltan.forEach { PiezaSuelta(it, !blancas, 18.dp) } }
        }
    }
}
