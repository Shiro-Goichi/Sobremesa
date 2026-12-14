package com.sobremesa.juegos.conquian

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/** Alto de una carta según su ancho. */
const val ALTO_CARTA = 1.54f

// Todo se dibuja con trazos propios en una hoja de 100 x 154

private class Trazo(val d: String, val relleno: Color?, val borde: Color? = null, val grosor: Float = 1.5f, val guiones: Boolean = false)

private val caminos = HashMap<String, Path>()
private fun camino(d: String) = caminos.getOrPut(d) { PathParser().parsePathString(d).toPath() }

private fun DrawScope.trazar(l: List<Trazo>) = l.forEach { t ->
    val p = camino(t.d)
    if (t.relleno != null) drawPath(p, t.relleno)
    if (t.borde != null) drawPath(
        p, t.borde,
        style = Stroke(t.grosor, cap = if (t.relleno == null && !t.guiones) StrokeCap.Round else StrokeCap.Butt, join = StrokeJoin.Round, pathEffect = if (t.guiones) PathEffect.dashPathEffect(floatArrayOf(3f, 5f)) else null),
    )
}

private fun circulo(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"

private val TINTA = Color(0xFF3A2410)
private val ORO = Color(0xFFF2B632)
private val PIEL = Color(0xFFF1C9A0)
private val BLANCO = Color(0xFFFFF8E8)
private val COLORES = listOf(Color(0xFFB8730C), Color(0xFFB3261E), Color(0xFF1F5C9E), Color(0xFF2F7A35))
private val ROPA = listOf(
    Color(0xFFC8372D) to ORO, Color(0xFF8E2A6B) to ORO, Color(0xFF1F5C9E) to Color(0xFFE9E2CF), Color(0xFF2F7A35) to Color(0xFFE0A030),
)

/** Los cuatro palos, centrados en 0,0 y de unos 40 de alto. */
private val PALO: List<List<Trazo>> = run {
    val o = Color(0xFF8A5208); val c = Color(0xFF6E1512); val e = Color(0xFF173F6E); val b = Color(0xFF4A2C10)
    listOf(
        listOf(
            Trazo(circulo(0f, 0f, 17f), ORO, o, 2f), Trazo(circulo(0f, 0f, 11.5f), null, o, 1.4f),
            Trazo("M0 -9L2.6 -2.6L9 0L2.6 2.6L0 9L-2.6 2.6L-9 0L-2.6 -2.6Z", Color(0xFFC8372D), o, 1f),
        ),
        listOf(
            Trazo("M-14 -16H14C14 -2 9 4 3 5V11C8 12 11 14 11 18H-11C-11 14 -8 12 -3 11V5C-9 4 -14 -2 -14 -16Z", Color(0xFFD13A30), c, 1.8f),
            Trazo("M-14 -16H14L13 -9H-13Z", ORO, c, 1.4f), Trazo("M-11 18H11V14.5H-11Z", ORO, c, 1f),
        ),
        listOf(
            Trazo("M0 -20L4 -13V7H-4V-13Z", Color(0xFFCFE0EF), e, 1.6f), Trazo("M0 -17V7", null, Color(0xFF6D93B8), 1f),
            Trazo("M-11 7H11V11H-11Z", ORO, e, 1.4f), Trazo("M-2.5 11H2.5V17H-2.5Z", Color(0xFF1F5C9E), e, 1f), Trazo(circulo(0f, 18f, 2.6f), ORO, e, 1f),
        ),
        listOf(
            Trazo("M-4 19C-6 6 -9 -4 -8 -14C-6 -21 6 -21 8 -14C9 -4 6 6 4 19Z", Color(0xFF8A5A2B), b, 1.8f),
            Trazo("M-3 -12V-4M3 -7V2M-1 3V10", null, b, 1.6f),
            Trazo("M7 -8C13 -14 17 -10 15 -5C11 -3 8 -4 7 -8ZM-7 -1C-13 -7 -17 -3 -15 2C-11 4 -8 3 -7 -1Z", Color(0xFF4C9A45), Color(0xFF1F5222), 1f),
        ),
    )
}

/** Un palo puesto en la carta: lugar, tamaño y giro. */
private class Puesto(val x: Float, val y: Float, val tam: Float, val giro: Float = 0f)

private fun DrawScope.ponerPalo(palo: Int, p: Puesto) = withTransform({
    translate(p.x, p.y); rotate(p.giro, Offset.Zero); scale(p.tam, p.tam, Offset.Zero)
}) { trazar(PALO[palo]) }

private fun puestos(tam: Float, vararg xy: Int) = xy.toList().chunked(2).map { (x, y) -> Puesto(x.toFloat(), y.toFloat(), tam) }

private val NUMERALES = listOf(
    puestos(1.75f, 50, 78), puestos(1.15f, 50, 44, 50, 112), puestos(0.95f, 50, 37, 50, 78, 50, 119),
    puestos(0.95f, 30, 46, 70, 46, 30, 110, 70, 110), puestos(0.85f, 30, 43, 70, 43, 50, 78, 30, 113, 70, 113),
    puestos(0.82f, 31, 39, 69, 39, 31, 78, 69, 78, 31, 117, 69, 117),
    puestos(0.72f, 31, 36, 69, 36, 50, 57, 31, 78, 69, 78, 31, 119, 69, 119),
)

private fun cara(x: Float, y: Float, r: Float): List<Trazo> {
    val ojo = Color(0xFF2A1A0A)
    return listOf(
        Trazo(circulo(x, y, r), PIEL, Color(0xFF4A2C10), 1.3f),
        Trazo(circulo(x - r * .35f, y - 1, 1f), ojo), Trazo(circulo(x + r * .35f, y - 1, 1f), ojo),
        Trazo("M${x - 2.5f} ${y + r * .48f}q2.5 2 5 0", null, Color(0xFF8E2A1E), 1.2f),
    )
}

private fun sota(a: Color, b: Color) = listOf(
    Trazo("M43 108h6v22h-9v-4l3 -2ZM53 108h6v16l3 2v4h-9Z", b, TINTA),
    Trazo("M38 66h26l6 44H32Z", a, TINTA), Trazo("M47 66h8l2 44H45Z", b, TINTA), Trazo("M34 92h34", null, TINTA, 3f),
    Trazo("M38 68L27 78l6 8l9 -7ZM64 68l10 13l-5 6l-9 -9Z", a, TINTA),
    Trazo("M41 52q-3 10 2 14M61 52q3 10 -2 14", null, Color(0xFF5A3414), 5f),
) + cara(51f, 54f, 9.5f) + listOf(
    Trazo("M38 47q13 -14 27 -1l-2 4H40Z", a, TINTA), Trazo("M63 45q11 -9 10 -18q-11 3 -13 15Z", b, TINTA),
)

private fun caballo(a: Color, b: Color) = listOf(
    Trazo("M28 92q-14 4 -9 26q5 -3 6 -14l8 -4Z", Color(0xFF5A3414), TINTA),
    Trazo("M33 110L29 134h7l6 -20ZM44 113v21h7l2 -21ZM62 112l8 11l-5 10h7l6 -13l-7 -14ZM58 113l-2 21h7l3 -17Z", Color(0xFFC9A27A), TINTA),
    Trazo("M28 92q14 -7 34 0q5 -16 14 -20l3 -6l4 6q9 5 8 17l-5 3l-8 -5q-3 18 -12 27q-19 5 -36 0q-8 -10 -2 -22Z", Color(0xFFE5C49C), TINTA),
    Trazo("M63 91q4 -16 13 -20l-4 -2q-12 4 -15 21Z", Color(0xFF5A3414)), Trazo(circulo(82f, 79f, 1.6f), Color(0xFF2A1A0A)),
    Trazo("M76 86l14 2M64 93l14 -5", null, Color(0xFF8E2A1E), 1.6f),
    Trazo("M37 62h20l4 30q-3 4 -6 18h-7V92H35Z", a, TINTA), Trazo("M44 62h6l1 29h-8Z", b, TINTA),
    Trazo("M55 64l12 16l-4 5l-13 -10Z", a, TINTA), Trazo("M38 64L27 60l-3 7l13 8Z", a, TINTA),
) + cara(47f, 50f, 8.5f) + Trazo("M33 45q14 -4 29 0l-5 -3q-1 -11 -10 -11t-10 11Z", b, TINTA)

private fun rey(a: Color, b: Color) = listOf(
    Trazo("M34 66q16 -6 33 0l10 66H24Z", a, TINTA), Trazo("M44 68h13l4 64H40Z", b, TINTA), Trazo("M50.5 78v46", null, a, 3f, guiones = true),
    Trazo("M24 132l1 -8h51l1 8Z", BLANCO, TINTA), Trazo("M31 128h1M42 128h1M53 128h1M64 128h1", null, Color(0xFF2A1A0A), 2.5f),
    Trazo("M34 66L22 82l8 7l11 -12ZM67 66l11 18l-8 6l-10 -13Z", a, TINTA), Trazo("M33 64q17 12 35 0l-2 9q-15 9 -31 0Z", BLANCO, TINTA),
) + cara(50.5f, 50f, 10f) + listOf(
    Trazo("M41 53q9 22 19 0q-3 4 -6 3q-4 2 -8 0q-3 1 -5 -3Z", Color(0xFFE9E2D2), TINTA), Trazo("M47.5 57q3 2 6 0", null, Color(0xFF8E2A1E), 1f),
    Trazo("M39 42L37 26l7 7l6.5 -10L57 33l7 -7l-2 16Z", ORO, TINTA), Trazo(circulo(50.5f, 37f, 2f), Color(0xFFC8372D)),
)

/** Sota, caballo y rey de cada palo, listos para dibujar. */
private val FIGURAS = ROPA.map { (a, b) -> listOf(sota(a, b), caballo(a, b), rey(a, b)) }

private fun puestoFigura(figura: Int, palo: Int): Puesto = when (figura) {
    0 -> Puesto(27f, 64f, .72f, if (palo > 1) -12f else 0f)
    1 -> Puesto(22f, 50f, .68f, if (palo > 1) -10f else 0f)
    else -> Puesto(23f, 62f, .72f, if (palo > 1) -8f else 0f)
}

/** La orilla con los cortes de cada palo: oros entera, copas 1, espadas 2, bastos 3. */
private val ORILLAS = (0..3).map { palo ->
    buildString {
        var x = 12f
        for (k in 1..palo) {
            val corte = 12 + 76f * k / (palo + 1)
            append("M$x 18H${corte - 4}M$x 138H${corte - 4}")
            x = corte + 4
        }
        append("M$x 18H88M$x 138H88M12 18V138M88 18V138")
    }
}

private val letra = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD) }

