package com.sobremesa.juegos.ajedrez

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val CASILLA_CLARA = Color(0xFFF0DCBC)
private val CASILLA_OSCURA = Color(0xFF9E6540)
private val ORO = Color(0xFFFFD66B)
private val CELESTE = Color(0xFF7FE0FF)

// Colores de las piezas: marfil y ébano
private val BLANCA_LUZ = Color(0xFFFFFCF3)
private val BLANCA_SOMBRA = Color(0xFFD2BB96)
private val BLANCA_BORDE = Color(0xFF5A3A22)
private val NEGRA_LUZ = Color(0xFF6A5A52)
private val NEGRA_SOMBRA = Color(0xFF151110)
private val NEGRA_BORDE = Color(0xFFB08A60)

/**
 * Dibuja una pieza "de pie": su base queda en [base] (abajo al centro de la casilla)
 * y puede sobresalir hacia arriba de su casilla. [u] = lado de la casilla.
 */
fun DrawScope.dibujarPieza(tipo: Int, blanca: Boolean, base: Offset, u: Float, sombra: Float = 1f) {
    // Coordenadas de la pieza: x desde el centro, h hacia arriba desde la base (en casillas)
    fun o(x: Float, h: Float) = Offset(base.x + x * u, base.y - h * u)
    val relleno = Brush.linearGradient(
        if (blanca) listOf(BLANCA_LUZ, BLANCA_SOMBRA) else listOf(NEGRA_LUZ, NEGRA_SOMBRA),
        start = o(-0.3f, 1f), end = o(0.3f, 0f),
    )
    val borde = if (blanca) BLANCA_BORDE else NEGRA_BORDE
    val trazo = Stroke(width = u * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun forma(p: Path) { drawPath(p, relleno); drawPath(p, borde, style = trazo) }
    fun camino(vararg puntos: Pair<Float, Float>) = Path().apply {
        puntos.forEachIndexed { i, (x, h) -> val q = o(x, h); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }
        close()
    }
    fun ovalo(x0: Float, h0: Float, x1: Float, h1: Float) = Path().apply {
        addOval(Rect(o(x0, h1), o(x1, h0)))
    }
    fun circulo(x: Float, h: Float, r: Float) = ovalo(x - r, h - r, x + r, h + r)
    /** Cuerpo que se angosta hacia arriba con lados curvos. */
    fun cuerpo(abajo: Float, arriba: Float, alto: Float) = Path().apply {
        val a = o(-abajo, 0.16f); moveTo(a.x, a.y)
        val c1 = o(-arriba * 0.9f, alto * 0.55f); val b = o(-arriba, alto)
        quadraticBezierTo(c1.x, c1.y, b.x, b.y)
        val d = o(arriba, alto); lineTo(d.x, d.y)
        val c2 = o(arriba * 0.9f, alto * 0.55f); val e = o(abajo, 0.16f)
        quadraticBezierTo(c2.x, c2.y, e.x, e.y)
        close()
    }

    // Sombra en el tablero
    drawOval(Color.Black.copy(alpha = 0.35f * sombra), topLeft = o(-0.36f, 0.06f), size = Size(u * 0.72f, u * 0.14f))
    // Base de dos escalones
    val b1 = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(o(-0.34f, 0.12f), o(0.34f, 0f)), CornerRadius(u * 0.05f))) }
    forma(b1)
    val b2 = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(o(-0.27f, 0.19f), o(0.27f, 0.1f)), CornerRadius(u * 0.04f))) }
    forma(b2)

    when (tipo) {
        PEON -> {
            forma(cuerpo(0.2f, 0.09f, 0.48f))
            forma(ovalo(-0.17f, 0.45f, 0.17f, 0.54f))
            forma(circulo(0f, 0.66f, 0.15f))
        }
        TORRE -> {
            forma(camino(-0.22f to 0.16f, -0.17f to 0.64f, 0.17f to 0.64f, 0.22f to 0.16f))
            forma(
                camino(
                    -0.25f to 0.62f, -0.25f to 0.88f, -0.14f to 0.88f, -0.14f to 0.79f, -0.05f to 0.79f, -0.05f to 0.88f,
                    0.05f to 0.88f, 0.05f to 0.79f, 0.14f to 0.79f, 0.14f to 0.88f, 0.25f to 0.88f, 0.25f to 0.62f,
                )
            )
        }
        ALFIL -> {
            forma(cuerpo(0.2f, 0.09f, 0.5f))
            forma(ovalo(-0.16f, 0.47f, 0.16f, 0.56f))
            val mitra = Path().apply {
                val a = o(0f, 0.98f); moveTo(a.x, a.y)
                val c1 = o(0.2f, 0.82f); val b = o(0.12f, 0.56f); quadraticBezierTo(c1.x, c1.y, b.x, b.y)
                val c = o(-0.12f, 0.56f); lineTo(c.x, c.y)
                val c2 = o(-0.2f, 0.82f); quadraticBezierTo(c2.x, c2.y, a.x, a.y)
                close()
            }
            forma(mitra)
            forma(circulo(0f, 1.01f, 0.05f))
            drawLine(borde, o(0.02f, 0.84f), o(0.1f, 0.7f), strokeWidth = u * 0.035f, cap = StrokeCap.Round)
        }
        CABALLO -> {
            forma(
                camino(
                    0.24f to 0.16f, 0.27f to 0.5f, 0.2f to 0.76f, 0.1f to 0.9f, 0.06f to 1.0f, 0.0f to 0.9f,
                    -0.12f to 0.84f, -0.3f to 0.64f, -0.31f to 0.52f, -0.2f to 0.49f, -0.08f to 0.56f,
                    -0.16f to 0.38f, -0.22f to 0.16f,
                )
            )
            // Ojo y crin
            drawCircle(borde, u * 0.03f, o(-0.09f, 0.74f))
            drawLine(borde, o(0.16f, 0.78f), o(0.22f, 0.5f), strokeWidth = u * 0.025f, cap = StrokeCap.Round)
        }
        DAMA -> {
            forma(cuerpo(0.22f, 0.11f, 0.56f))
            forma(ovalo(-0.18f, 0.53f, 0.18f, 0.62f))
            forma(camino(-0.18f to 0.6f, -0.27f to 0.9f, -0.12f to 0.73f, 0f to 0.95f, 0.12f to 0.73f, 0.27f to 0.9f, 0.18f to 0.6f))
            forma(circulo(-0.27f, 0.92f, 0.045f))
            forma(circulo(0f, 0.98f, 0.045f))
            forma(circulo(0.27f, 0.92f, 0.045f))
        }
        REY -> {
            forma(cuerpo(0.22f, 0.11f, 0.56f))
            forma(ovalo(-0.18f, 0.53f, 0.18f, 0.62f))
            val corona = Path().apply {
                val a = o(-0.18f, 0.6f); moveTo(a.x, a.y)
                val c1 = o(-0.34f, 0.9f); val c2 = o(0.34f, 0.9f); val b = o(0.18f, 0.6f)
                cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y)
                close()
            }
            forma(corona)
            forma(camino(-0.035f to 0.8f, -0.035f to 1.07f, 0.035f to 1.07f, 0.035f to 0.8f))
            forma(camino(-0.1f to 0.93f, -0.1f to 0.99f, 0.1f to 0.99f, 0.1f to 0.93f))
        }
    }
}

