package com.sobremesa.juegos.ui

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobremesa.juegos.BuildConfig
import com.sobremesa.juegos.Estadisticas
import com.sobremesa.juegos.Preferencias
import com.sobremesa.juegos.solitario.Carta
import com.sobremesa.juegos.solitario.CartaVista
import com.sobremesa.juegos.solitario.Palo

/** Datos de cada caja de juego en el inicio. */
private class InfoJuego(
    val nombre: String, val emoji: String, val sub: String,
    val claro: Color, val oscuro: Color, val canto: Color, val listo: Boolean,
)

private val JUEGOS = listOf(
    InfoJuego("Solitario", "🃏", "Para ti solo", Color(0xFF2E8FD0), Color(0xFF1C5E94), Color(0xFF123F66), true),
    InfoJuego("Dominó", "🁫", "Compu o gente cerca", Color(0xFF3A3A3A), Color(0xFF161616), Color.Black, true),
    InfoJuego("Ajedrez", "♞", "Compu o 2 personas", Color(0xFFB07A4A), Color(0xFF7A4B2E), Color(0xFF3A200F), true),
    InfoJuego("Lotería", "🌵", "Arte propio", Color(0xFFE0559A), Color(0xFF9B2E6A), Color(0xFF5E1A40), false),
    InfoJuego("Conquián", "🗡️", "Baraja española", Color(0xFFE8A33A), Color(0xFFB06A1A), Color(0xFF6A3E0E), true),
    InfoJuego("Póker", "♠️", "Sin dinero real", Color(0xFF3AA36A), Color(0xFF1E6A42), Color(0xFF0E3A22), false),
)

/** Quita color a lo que dibuja (para juegos que aún no salen). */
private fun Modifier.apagado(): Modifier = drawWithContent {
    val pintura = Paint().apply {
        colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.35f) })
        alpha = 0.85f
    }
    drawIntoCanvas { lienzo ->
        lienzo.saveLayer(Rect(0f, 0f, size.width, size.height), pintura)
        drawContent()
        lienzo.restore()
    }
}

// ------------------------------- INICIO -------------------------------

@Composable
fun InicioPantalla(
    prefs: Preferencias,
    alAbrirSolitario: () -> Unit,
    alSeguirSolitario: () -> Unit,
    alAbrirDomino: () -> Unit,
    alSeguirDomino: () -> Unit,
    alAbrirAjedrez: () -> Unit,
    alSeguirAjedrez: () -> Unit,
    alAbrirConquian: () -> Unit,
    alSeguirConquian: () -> Unit,
    alAjustes: () -> Unit,
    alHistorial: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Barra("Sobremesa", grande = true, derecha = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonRedondo("📊", "Historial", alHistorial)
                BotonRedondo("⚙️", "Ajustes", alAjustes)
            }
        })
        MesitaDeInicio(TELAS[prefs.tela])
        AvisoActualizacion(Modifier.padding(start = 14.dp, end = 14.dp, top = 18.dp))

        // Seguir las partidas guardadas
        prefs.partidaSolitario?.let { p ->
            BotonSeguir("🃏", "Solitario · ${p.movimientos} movimientos · ${reloj(p.segundos)}", alSeguirSolitario)
        }
        prefs.partidaDomino?.let { p ->
            BotonSeguir("🁫", "Dominó · mano ${p.numMano} · ${p.puntos[0]} a ${p.puntos[1]}", alSeguirDomino)
        }
        prefs.partidaAjedrez?.let { p ->
            BotonSeguir("♞", "Ajedrez · ${if (p.modo == com.sobremesa.juegos.ajedrez.CONTRA_COMPU) "contra la compu" else "2 jugadores"} · ${(p.movs.size + 1) / 2} jugadas", alSeguirAjedrez)
        }
        prefs.partidaConquian?.let { p ->
            BotonSeguir("🗡️", "Conquián · mano ${p.numMano} · ${p.bajadas[0].sumOf { it.size }} de 9 abajo", alSeguirConquian)
        }

        // Estante con las cajas de los juegos, de dos en dos
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            JUEGOS.chunked(2).forEach { fila ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    fila.forEach { j -> CajaJuego(j, Modifier.weight(1f)) {
                        when (j.nombre) { "Solitario" -> alAbrirSolitario(); "Dominó" -> alAbrirDomino(); "Ajedrez" -> alAbrirAjedrez(); "Conquián" -> alAbrirConquian() }
                    } }
                }
            }
        }

        Text(
            "☕ Invítame un café",
            Modifier.fillMaxWidth().clickable(onClick = alAjustes).padding(16.dp),
            color = Color(0xFFFFB59E), fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
        )
    }
}