private fun DrawScope.numero(c: Int, x: Float, y: Float, tam: Float, centrado: Boolean) {
    letra.color = COLORES[Baraja.palo(c)].toArgb()
    letra.textSize = tam
    letra.textAlign = if (centrado) Paint.Align.CENTER else Paint.Align.LEFT
    letra.textScaleX = if (centrado && Baraja.numero(c) > 9) 0.88f else 1f
    drawContext.canvas.nativeCanvas.drawText("${Baraja.numero(c)}", x, y, letra)
}

/** Hoja con grosor. */
private fun DrawScope.hoja(radio: Float, borde: Color?) {
    val canto = size.height * 0.02f
    val r = CornerRadius(radio)
    drawRoundRect(Color(0xFFB9AD92), Offset(0f, canto), Size(size.width, size.height - canto), r)
    drawRoundRect(Brush.linearGradient(listOf(Color(0xFFFFFDF6), Color(0xFFF3EAD6))), size = Size(size.width, size.height - canto), cornerRadius = r)
    if (borde != null) {
        val g = size.width * 0.06f
        drawRoundRect(borde, Offset(g / 2, g / 2), Size(size.width - g, size.height - g), r, style = Stroke(g))
    }
}

/** Una carta boca arriba. [chica]: solo el número y el palo, para lo que ya está bajado. */
@Composable
fun CartaEspanola(c: Int, ancho: Dp, modifier: Modifier = Modifier, chica: Boolean = false, borde: Color? = null) {
    Canvas(modifier.size(ancho, ancho * ALTO_CARTA).semantics { contentDescription = Baraja.nombre(c) }) {
        hoja(size.width * 0.1f, borde)
        val palo = Baraja.palo(c)
        val lugar = Baraja.lugar(c)
        scale(size.width / 100f, size.width / 100f, Offset.Zero) {
            if (chica) {
                numero(c, 50f, 66f, if (Baraja.numero(c) > 9) 58f else 66f, true)
                ponerPalo(palo, Puesto(50f, 110f, 1.75f))
                return@scale
            }
            drawPath(camino(ORILLAS[palo]), COLORES[palo], style = Stroke(1.5f))
            if (lugar < 7) NUMERALES[lugar].forEach { ponerPalo(palo, it) }
            else {
                trazar(FIGURAS[palo][lugar - 7])
                ponerPalo(palo, puestoFigura(lugar - 7, palo))
            }
            // Número en la esquina de arriba y, volteado, en la de abajo
            for (giro in listOf(0f, 180f)) rotate(giro, Offset(50f, 77f)) {
                drawRect(if (giro == 0f) Color(0xFFFDF8EC) else Color(0xFFF6EEDC), Offset(3f, 3f), Size(if (Baraja.numero(c) > 9) 24f else 15f, 22f))
                numero(c, 5f, 20f, 19f, false)
            }
        }
    }
}

/** Carta boca abajo, con rayas rojas. */
@Composable
fun DorsoEspanol(ancho: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(ancho, ancho * ALTO_CARTA)) {
        hoja(size.width * 0.1f, null)
        val m = size.width * 0.06f
        clipRect(m, m, size.width - m, size.height - m * 1.6f) {
            drawRect(Color(0xFFC7362F))
            val paso = size.width * 0.14f
            var x = -size.height
            while (x < size.width) {
                drawLine(Color(0xFFA92A24), Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = paso / 2)
                x += paso
            }
        }
    }
}
