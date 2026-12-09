package com.sobremesa.juegos.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.random.Random

// Colores sacados de la maqueta 3D aprobada (maquetas/maqueta-3d.html)
object Col {
    val MaderaClara = Color(0xFF7A4B2E)
    val MaderaOscura = Color(0xFF4A2A18)
    val MaderaCanto = Color(0xFF2A170C)
    val Crema = Color(0xFFFFF6E8)
    val CremaOscura = Color(0xFFE2CFB3)
    val CremaCanto = Color(0xFFA88B68)
    val TextoSuave = Color(0xFFF0E2D0)
    val TextoTenue = Color(0xFFE3CDB5)
    val TextoOscuro = Color(0xFF3A2410)
    val Oro = Color(0xFFFFD66B)
    val Coral = Color(0xFFEF5A52)
    val CoralOscuro = Color(0xFFC7362F)
    val CoralCanto = Color(0xFF8E221D)
    val RojoCarta = Color(0xFFC62D27)
}

/** Tela de la mesa: color con luz, del centro y de la orilla. */
data class Tela(val nombre: String, val luz: Color, val centro: Color, val orilla: Color)

val TELAS = listOf(
    Tela("Verde", Color(0xFF2A8A64), Color(0xFF1F6B4E), Color(0xFF0F3A2A)),
    Tela("Azul", Color(0xFF3A5A9A), Color(0xFF2A4478), Color(0xFF1A2A4E)),
    Tela("Vino", Color(0xFF9A2E2E), Color(0xFF7A2222), Color(0xFF4E1414)),
)

/** Fondo de madera con vetas dibujadas con código (sin imágenes). */
fun Modifier.fondoMadera(): Modifier = drawWithCache {
    val degradado = Brush.linearGradient(
        listOf(Col.MaderaClara, Col.MaderaOscura),
        start = Offset.Zero, end = Offset(size.width * 0.4f, size.height),
    )
    val azar = Random(11)
    // Cada veta: altura, inclinación y fuerza
    val vetas = List(90) { Triple(azar.nextFloat() * size.height, azar.nextFloat() * 40f - 20f, azar.nextFloat()) }
    onDrawBehind {
        drawRect(degradado)
        vetas.forEach { (y, inclinacion, f) ->
            drawLine(
                Color.Black.copy(alpha = 0.04f + f * 0.08f),
                Offset(0f, y), Offset(size.width, y + inclinacion),
                strokeWidth = 1f + f * 3f,
            )
        }
    }
}

/** Fieltro de la mesa con grano fino. */
fun Modifier.fieltro(tela: Tela, forma: Shape): Modifier = clip(forma).drawWithCache {
    val degradado = Brush.radialGradient(
        0f to tela.luz, 0.55f to tela.centro, 1f to tela.orilla,
        center = Offset(size.width / 2, size.height * 0.35f),
        radius = max(size.width, size.height) * 0.8f,
    )
    val azar = Random(5)
    val claros = List(700) { Offset(azar.nextFloat() * size.width, azar.nextFloat() * size.height) }
    val oscuros = List(700) { Offset(azar.nextFloat() * size.width, azar.nextFloat() * size.height) }
    onDrawBehind {
        drawRect(degradado)
        drawPoints(claros, PointMode.Points, Color.White.copy(alpha = 0.06f), strokeWidth = 2f)
        drawPoints(oscuros, PointMode.Points, Color.Black.copy(alpha = 0.10f), strokeWidth = 2f)
    }
}

val RellenoCoral = Brush.verticalGradient(listOf(Col.Coral, Col.CoralOscuro))
val RellenoCrema = Brush.verticalGradient(listOf(Col.Crema, Col.CremaOscura))
val RellenoMadera = Brush.radialGradient(listOf(Color(0xFF8A5A3B), Col.MaderaOscura))

/**
 * Botón que parece físico: tiene grosor (canto) y se hunde al tocarlo.
 */
@Composable
fun Boton3D(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    relleno: Brush = RellenoCoral,
    canto: Color = Col.CoralCanto,
    forma: Shape = RoundedCornerShape(16.dp),
    grosor: Dp = 5.dp,
    habilitado: Boolean = true,
    rellenoInterno: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    alineacion: Alignment = Alignment.Center,
    contenido: @Composable BoxScope.() -> Unit,
) {
    val fuente = remember { MutableInteractionSource() }
    val presionado by fuente.collectIsPressedAsState()
    val hundido by animateDpAsState(if (presionado) grosor - 1.dp else 0.dp, tween(70), label = "hundir")
    Box(modifier.alpha(if (habilitado) 1f else 0.45f), propagateMinConstraints = true) {
        // Canto: el grosor que se ve debajo de la cara del botón
        Box(
            Modifier
                .matchParentSize()
                .padding(top = grosor)
                .shadow(if (presionado) 2.dp else 8.dp, forma)
                .background(canto, forma)
        )
        // Cara del botón: baja cuando se presiona
        Box(
            Modifier
                .padding(bottom = grosor)
                .offset { IntOffset(0, hundido.roundToPx()) }
                .clip(forma)
                .background(relleno)
                .clickable(fuente, null, enabled = habilitado, onClick = onClick)
                .padding(rellenoInterno),
            contentAlignment = alineacion,
            content = contenido,
        )
    }
}

