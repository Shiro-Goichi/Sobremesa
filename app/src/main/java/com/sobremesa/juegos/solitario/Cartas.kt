package com.sobremesa.juegos.solitario

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sobremesa.juegos.ui.Col

/** Proporción alto/ancho de una carta. */
const val ALTO = 1.45f

private val FormaCarta = RoundedCornerShape(12)
private val SinRelleno = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))

/** Dibuja el grosor de la carta (canto) y su sombra sobre la mesa. */
private fun Modifier.cantoDeCarta(): Modifier = drawBehind {
    val r = CornerRadius(size.width * 0.12f)
    drawRoundRect(Color.Black.copy(alpha = 0.30f), topLeft = Offset(0f, 3.dp.toPx()), size = size, cornerRadius = r)
    drawRoundRect(Color(0xFFB9AF9C), topLeft = Offset(0f, 1.5.dp.toPx()), size = size, cornerRadius = r)
}

/**
 * Una carta con grosor. Al cambiar de boca abajo a boca arriba se voltea con giro 3D.
 * Con [voltearAlAparecer], la carta entra volteándose (por ejemplo al sacarla del mazo).
 */
@Composable
fun CartaVista(
    carta: Carta,
    ancho: Dp,
    modifier: Modifier = Modifier,
    resaltada: Boolean = false,
    voltearAlAparecer: Boolean = false,
) {
    val meta = if (carta.bocaArriba) 0f else 180f
    val giro = remember { Animatable(if (voltearAlAparecer && carta.bocaArriba) 180f else meta) }
    LaunchedEffect(meta) { giro.animateTo(meta, tween(320)) }

    Box(
        modifier
            .size(ancho, ancho * ALTO)
            .graphicsLayer {
                rotationY = giro.value
                cameraDistance = 14f * density
            }
            .cantoDeCarta()
    ) {
        if (giro.value < 90f) CaraCarta(carta, ancho) else Dorso()
        if (resaltada) Box(Modifier.fillMaxSize().border(2.5.dp, Col.Oro, FormaCarta))
    }
}

/** La cara de la carta: valor y palo arriba, palo grande abajo. */
@Composable
private fun CaraCarta(c: Carta, ancho: Dp) {
    val color = if (c.palo.rojo) Col.RojoCarta else Color(0xFF1D1D1D)
    val d = LocalDensity.current
    val chico = with(d) { (ancho * 0.32f).toSp() }
    val grande = with(d) { (ancho * 0.52f).toSp() }
    Box(
        Modifier
            .fillMaxSize()
            .clip(FormaCarta)
            .background(Brush.linearGradient(listOf(Color.White, Color(0xFFF1EBDD))))
            .border(0.5.dp, Color(0x33000000), FormaCarta)
            .padding(horizontal = ancho * 0.08f, vertical = ancho * 0.05f)
    ) {
        Row(Modifier.align(Alignment.TopStart)) {
            Text(c.nombre, color = color, fontSize = chico, lineHeight = chico, fontWeight = FontWeight.Bold, style = SinRelleno)
            Text(c.palo.simbolo, color = color, fontSize = chico * 0.8f, lineHeight = chico, style = SinRelleno)
        }
        Text(
            c.palo.simbolo, Modifier.align(Alignment.BottomEnd),
            color = color, fontSize = grande, lineHeight = grande, style = SinRelleno,
        )
    }
}

/** El dorso coral con marco crema y rombos. */
@Composable
private fun Dorso() {
    Box(
        Modifier
            .fillMaxSize()
            .clip(FormaCarta)
            .background(Brush.linearGradient(listOf(Col.Coral, Col.CoralCanto)))
            .padding(3.dp)
            .border(1.5.dp, Col.Crema.copy(alpha = 0.7f), RoundedCornerShape(10))
            .drawBehind {
                // Rombos: líneas diagonales cruzadas
                val paso = size.width / 4
                val linea = Color.White.copy(alpha = 0.16f)
                var x = -size.height
                while (x < size.width + size.height) {
                    drawLine(linea, Offset(x, 0f), Offset(x + size.height, size.height), 1.5f)
                    drawLine(linea, Offset(x + size.height, 0f), Offset(x, size.height), 1.5f)
                    x += paso
                }
            }
    )
}

/** Carta boca abajo suelta (el mazo). */
@Composable
fun DorsoCarta(ancho: Dp, modifier: Modifier = Modifier, resaltada: Boolean = false) {
    Box(modifier.size(ancho, ancho * ALTO).cantoDeCarta()) {
        Dorso()
        if (resaltada) Box(Modifier.fillMaxSize().border(2.5.dp, Col.Oro, FormaCarta))
    }
}

/** Lugar vacío en la mesa, hundido en el fieltro. */
@Composable
fun Hueco(ancho: Dp, modifier: Modifier = Modifier, texto: String = "", resaltada: Boolean = false) {
    val tam = with(LocalDensity.current) { (ancho * 0.42f).toSp() }
    Box(
        modifier
            .size(ancho, ancho * ALTO)
            .clip(FormaCarta)
            .background(Color.Black.copy(alpha = 0.25f))
            .border(if (resaltada) 2.5.dp else 1.5.dp, if (resaltada) Col.Oro else Color.White.copy(alpha = 0.25f), FormaCarta),
        contentAlignment = Alignment.Center,
    ) { Text(texto, color = Color.White.copy(alpha = 0.35f), fontSize = tam) }
}
