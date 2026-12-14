package com.sobremesa.juegos.cerca

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.sobremesa.juegos.Preferencias
import com.sobremesa.juegos.ajedrez.CABALLO
import com.sobremesa.juegos.ajedrez.Etiqueta
import com.sobremesa.juegos.ajedrez.PiezaSuelta
import com.sobremesa.juegos.ui.Barra
import com.sobremesa.juegos.ui.Boton3D
import com.sobremesa.juegos.ui.BotonPrincipal
import com.sobremesa.juegos.ui.BotonRedondo
import com.sobremesa.juegos.ui.BotonSecundario
import com.sobremesa.juegos.ui.Col
import com.sobremesa.juegos.ui.Letrero
import com.sobremesa.juegos.ui.RellenoCoral
import com.sobremesa.juegos.ui.Selector
import kotlinx.coroutines.delay

private val RellenoAzul = Brush.verticalGradient(listOf(Color(0xFF3A9BD8), Color(0xFF1C5E94)))
private val CantoAzul = Color(0xFF123F66)
internal val Verde = Color(0xFF7FD6A0)

/** Todo lo de "Jugar cerca": menú, mesa, búsqueda y partida (según la fase de la sesión). */
@Composable
fun CercaPantalla(prefs: Preferencias, alAtras: () -> Unit, alInicio: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val red = remember { RedAndroid(ctx) }
    val sesion = remember {
        val principal = Handler(Looper.getMainLooper())
        SesionCerca(
            red,
            despachar = { principal.post(it) },
            programar = { ms, f -> principal.postDelayed(f, ms) },
            guardar = prefs::guardarCerca,
        )
    }
    DisposableEffect(Unit) { onDispose { sesion.salir() } }

    // Mientras se espera o se juega, la pantalla no se apaga (se cortaría la conexión)
    val vista = LocalView.current
    val despierta = sesion.fase != Fase.MENU && sesion.juego?.terminada != true
    DisposableEffect(despierta) {
        vista.keepScreenOn = despierta
        onDispose { vista.keepScreenOn = false }
    }

    // ---------- Permiso y encendido de Bluetooth ----------
    var estadoBt by remember { mutableStateOf(red.estadoBluetooth()) }
    val ciclo by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(ciclo) {
        if (!ciclo.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        // Al volver a la app, tal vez ya se prendió o se apagó
        val ahora = red.estadoBluetooth()
        if (ahora != estadoBt) { estadoBt = ahora; sesion.reiniciarRed() }
    }
    var pendiente by remember { mutableStateOf<(() -> Unit)?>(null) }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        estadoBt = red.estadoBluetooth()
        // Con permiso o sin él se sigue: sin Bluetooth queda el Wi-Fi
        val hacer = pendiente
        pendiente = null
        if (hacer != null) hacer() else sesion.reiniciarRed()
    }
    val encender = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) { estadoBt = red.estadoBluetooth(); sesion.reiniciarRed() }
    }
    fun arreglarBt() {
        when (red.estadoBluetooth()) {
            EstadoBluetooth.SIN_PERMISO -> pedirPermiso.launch(PERMISOS_BLUETOOTH)
            EstadoBluetooth.APAGADO -> runCatching { encender.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            else -> {}
        }
    }

    // ---------- Nombre ----------
    var editarNombre by remember { mutableStateOf(false) }
    var trasNombre by remember { mutableStateOf<(() -> Unit)?>(null) }
    var yaPedi by remember { mutableStateOf(false) }

    /** Antes de conectarse: que haya nombre, y pedir el permiso de Bluetooth una vez. */
    fun preparar(accion: () -> Unit) {
        val conPermiso: () -> Unit = {
            if (red.estadoBluetooth() == EstadoBluetooth.SIN_PERMISO && !yaPedi) {
                yaPedi = true
                pendiente = accion
                pedirPermiso.launch(PERMISOS_BLUETOOTH)
            } else accion()
        }
        if (prefs.nombre.isEmpty()) { trasNombre = conPermiso; editarNombre = true } else conPermiso()
    }

    BackHandler(enabled = sesion.fase != Fase.JUGANDO) {
        when {
            editarNombre -> { editarNombre = false; trasNombre = null }
            sesion.fase == Fase.MENU -> alAtras()
            sesion.fase == Fase.CONECTANDO -> sesion.cancelarUnion()
            sesion.fase == Fase.SOLICITUD -> sesion.rechazar()
            else -> sesion.salir()
        }
    }
    LaunchedEffect(sesion.aviso) { if (sesion.aviso != null) { delay(4_000); sesion.aviso = null } }

    Box(Modifier.fillMaxSize()) {
        when (sesion.fase) {
            Fase.MENU -> MenuCerca(
                prefs, alAtras,
                alNombre = { editarNombre = true },
                alCrear = { preparar { sesion.crearMesa(prefs.nombre, prefs.ajedrezColor) } },
                alUnirme = { preparar { sesion.buscarMesas(prefs.nombre) } },
                alSeguir = { g -> preparar { sesion.seguirGuardada(prefs.nombre, g) } },
            )
            Fase.ESPERANDO, Fase.SOLICITUD -> MesaCreada(prefs, sesion, estadoBt, ::arreglarBt)
            Fase.BUSCANDO, Fase.CONECTANDO -> MesasCerca(sesion, estadoBt, ::arreglarBt)
            Fase.JUGANDO -> sesion.juego?.let { PartidaCerca(prefs, sesion, it, estadoBt, ::arreglarBt, alInicio) }
        }
        if (editarNombre) EditarNombre(
            prefs.nombre,
            alCerrar = { editarNombre = false; trasNombre = null },
            alListo = { n ->
                prefs.cambiarNombre(n)
                editarNombre = false
                val hacer = trasNombre
                trasNombre = null
                if (prefs.nombre.isNotEmpty()) hacer?.invoke()
            },
        )
    }
}