/** Botón redondo de madera (atrás, pausa, ajustes). */
@Composable
fun BotonRedondo(icono: String, descripcion: String, onClick: () -> Unit) {
    Boton3D(
        onClick = onClick,
        modifier = Modifier.size(48.dp),
        relleno = RellenoMadera,
        canto = Col.MaderaCanto,
        forma = CircleShape,
        grosor = 4.dp,
        rellenoInterno = PaddingValues(0.dp),
    ) { Text(icono, fontSize = 19.sp, color = Color.White) }
}

/** Texto blanco y grueso para botones. */
@Composable
fun TextoBoton(texto: String, tam: Int = 17, color: Color = Color.White) {
    Text(texto, color = color, fontSize = tam.sp, fontWeight = FontWeight.Bold)
}

val SombraTexto = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 4f), 0f))

/** Barra de arriba con título y botones opcionales. */
@Composable
fun Barra(
    titulo: String,
    grande: Boolean = false,
    izquierda: (@Composable () -> Unit)? = null,
    derecha: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        izquierda?.invoke()
        Text(
            titulo, Modifier.weight(1f),
            fontSize = if (grande) 24.sp else 20.sp,
            fontWeight = FontWeight.Bold, color = Col.Crema, style = SombraTexto,
        )
        derecha?.invoke()
    }
}

/** Ventana encima del juego (pausa, ganaste, confirmar). */
@Composable
fun Letrero(onFuera: (() -> Unit)? = null, contenido: @Composable ColumnScope.() -> Unit) {
    val forma = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(null, null) { onFuera?.invoke() }
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(20.dp, forma)
                .clip(forma)
                .fondoMadera()
                .border(3.dp, Col.MaderaClara, forma)
                .clickable(null, null) {} // no deja pasar el toque al fondo
                .padding(horizontal = 18.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = contenido,
        )
    }
}

/** Botón principal (coral) que ocupa todo el ancho. */
@Composable
fun BotonPrincipal(texto: String, onClick: () -> Unit) {
    Boton3D(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { TextoBoton(texto) }
}

/** Botón secundario (crema) que ocupa todo el ancho. */
@Composable
fun BotonSecundario(texto: String, onClick: () -> Unit) {
    Boton3D(
        onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp),
        relleno = RellenoCrema, canto = Col.CremaCanto,
    ) { TextoBoton(texto, color = Col.TextoOscuro) }
}

/** Interruptor que parece de madera y crema. */
@Composable
fun Palanca(activa: Boolean, onCambio: (Boolean) -> Unit) {
    val x by animateDpAsState(if (activa) 25.dp else 3.dp, tween(150), label = "palanca")
    Box(
        Modifier
            .size(54.dp, 32.dp)
            .clip(CircleShape)
            .background(if (activa) Col.Coral else Col.MaderaCanto)
            .clickable { onCambio(!activa) }
    ) {
        Box(
            Modifier
                .offset(x = x, y = 3.dp)
                .size(26.dp)
                .shadow(3.dp, CircleShape)
                .background(RellenoCrema, CircleShape)
        )
    }
}

/** Selector tipo interruptor físico con varias opciones. */
@Composable
fun Selector(opciones: List<String>, elegida: Int, onElegir: (Int) -> Unit) {
    val formaFuera = RoundedCornerShape(14.dp)
    val forma = RoundedCornerShape(11.dp)
    Row(Modifier.fillMaxWidth().clip(formaFuera).background(Col.MaderaCanto).padding(4.dp)) {
        opciones.forEachIndexed { i, texto ->
            val sel = i == elegida
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .then(if (sel) Modifier.shadow(4.dp, forma).background(RellenoCrema, forma) else Modifier)
                    .clip(forma)
                    .clickable { onElegir(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    texto,
                    color = if (sel) Col.TextoOscuro else Col.TextoTenue,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 15.sp,
                )
            }
        }
    }
}

/** Formato de reloj m:ss. */
fun reloj(segundos: Int): String = "%d:%02d".format(segundos / 60, segundos % 60)
