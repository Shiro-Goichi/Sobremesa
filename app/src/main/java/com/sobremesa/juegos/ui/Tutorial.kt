package com.sobremesa.juegos.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

// ------------------------------- TUTORIAL GUIADO -------------------------------
// Una capa encima del juego: oscurece todo menos lo que hay que ver o tocar,
// con una burbuja que explica el paso y una manita que señala.

/** Lugares del juego que el tutorial puede señalar (en coordenadas de la pantalla). */
class Marcas {
    val zonas = mutableStateMapOf<String, Rect>()
}

/** Solo hay marcas mientras corre un tutorial; en el juego normal es null y no cuesta nada. */
val LocalMarcas = staticCompositionLocalOf<Marcas?> { null }

/** Apunta dónde quedó este elemento para que el tutorial lo pueda señalar. */
fun Modifier.marca(clave: String): Modifier = composed {
    val m = LocalMarcas.current
    if (m == null) this else this.onGloballyPositioned { m.zonas[clave] = it.boundsInRoot() }
}

/**
 * Un paso del tutorial.
 * [marca]: qué se ilumina (null = nada, solo la burbuja en medio).
 * [boton]: texto del botón para seguir; si es null, se sigue al hacer la jugada (y se deja tocar lo iluminado).
 */
class PasoTutorial(val texto: String, val marca: String?, val boton: String? = null)

/** Convierte "**así**" en negritas. */
private fun negritas(s: String): AnnotatedString = buildAnnotatedString {
    s.split("**").forEachIndexed { i, parte ->
        if (i % 2 == 1) pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
        append(parte)
        if (i % 2 == 1) pop()
    }
}

/** Tapa que se traga los toques para que no lleguen al juego. */
@Composable
private fun Tapa(x: Float, y: Float, w: Float, h: Float) {
    if (w <= 0f || h <= 0f) return
    val d = LocalDensity.current
    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(d) { w.toDp() }, with(d) { h.toDp() })
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            }
    )
}