// ------------------------------- MENÚ -------------------------------

@Composable
private fun MenuCerca(
    prefs: Preferencias, alAtras: () -> Unit, alNombre: () -> Unit,
    alCrear: () -> Unit, alUnirme: () -> Unit, alSeguir: (GuardadaCerca) -> Unit,
) {
    var confirmar by remember { mutableStateOf<(() -> Unit)?>(null) }
    val guardada = prefs.partidaCerca
    // Empezar otra borra la que estaba guardada: mejor avisar
    fun nueva(accion: () -> Unit) { if (guardada == null) accion() else confirmar = accion }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Ajedrez con alguien cerca", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
                Text(
                    "Cada quien juega desde su teléfono. Se encuentran solos si están en el mismo Wi-Fi o cerca por Bluetooth.",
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
                    Text(
                        if (prefs.nombre.isEmpty()) "🙂 Elige tu nombre" else "🙂 Mesa de ${prefs.nombre}",
                        Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    )
                    Text("✏️ Cambiar", fontSize = 13.sp, color = Col.Oro)
                }
                Spacer(Modifier.height(14.dp))
                if (guardada != null) {
                    Opcion(
                        "▶️", "Seguir con ${guardada.rival}",
                        "Partida guardada · ${(guardada.partida.movs.size + 1) / 2} jugadas. Los dos deben tocar Seguir", true,
                    ) { alSeguir(guardada) }
                    Spacer(Modifier.height(10.dp))
                }
                Opcion("🪑", "Crear mesa", "Tu teléfono pone el juego y esperas a alguien", guardada == null) { nueva(alCrear) }
                Spacer(Modifier.height(10.dp))
                Opcion("🔎", "Unirme a una mesa", "Busca las mesas que hay cerca", false) { nueva(alUnirme) }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Via("📶", "Mismo Wi-Fi", "o zona Wi-Fi del celular", Modifier.weight(1f))
                    Via("🔵", "Bluetooth", "a unos 10 metros, Android 12 o más", Modifier.weight(1f))
                }
                Nota("🔒 No usa internet ni servidores. Nada sale de los dos teléfonos. Los dos necesitan la misma versión de Sobremesa.")
                Spacer(Modifier.height(20.dp))
            }
        }
        confirmar?.let { hacer ->
            Letrero(onFuera = { confirmar = null }) {
                Text("¿Empezar otra?", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Si juegas una nueva, se borra la partida guardada con ${guardada?.rival ?: ""}.",
                    fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
                )
                BotonPrincipal("Sí, otra") { confirmar = null; hacer() }
                BotonSecundario("No, dejarla") { confirmar = null }
            }
        }
    }
}