/**
 * Tablero tocable. [volteado] = las negras quedan abajo.
 * Las piezas se dibujan de arriba hacia abajo para que las de enfrente tapen a las de atrás.
 */
@Composable
fun TableroAjedrez(
    pos: Pos,
    volteado: Boolean,
    elegida: Int?,
    destinos: List<Mov>,
    ultima: Mov?,
    pista: Mov?,
    alTocar: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val medidor = rememberTextMeasurer()
    // Al tocar se usa siempre la función más nueva (con la posición actual), no la del primer dibujo
    val tocarActual by rememberUpdatedState(alTocar)
    // Animación de la última jugada: la pieza se desliza de su casilla a la nueva
    val avance = remember { Animatable(1f) }
    LaunchedEffect(ultima, pos) {
        if (ultima != null) {
            avance.snapTo(0f)
            avance.animateTo(1f, tween(220))
        }
    }
    val jaque = if (ReglasAjedrez.enJaque(pos)) ReglasAjedrez.casillaRey(pos.t, pos.blancas) else -1

    Canvas(
        modifier
            .aspectRatio(1f)
            .pointerInput(volteado) {
                detectTapGestures { p ->
                    val lado = size.width / 8f
                    val col = (p.x / lado).toInt().coerceIn(0, 7)
                    val fil = (p.y / lado).toInt().coerceIn(0, 7)
                    val c = fil * 8 + col
                    tocarActual(if (volteado) 63 - c else c)
                }
            }
    ) {
        val u = size.width / 8f
        // Esquina de una casilla en la pantalla
        fun esquina(c: Int): Offset {
            val v = if (volteado) 63 - c else c
            return Offset(columna(v) * u, fila(v) * u)
        }
        // Casillas
        for (c in 0 until 64) {
            val e = esquina(c)
            val clara = (fila(c) + columna(c)) % 2 == 0
            drawRect(if (clara) CASILLA_CLARA else CASILLA_OSCURA, e, Size(u, u))
            if (ultima != null && (c == ultima.de || c == ultima.a)) drawRect(ORO.copy(alpha = 0.38f), e, Size(u, u))
            if (c == jaque) drawRect(
                Brush.radialGradient(listOf(Color(0xE6FF4A3A), Color.Transparent), e + Offset(u / 2, u / 2), u * 0.62f),
                e, Size(u, u),
            )
            if (pista != null && (c == pista.de || c == pista.a)) drawRect(CELESTE, e + Offset(2f, 2f), Size(u - 4f, u - 4f), style = Stroke(u * 0.07f))
            if (c == elegida) drawRect(ORO, e + Offset(2f, 2f), Size(u - 4f, u - 4f), style = Stroke(u * 0.08f))
        }
        // Letras y números en la orilla
        val estilo = TextStyle(fontSize = (u / 6.5f).toSp(), fontWeight = FontWeight.Bold)
        for (i in 0 until 8) {
            val colAbajo = if (volteado) 63 - (56 + i) else 56 + i
            val clara = i % 2 == 0
            val col = if (clara) CASILLA_OSCURA else CASILLA_CLARA
            drawText(medidor, "abcdefgh"[columna(colAbajo)].toString(), Offset(i * u + u - u * 0.2f, 7 * u + u * 0.72f), estilo.copy(color = col))
            val filaIzq = if (volteado) 7 - i else i
            drawText(medidor, "${8 - filaIzq}", Offset(u * 0.05f, i * u + u * 0.02f), estilo.copy(color = if (i % 2 == 0) CASILLA_OSCURA else CASILLA_CLARA))
        }
        // Puntos a dónde se puede mover la pieza elegida
        for (m in destinos) {
            val e = esquina(m.a) + Offset(u / 2, u / 2)
            if (pos.t[m.a] != 0 || (abs(pos.t[m.de]) == PEON && m.a == pos.alPaso)) {
                drawCircle(Color(0x66000000), u * 0.44f, e, style = Stroke(u * 0.08f))
            } else drawCircle(Color(0x55000000), u * 0.15f, e)
        }
        // Piezas, de la fila de atrás hacia la de enfrente
        val enMovimiento = if (ultima != null && avance.value < 1f) ultima.a else -1
        for (vista in 0 until 64) {
            val c = if (volteado) 63 - vista else vista
            val pz = pos.t[c]
            if (pz == 0 || c == enMovimiento) continue
            val e = esquina(c)
            val alza = if (c == elegida) u * 0.14f else 0f
            dibujarPieza(abs(pz), pz > 0, Offset(e.x + u / 2, e.y + u * 0.9f - alza), u * 0.92f, if (alza > 0) 0.6f else 1f)
        }
        // La pieza que se está moviendo va encima de todo
        if (enMovimiento >= 0) {
            val pz = pos.t[enMovimiento]
            val a = esquina(ultima!!.de); val b = esquina(ultima.a)
            val t = avance.value
            val e = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            dibujarPieza(abs(pz), pz > 0, Offset(e.x + u / 2, e.y + u * 0.9f - u * 0.1f * (1 - abs(2 * t - 1))), u * 0.92f, 0.6f)
        }
    }
}