@Composable
fun CapaTutorial(
    marcas: Marcas,
    paso: PasoTutorial,
    numero: Int,
    total: Int,
    alSiguiente: () -> Unit,
    alSaltar: () -> Unit,
) {
    var origen by remember { mutableStateOf(Offset.Zero) }
    var altoBurbuja by remember { mutableIntStateOf(0) }
    val brillo by rememberInfiniteTransition(label = "brillo").animateFloat(
        1f, 0.45f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a",
    )
    val salto by rememberInfiniteTransition(label = "mano").animateFloat(
        0f, 1f, infiniteRepeatable(tween(450), RepeatMode.Reverse), label = "y",
    )
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origen = it.positionInRoot() }) {
        val d = LocalDensity.current
        val ancho = constraints.maxWidth.toFloat()
        val alto = constraints.maxHeight.toFloat()
        val margen = with(d) { 6.dp.toPx() }
        val radio = with(d) { 14.dp.toPx() }
        // Zona iluminada: lo marcado, con un poco de aire, sin salirse de la pantalla
        // "mano+acciones" junta varias marcas en una sola luz
        val juntas = paso.marca?.split("+")?.mapNotNull { marcas.zonas[it] }?.takeIf { it.isNotEmpty() }
            ?.reduce { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
        val zona = juntas?.let { r ->
            Rect(
                (r.left - origen.x - margen).coerceAtLeast(2f), (r.top - origen.y - margen).coerceAtLeast(2f),
                (r.right - origen.x + margen).coerceAtMost(ancho - 2f), (r.bottom - origen.y + margen).coerceAtMost(alto - 2f),
            )
        }?.takeIf { it.width > 0f && it.height > 0f }
        val dejaTocar = paso.boton == null && zona != null

        // Oscuro con un hueco de luz
        Canvas(Modifier.fillMaxSize()) {
            val p = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, size.width, size.height))
                zona?.let { addRoundRect(RoundRect(it, CornerRadius(radio))) }
            }
            drawPath(p, Color.Black.copy(alpha = 0.72f))
            zona?.let {
                drawRoundRect(
                    Col.Oro.copy(alpha = brillo), it.topLeft, it.size, CornerRadius(radio),
                    style = Stroke(with(d) { 3.dp.toPx() }),
                )
            }
        }

        // Nada se toca fuera del hueco (y si el paso es de leer, tampoco dentro)
        if (dejaTocar) {
            val z = zona!!
            Tapa(0f, 0f, ancho, z.top)
            Tapa(0f, z.bottom, ancho, alto - z.bottom)
            Tapa(0f, z.top, z.left, z.height)
            Tapa(z.right, z.top, ancho - z.right, z.height)
        } else {
            Tapa(0f, 0f, ancho, alto)
        }

        // Manita que señala lo que hay que tocar
        if (dejaTocar) {
            val z = zona!!
            val tam = with(d) { 40.dp.toPx() }
            Text(
                "👆", fontSize = 32.sp,
                modifier = Modifier.offset {
                    IntOffset(
                        (z.center.x - tam / 2).roundToInt(),
                        (minOf(z.bottom - tam * 0.35f, alto - tam) + salto * 8.dp.toPx()).roundToInt(),
                    )
                },
            )
        }

        // Burbuja: arriba o abajo de la luz, donde haya más espacio
        val sep = with(d) { 18.dp.toPx() }
        val y = when {
            zona == null -> (alto - altoBurbuja) / 2
            zona.top > alto - zona.bottom -> (zona.top - altoBurbuja - sep).coerceAtLeast(sep)
            else -> (zona.bottom + sep).coerceAtMost(alto - altoBurbuja - sep)
        }
        val forma = RoundedCornerShape(18.dp)
        Column(
            Modifier
                .offset { IntOffset(0, y.roundToInt()) }
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .onSizeChanged { altoBurbuja = it.height }
                .shadow(14.dp, forma)
                .background(Brush.verticalGradient(listOf(Color(0xFFFFF8EA), Color(0xFFF2E4C8))), forma)
                .clickable(null, null) {}
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("🧑‍🏫", fontSize = 26.sp)
                Text(negritas(paso.texto), fontSize = 16.sp, lineHeight = 22.sp, color = Col.TextoOscuro)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Puntitos de avance
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                    repeat(total) { i ->
                        Box(
                            Modifier.size(8.dp).background(
                                if (i <= numero) Col.CoralOscuro else Color(0x33000000), CircleShape,
                            )
                        )
                    }
                }
                Text(
                    "Saltar", fontSize = 14.sp, color = Color(0xFF8A6A4A),
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { alSaltar() }.padding(8.dp),
                )
                if (paso.boton != null) {
                    Spacer(Modifier.width(6.dp))
                    Boton3D(alSiguiente, rellenoInterno = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                        TextoBoton(paso.boton, 15)
                    }
                }
            }
        }
    }
}

/** Botón café "🎓 Aprender a jugar" para la pantalla de cada juego. */
@Composable
fun BotonAprender(onClick: () -> Unit) {
    Boton3D(
        onClick = onClick, modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        relleno = RellenoMadera, canto = Col.MaderaCanto,
    ) { TextoBoton("🎓 Aprender a jugar", 14) }
}

/** Pregunta al empezar: ¿aprendemos? */
@Composable
fun BienvenidaTutorial(icono: String, alSi: () -> Unit, alNo: () -> Unit) {
    Letrero {
        Text(icono, fontSize = 48.sp)
        Text("¿Aprendemos a jugar?", fontSize = 22.sp, fontWeight = FontWeight.Bold, style = SombraTexto)
        Text("Te enseño con una partida de práctica. Son unos pasos cortos.", fontSize = 15.sp, color = Col.TextoSuave)
        Spacer(Modifier.size(4.dp))
        BotonPrincipal("¡Sí, enséñame!", alSi)
        BotonSecundario("Ya sé jugar", alNo)
    }
}

/** Cierre del tutorial. */
@Composable
fun FinTutorial(resumen: String, alJugar: () -> Unit, alRepetir: () -> Unit) {
    Letrero {
        Text("🎉", fontSize = 48.sp)
        Text("¡Ya sabes jugar!", fontSize = 22.sp, fontWeight = FontWeight.Bold, style = SombraTexto)
        Text(resumen, fontSize = 15.sp, color = Col.TextoSuave, lineHeight = 21.sp)
        Spacer(Modifier.size(4.dp))
        BotonPrincipal("▶ Jugar de verdad", alJugar)
        BotonSecundario("Repetir la práctica", alRepetir)
    }
}