/** Mesita de fieltro inclinada con un abanico de cartas. */
@Composable
private fun MesitaDeInicio(tela: Tela) {
    Box(Modifier.fillMaxWidth().height(200.dp).padding(horizontal = 14.dp)) {
        // La mesa, inclinada hacia atrás para dar profundidad
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    rotationX = 30f
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    cameraDistance = 10f * density
                }
        ) {
            val forma = RoundedCornerShape(22.dp)
            // Grosor de la mesa
            Box(Modifier.matchParentSize().padding(top = 14.dp).shadow(18.dp, forma).background(Col.MaderaOscura, forma))
            // Tablero con orilla de madera y fieltro
            Box(
                Modifier
                    .matchParentSize()
                    .padding(bottom = 14.dp)
                    .background(Col.MaderaClara, forma)
                    .padding(7.dp)
                    .fieltro(tela, RoundedCornerShape(16.dp))
            )
        }
        // Abanico de cartas
        val cartas = listOf(Carta(1, Palo.PICAS, true), Carta(13, Palo.CORAZONES, true), Carta(12, Palo.DIAMANTES, true), Carta(11, Palo.TREBOLES, true))
        val giros = listOf(-18f, -6f, 6f, 18f)
        Box(Modifier.align(Alignment.TopCenter).padding(top = 30.dp)) {
            cartas.forEachIndexed { i, c ->
                CartaVista(
                    c, 44.dp,
                    Modifier
                        .offset(x = (i * 30 - 45).dp, y = if (i == 1 || i == 2) (-6).dp else 0.dp)
                        .rotate(giros[i]),
                )
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Todo gratis, sin anuncios", fontWeight = FontWeight.Bold, fontSize = 15.sp, style = SombraTexto)
            Text("Elige un juego y a jugar", fontSize = 12.sp, color = Col.Crema.copy(alpha = 0.85f))
        }
    }
}

/** Caja de un juego: tiene tapa y grosor, y se hunde al tocarla. */
@Composable
private fun CajaJuego(j: InfoJuego, modifier: Modifier, alTocar: () -> Unit) {
    Boton3D(
        onClick = alTocar,
        modifier = modifier.height(119.dp).then(if (j.listo) Modifier else Modifier.apagado()),
        relleno = Brush.linearGradient(listOf(j.claro, j.oscuro)),
        canto = j.canto,
        grosor = 7.dp,
        habilitado = j.listo,
        rellenoInterno = PaddingValues(0.dp),
    ) {
        Box(Modifier.fillMaxSize()) {
            Text(j.emoji, Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 10.dp), fontSize = 42.sp)
            Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                Text(j.nombre, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White, style = SombraTexto)
                Text(j.sub, fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
            }
            if (!j.listo) {
                Text(
                    "PRONTO",
                    Modifier
                        .offset(x = (-26).dp, y = 14.dp)
                        .rotate(-35f)
                        .background(Color(0xFFF2C14E))
                        .padding(horizontal = 28.dp, vertical = 2.dp),
                    color = Col.TextoOscuro, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
                )
            }
        }
    }
}

// ------------------------------- PREPARAR -------------------------------

