package com.sobremesa.juegos.domino

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sobremesa.juegos.ui.Col

// Dónde van los puntos en una mitad (cuadrícula de 3x3, por renglones)
private val PUNTOS = mapOf(
    0 to listOf(), 1 to listOf(4), 2 to listOf(0, 8), 3 to listOf(0, 4, 8),
    4 to listOf(0, 2, 6, 8), 5 to listOf(0, 2, 4, 6, 8), 6 to listOf(0, 2, 3, 5, 6, 8),
)

val DorsoRival = listOf(Color(0xFFC7362F), Color(0xFF8E221D), Color(0xFF5E1713))
val DorsoCompa = listOf(Color(0xFF2E8FD0), Color(0xFF1C5E94), Color(0xFF123F66))

/** Dibuja una ficha con grosor. [u] es el tamaño de media ficha. */
private fun DrawScope.dibujarFicha(primero: Int?, segundo: Int?, vertical: Boolean, dorso: List<Color>?, borde: Color?) {
    val canto = size.minDimension * 0.08f
    val r = CornerRadius(size.minDimension * 0.18f)
    val cara = Size(size.width, size.height - canto)
    // Sombra y canto (grosor)
    drawRoundRect(Color.Black.copy(alpha = 0.35f), topLeft = Offset(0f, canto * 1.6f), size = cara, cornerRadius = r)
    drawRoundRect(dorso?.get(2) ?: Color(0xFFB5A784), topLeft = Offset(0f, canto), size = cara, cornerRadius = r)
    if (dorso != null) {
        drawRoundRect(Brush.verticalGradient(dorso.take(2)), size = cara, cornerRadius = r)
    } else {
        drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFFDF6), Color(0xFFECE3CF))), size = cara, cornerRadius = r)
        // Raya del centro
        val linea = Color(0xFFCFC3A6)
        if (vertical) drawLine(linea, Offset(cara.width * 0.15f, cara.height / 2), Offset(cara.width * 0.85f, cara.height / 2), canto * 0.6f)
        else drawLine(linea, Offset(cara.width / 2, cara.height * 0.15f), Offset(cara.width / 2, cara.height * 0.85f), canto * 0.6f)
        // Puntos de cada mitad
        val mitad = if (vertical) Size(cara.width, cara.height / 2) else Size(cara.width / 2, cara.height)
        val radio = mitad.minDimension * 0.095f
        listOf(primero, segundo).forEachIndexed { k, n ->
            val origen = if (vertical) Offset(0f, mitad.height * k) else Offset(mitad.width * k, 0f)
            PUNTOS[n ?: 0]?.forEach { i ->
                val c = Offset(
                    origen.x + mitad.width * (0.25f + 0.25f * (i % 3)),
                    origen.y + mitad.height * (0.25f + 0.25f * (i / 3)),
                )
                drawCircle(Color(0xFF1A1311), radio, c)
                drawCircle(Color.White.copy(alpha = 0.5f), radio * 0.35f, c + Offset(-radio * 0.3f, -radio * 0.3f))
            }
        }
    }
    if (borde != null) drawRoundRect(borde, size = cara, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(canto * 1.4f))
}

/**
 * Una ficha. [u] = media ficha; vertical mide u x 2u, horizontal 2u x u.
 * [primero] va arriba (o a la izquierda).
 */
@Composable
fun FichaVista(
    primero: Int, segundo: Int, u: Dp, vertical: Boolean, modifier: Modifier = Modifier,
    borde: Color? = null,
) {
    Canvas(modifier.size(if (vertical) u else u * 2, if (vertical) u * 2 + u * 0.16f else u + u * 0.16f)) {
        dibujarFicha(primero, segundo, vertical, null, borde)
    }
}

/** Ficha boca abajo. */
@Composable
fun DorsoFicha(u: Dp, vertical: Boolean, colores: List<Color>, modifier: Modifier = Modifier) {
    Canvas(modifier.size(if (vertical) u else u * 2, if (vertical) u * 2 + u * 0.16f else u + u * 0.16f)) {
        dibujarFicha(null, null, vertical, colores, null)
    }
}

// ------------------------------- MESA EN SERPIENTE -------------------------------

/** Una pieza acomodada en la mesa (en dp). */
private data class Pieza(val x: Float, val y: Float, val vertical: Boolean, val primero: Int, val segundo: Int)

/** Un elemento de la cadena: sus números en orden y si es mula. */
private data class Elemento(val izq: Int, val der: Int, val doble: Boolean)

/**
 * Acomoda la cadena como serpiente: va a la derecha, da vuelta hacia abajo y regresa.
 * Devuelve las piezas y el tamaño de media ficha usado. Achica las fichas si no caben.
 */