@Composable
private fun Opcion(icono: String, titulo: String, detalle: String, coral: Boolean, onClick: () -> Unit) {
    Boton3D(
        onClick, Modifier.fillMaxWidth().heightIn(min = 72.dp),
        relleno = if (coral) RellenoCoral else RellenoAzul, canto = if (coral) Col.CoralCanto else CantoAzul,
        alineacion = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(icono, fontSize = 28.sp)
            Column {
                Text(titulo, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text(detalle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f), lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun Via(icono: String, titulo: String, detalle: String, modifier: Modifier) {
    Column(
        modifier.background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(12.dp)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icono, fontSize = 22.sp)
        Text(titulo, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Col.TextoSuave)
        Text(detalle, fontSize = 11.sp, color = Col.TextoTenue, textAlign = TextAlign.Center, lineHeight = 14.sp)
    }
}

@Composable
internal fun Nota(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        modifier.padding(top = 12.dp).fillMaxWidth().background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(10.dp)).padding(10.dp),
        fontSize = 12.sp, color = Col.TextoTenue, lineHeight = 17.sp,
    )
}

@Composable
private fun EditarNombre(actual: String, alCerrar: () -> Unit, alListo: (String) -> Unit) {
    var texto by remember { mutableStateOf(actual) }
    Box(Modifier.fillMaxSize().imePadding()) {
        Letrero(onFuera = alCerrar) {
            Text("¿Cómo te llamas?", fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text("Solo lo ve quien juega cerca de ti. Puede ser un apodo.", fontSize = 13.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
            BasicTextField(
                texto, { if (it.length <= LARGO_NOMBRE) texto = it },
                Modifier.fillMaxWidth().background(Col.Crema, RoundedCornerShape(12.dp)).padding(14.dp),
                singleLine = true,
                textStyle = TextStyle(color = Col.TextoOscuro, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                cursorBrush = SolidColor(Col.CoralOscuro),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            if (limpiarNombre(texto).isNotEmpty()) BotonPrincipal("Listo") { alListo(texto) }
            BotonSecundario("Cancelar", alCerrar)
        }
    }
}

// ------------------------------- MI MESA -------------------------------

@Composable
private fun MesaCreada(prefs: Preferencias, sesion: SesionCerca, estadoBt: EstadoBluetooth, arreglarBt: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Tu mesa de ajedrez", izquierda = { BotonRedondo("←", "Atrás") { sesion.salir() } })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
                Etiqueta("Tus piezas")
                Selector(listOf("♔ Blancas", "♚ Negras", "🎲 Al azar"), prefs.ajedrezColor) {
                    prefs.cambiarAjedrezColor(it)
                    sesion.cambiarColor(it)
                }
                Radar()
                Centrado(sesion.aviso ?: "Esperando a alguien…", 19, Col.Crema, true)
                Centrado("Dile a la otra persona que abra Sobremesa, toque Ajedrez → Jugar con alguien cerca → Unirme y elija", 13, Col.TextoSuave)
                Centrado("“Mesa de ${prefs.nombre}”", 15, Col.Oro, true)
                AvisoBluetooth(estadoBt, arreglarBt)
                Spacer(Modifier.height(20.dp))
            }
        }
        if (sesion.fase == Fase.SOLICITUD) Letrero {
            Text("🙋", fontSize = 46.sp)
            Text("${sesion.rival} quiere sentarse", fontSize = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(
                if (sesion.tocanBlancas) "Tú llevas blancas, ${sesion.rival} las negras." else "Tú llevas negras, ${sesion.rival} las blancas.",
                fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            BotonPrincipal("Aceptar y jugar") { sesion.aceptar() }
            BotonSecundario("No, gracias") { sesion.rechazar() }
        }
    }
}

@Composable
private fun Centrado(texto: String, tam: Int, color: Color, negrita: Boolean = false) {
    Text(
        texto, Modifier.fillMaxWidth().padding(vertical = 3.dp), textAlign = TextAlign.Center, color = color,
        fontSize = tam.sp, lineHeight = (tam + 6).sp, fontWeight = if (negrita) FontWeight.Bold else FontWeight.Normal,
    )
}

/** Ondas que salen de la mesa mientras se espera. */
@Composable
private fun Radar() {
    val t by rememberInfiniteTransition(label = "radar").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "onda",
    )
    Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(220.dp)) {
            for (i in 0..2) {
                val f = (t + i / 3f) % 1f
                drawCircle(Col.Oro.copy(alpha = (1f - f) * 0.7f), radius = size.width / 2 * (0.3f + 0.7f * f), style = Stroke(2.dp.toPx()))
            }
        }
        Box(
            Modifier.size(76.dp).background(Color(0xFF5A361F), CircleShape).border(3.dp, Col.Oro, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("🪑", fontSize = 34.sp) }
    }
}

/** Si Bluetooth no está listo, dice por qué y ofrece arreglarlo. */
@Composable
internal fun AvisoBluetooth(estado: EstadoBluetooth, arreglar: () -> Unit) {
    if (estado == EstadoBluetooth.LISTO) return
    val (texto, boton) = when (estado) {
        EstadoBluetooth.SIN_PERMISO -> "🔵 Sin el permiso de “Dispositivos cercanos” solo funciona por Wi-Fi." to "Dar permiso"
        EstadoBluetooth.APAGADO -> "🔵 El Bluetooth está apagado: solo funciona por Wi-Fi." to "Encender"
        else -> "🔵 Este teléfono solo puede jugar cerca por Wi-Fi." to null
    }
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(10.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, Modifier.weight(1f), fontSize = 12.sp, color = Col.TextoTenue, lineHeight = 17.sp)
        if (boton != null) Text(boton, Modifier.clickable(onClick = arreglar).padding(10.dp), fontSize = 13.sp, color = Col.Oro, fontWeight = FontWeight.Bold)
    }
}

// ------------------------------- BUSCAR MESA -------------------------------

@Composable
private fun MesasCerca(sesion: SesionCerca, estadoBt: EstadoBluetooth, arreglarBt: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Mesas de ajedrez cerca", izquierda = { BotonRedondo("←", "Atrás") { sesion.salir() } })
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
                        sesion.aviso ?: if (estadoBt == EstadoBluetooth.LISTO) "Buscando por Wi-Fi y Bluetooth…" else "Buscando por Wi-Fi…",
                        fontSize = 14.sp, color = if (sesion.aviso != null) Col.Oro else Col.TextoSuave,
                    )
                }
                sesion.mesas.forEach { m ->
                    Row(
                        Modifier
                            .padding(bottom = 10.dp).fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                            .clickable { sesion.unirme(m) }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // El caballo se ve del color que te tocaría
                        PiezaSuelta(CABALLO, m.color == 1, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text("Mesa de ${m.nombre}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                when {
                                    m.version != VERSION_CERCA -> "Tiene otra versión de Sobremesa"
                                    m.color == 0 -> "Te tocan negras"
                                    m.color == 1 -> "Te tocan blancas"
                                    else -> "Color al azar"
                                },
                                fontSize = 12.sp, color = Col.TextoTenue,
                            )
                        }
                        Text(if (m.wifi) "📶 Wi-Fi" else "🔵 Bluetooth", fontSize = 12.sp, color = Verde)
                    }
                }
                Nota("¿No aparece la mesa? Revisen que estén en el mismo Wi-Fi o acérquense para Bluetooth. Algunos Wi-Fi públicos no dejan que los teléfonos se vean entre sí.")
                AvisoBluetooth(estadoBt, arreglarBt)
                Spacer(Modifier.height(20.dp))
            }
        }
        if (sesion.fase == Fase.CONECTANDO) {
            var segundos by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) { while (true) { delay(1_000); segundos++ } }
            Letrero {
                Text("🪑", fontSize = 42.sp)
                Text("Mesa de ${sesion.rival}", fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (segundos < 3) "Conectando…" else "Esperando respuesta de ${sesion.rival}…",
                    fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center,
                )
                BotonSecundario("Cancelar") { sesion.cancelarUnion() }
            }
        }
    }
}