@Composable
fun PrepararSolitario(prefs: Preferencias, alAtras: () -> Unit, alAprender: () -> Unit, alJugar: (nueva: Boolean) -> Unit) {
    var verReglas by remember { mutableStateOf(false) }
    val flota = rememberInfiniteTransition(label = "flota")
    val y by flota.animateFloat(0f, -6f, infiniteRepeatable(tween(1500), RepeatMode.Reverse), label = "y")

    Column(Modifier.fillMaxSize()) {
        Barra("Solitario", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
        // Tapa de la caja con el ícono flotando
        Box(
            Modifier
                .padding(horizontal = 14.dp)
                .fillMaxWidth()
                .height(150.dp)
                .shadow(14.dp, RoundedCornerShape(20.dp))
                .fieltro(TELAS[prefs.tela], RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text("🃏", Modifier.graphicsLayer { translationY = y * density; rotationZ = y / 2 }, fontSize = 80.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(
                "Ordena las 52 cartas en las cuatro bases, del As al Rey y por palo. " +
                    "En las columnas se ponen de mayor a menor, alternando rojo y negro.",
                fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 20.sp,
            )
            val est = prefs.estadisticas("solitario")
            if (est.jugadas > 0) {
                Text(
                    "🏆 Ganadas ${est.ganadas} · Perdidas ${est.perdidas} · ${est.porcentaje} %",
                    Modifier.padding(top = 10.dp), fontSize = 13.sp, color = Col.Oro, fontWeight = FontWeight.SemiBold,
                )
            }
            Text("Voltear del mazo", Modifier.padding(top = 16.dp, bottom = 8.dp), fontSize = 13.sp, color = Col.TextoTenue, fontWeight = FontWeight.SemiBold)
            Selector(listOf("1 carta (fácil)", "3 cartas (difícil)"), if (prefs.robar3) 1 else 0) { prefs.cambiarRobar3(it == 1) }

            Spacer(Modifier.height(22.dp))
            if (prefs.partidaSolitario != null) {
                BotonPrincipal("Seguir partida") { alJugar(false) }
                Spacer(Modifier.height(10.dp))
                BotonSecundario("Partida nueva") { alJugar(true) }
            } else {
                BotonPrincipal("Jugar") { alJugar(true) }
            }
            BotonAprender(alAprender)

            Text(
                if (verReglas) "📖 Ocultar reglas" else "📖 Cómo se juega",
                Modifier.fillMaxWidth().clickable { verReglas = !verReglas }.padding(12.dp),
                textAlign = TextAlign.Center, color = Col.TextoSuave, fontSize = 14.sp,
            )
            if (verReglas) {
                Text(
                    "• Toca una carta y se mueve sola al mejor lugar.\n" +
                        "• Toca el mazo para voltear cartas; cuando se acaba, tócalo para volver a empezarlo.\n" +
                        "• Solo un Rey puede ir a una columna vacía.\n" +
                        "• Puedes mover varias cartas juntas si están en orden.\n" +
                        "• Deshacer y Pista te ayudan cuando te atores.\n" +
                        "• Tu partida se guarda sola.",
                    fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 21.sp,
                )
            }
        }
    }
}

// ------------------------------- AJUSTES -------------------------------

@Composable
fun AjustesPantalla(prefs: Preferencias, alAtras: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Barra("Ajustes", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Pastilla("📳 Vibración") { Palanca(prefs.vibracion, prefs::cambiarVibracion) }
            Pastilla("💡 Botón de pista") { Palanca(prefs.pistas, prefs::cambiarPistas) }

            Text("Tela de la mesa", Modifier.padding(top = 8.dp), fontSize = 13.sp, color = Col.TextoTenue, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TELAS.forEachIndexed { i, t ->
                    val forma = RoundedCornerShape(14.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(64.dp)
                            .shadow(6.dp, forma)
                            .fieltro(t, forma)
                            .border(if (i == prefs.tela) 3.dp else 1.dp, if (i == prefs.tela) Col.Oro else Color.White.copy(alpha = 0.2f), forma)
                            .clickable { prefs.cambiarTela(i) },
                        contentAlignment = Alignment.Center,
                    ) { Text(t.nombre, fontWeight = FontWeight.Bold, fontSize = 14.sp, style = SombraTexto) }
                }
            }

            if (com.sobremesa.juegos.Actualizador.activo) {
                Text("Actualizaciones", Modifier.padding(top = 14.dp), fontSize = 13.sp, color = Col.TextoTenue, fontWeight = FontWeight.SemiBold)
                AvisoActualizacion(siempre = true)
            }
            Text("Apoya Sobremesa", Modifier.padding(top = 14.dp), fontSize = 13.sp, color = Col.TextoTenue, fontWeight = FontWeight.SemiBold)
            Text(
                "Sobremesa es gratis, sin anuncios y no junta tus datos. " +
                    "Muy pronto podrás invitarnos un café desde aquí, solo si quieres.",
                fontSize = 14.sp, color = Col.TextoSuave, lineHeight = 20.sp,
            )
            Text(
                "Versión ${BuildConfig.VERSION_NAME}",
                Modifier.fillMaxWidth().padding(top = 24.dp),
                textAlign = TextAlign.Center, fontSize = 12.sp, color = Col.TextoTenue.copy(alpha = 0.7f),
            )
        }
    }
}

/** Fila de ajuste con fondo hundido. */
@Composable
private fun Pastilla(texto: String, control: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(texto, Modifier.weight(1f), fontSize = 15.sp, color = Col.Crema)
        control()
    }
}

// ------------------------------- HISTORIAL -------------------------------

@Composable
fun HistorialPantalla(prefs: Preferencias, alAtras: () -> Unit) {
    var confirmarBorrar by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Barra("Historial", izquierda = { BotonRedondo("←", "Atrás", alAtras) })
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                TarjetaHistorial("🃏", "Solitario", prefs.estadisticas("solitario"), records = true)
                TarjetaHistorial("🁫", "Dominó", prefs.estadisticas("domino"), records = false)
                TarjetaHistorial("♞", "Ajedrez (contra la compu)", prefs.estadisticas("ajedrez"), records = false, conTablas = true)
                TarjetaHistorial("🗡️", "Conquián", prefs.estadisticas("conquian"), records = false)
                Text(
                    "En dominó y conquián cuenta la partida completa, no cada mano. En ajedrez solo cuentan las partidas contra la compu. Los demás juegos aparecerán aquí cuando salgan.",
                    fontSize = 13.sp, color = Col.TextoTenue,
                )
                Text(
                    "Una partida cuenta como perdida si empiezas otra sin haberla ganado.",
                    fontSize = 13.sp, color = Col.TextoTenue,
                )
                Spacer(Modifier.height(8.dp))
                BotonSecundario("Borrar historial") { confirmarBorrar = true }
            }
        }
        if (confirmarBorrar) Letrero(onFuera = { confirmarBorrar = false }) {
            Text("¿Borrar el historial?", fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text("Se borran las ganadas, perdidas y récords.", fontSize = 14.sp, color = Col.TextoSuave, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            BotonPrincipal("Sí, borrar") { prefs.borrarHistorial(); confirmarBorrar = false }
            BotonSecundario("No") { confirmarBorrar = false }
        }
    }
}