private fun acomodar(elementos: List<Elemento>, ancho: Float, alto: Float): Pair<List<Pieza>, Float> {
    var u = minOf(ancho / 11f, 30f)
    while (true) {
        val r = intentar(elementos, ancho, u)
        val altoUsado = r.second
        if (altoUsado <= alto || u < 9f) {
            // Centrar en la mesa
            val piezas = r.first
            val dy = ((alto - altoUsado) / 2).coerceAtLeast(0f)
            val dx = if (r.third) {
                // Una sola fila: se centra también a lo ancho
                val minX = piezas.minOfOrNull { it.x } ?: 0f
                val maxX = piezas.maxOfOrNull { it.x + if (it.vertical) u else 2 * u } ?: 0f
                (ancho - (maxX - minX)) / 2 - minX
            } else 0f
            return piezas.map { it.copy(x = it.x + dx, y = it.y + dy) } to u
        }
        u *= 0.9f
    }
}

/** Prueba acomodar con un tamaño. Devuelve piezas, alto usado y si quedó en una sola fila. */
private fun intentar(elementos: List<Elemento>, ancho: Float, u: Float): Triple<List<Pieza>, Float, Boolean> {
    val margen = u * 0.3f
    val hueco = u * 0.1f
    val paso = u * 2.3f
    var x = margen
    var dir = 1
    var centro = u * 1.1f
    var fila = 0
    val piezas = ArrayList<Pieza>()
    for (e in elementos) {
        val largo = if (e.doble) u else 2 * u
        // Siempre deja lugar para la pieza de la vuelta
        val cabe = if (dir == 1) x + largo + hueco + u <= ancho - margen else x - largo - hueco - u >= margen
        if (cabe) {
            val izqX = if (dir == 1) x else x - largo
            if (dir == 1) x += largo + hueco else x -= largo + hueco
            piezas += if (e.doble) Pieza(izqX, centro - u, true, e.izq, e.der)
            else if (dir == 1) Pieza(izqX, centro - u / 2, false, e.izq, e.der)
            else Pieza(izqX, centro - u / 2, false, e.der, e.izq) // de regreso se ve al revés
        } else {
            // Vuelta: la ficha va parada, bajando a la siguiente fila
            val colX = if (dir == 1) x else x - u
            piezas += Pieza(colX, centro - u / 2, true, e.izq, e.der)
            centro += paso
            fila++
            dir = -dir
            x = if (dir == -1) colX - hueco else colX + u + hueco
        }
    }
    return Triple(piezas, centro + u * 1.1f, fila == 0)
}

/**
 * La cadena de la mesa. Si [elegir] trae puntas, se muestran lugares dorados para tocarlos.
 * Siempre se acomoda con un lugar libre en cada punta, así la mesa no brinca al elegir.
 */
@Composable
fun CadenaVista(
    cadena: List<Puesta>,
    elegir: List<Lado>,
    alElegir: (Lado) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val ancho = maxWidth.value
        val alto = maxHeight.value
        val conHuecos = cadena.isNotEmpty()
        val elementos = buildList {
            if (conHuecos) add(Elemento(-1, -1, false))
            cadena.forEach { add(Elemento(it.izq, it.der, it.f.doble)) }
            if (conHuecos) add(Elemento(-1, -1, false))
        }
        val (piezas, u) = acomodar(elementos, ancho, alto)
        val brillo by rememberInfiniteTransition(label = "brillo").animateFloat(
            0.45f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "b",
        )
        piezas.forEachIndexed { i, p ->
            val esHueco = conHuecos && (i == 0 || i == piezas.lastIndex)
            if (esHueco) {
                val lado = if (i == 0) Lado.IZQ else Lado.DER
                if (lado in elegir) {
                    // Lugar dorado donde se puede poner la ficha
                    Box(
                        Modifier
                            .offset(p.x.dp, p.y.dp)
                            .size((if (p.vertical) u else 2 * u).dp, (if (p.vertical) 2 * u else u).dp)
                            .alpha(brillo)
                            .background(Col.Oro.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                            .border(2.dp, Col.Oro, RoundedCornerShape(6.dp))
                            .clickable { alElegir(lado) }
                    )
                }
            } else {
                // Cada ficha se desliza a su nuevo lugar cuando la cadena crece
                key(cadena[if (conHuecos) i - 1 else i].f.id) {
                    val x by animateDpAsState(p.x.dp, tween(300), label = "x")
                    val y by animateDpAsState(p.y.dp, tween(300), label = "y")
                    FichaVista(p.primero, p.segundo, u.dp, p.vertical, Modifier.offset(x, y))
                }
            }
        }
    }
}