/** Tarjeta con los números de un juego. */
@Composable
private fun TarjetaHistorial(emoji: String, nombre: String, e: Estadisticas, records: Boolean, conTablas: Boolean = false) {
    val forma = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .shadow(10.dp, forma)
            .clip(forma)
            .background(Color.Black.copy(alpha = 0.25f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), forma)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(emoji, fontSize = 28.sp)
            Text(nombre, fontSize = 19.sp, fontWeight = FontWeight.Bold, style = SombraTexto)
        }
        if (e.jugadas == 0) {
            Text("Todavía no hay partidas terminadas.", fontSize = 14.sp, color = Col.TextoSuave)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Ficha("Ganadas", "${e.ganadas}", Color(0xFF8EE4A8), Modifier.weight(1f))
                Ficha("Perdidas", "${e.perdidas}", Color(0xFFFF9C8E), Modifier.weight(1f))
                if (conTablas) Ficha("Tablas", "${e.tablas}", Col.Crema, Modifier.weight(1f))
                Ficha("Ganas el", "${e.porcentaje} %", Col.Oro, Modifier.weight(1f))
            }
            if (records && e.ganadas > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Ficha("Mejor tiempo", reloj(e.mejorTiempo), Col.Crema, Modifier.weight(1f))
                    Ficha("Menos movimientos", "${e.menosMovimientos}", Col.Crema, Modifier.weight(1f))
                }
            }
        }
    }
}

/** Un número grande con su nombre abajo. */
@Composable
private fun Ficha(titulo: String, valor: String, color: Color, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Col.MaderaCanto.copy(alpha = 0.7f))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(valor, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = color)
        Text(titulo, fontSize = 11.sp, color = Col.TextoTenue, textAlign = TextAlign.Center)
    }
}

/** Botón grande para seguir una partida guardada. */
@Composable
private fun BotonSeguir(emoji: String, detalle: String, alTocar: () -> Unit) {
    Boton3D(
        onClick = alTocar,
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 18.dp),
        alineacion = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(emoji, fontSize = 28.sp)
            Column {
                TextoBoton("Seguir jugando", 16)
                Text(detalle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.9f))
            }
        }
    }
}
