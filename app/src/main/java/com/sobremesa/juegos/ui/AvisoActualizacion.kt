package com.sobremesa.juegos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sobremesa.juegos.Actualizador
import com.sobremesa.juegos.BuildConfig
import kotlinx.coroutines.launch

/**
 * Aviso de versión nueva (solo en la versión de prueba). No muestra nada si no hay
 * actualización, salvo que [siempre] sea true (en Ajustes, con el botón de buscar).
 */
@Composable
fun AvisoActualizacion(modifier: Modifier = Modifier, siempre: Boolean = false) {
    if (!Actualizador.activo) return
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var mensaje by remember { mutableStateOf<String?>(null) }
    var buscando by remember { mutableStateOf(false) }
    val forma = RoundedCornerShape(16.dp)

    when (val est = Actualizador.estado) {
        is Actualizador.Estado.Disponible -> Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Boton3D(
                onClick = { alcance.launch { Actualizador.bajar(ctx, est.v) } },
                modifier = Modifier.fillMaxWidth(),
                relleno = RellenoCrema, canto = Col.CremaCanto,
            ) { TextoBoton("⬆️ Actualizar a la versión ${est.v.nombre}", 15, Col.TextoOscuro) }
            if (est.v.notas.isNotBlank()) Text(est.v.notas.take(300), fontSize = 12.sp, color = Col.TextoTenue)
        }
        is Actualizador.Estado.Bajando -> Column(
            modifier.fillMaxWidth().clip(forma).background(Color.Black.copy(alpha = 0.25f)).padding(12.dp),
        ) {
            Text("Bajando la versión ${est.v.nombre}… ${(est.progreso * 100).toInt()} %", fontSize = 14.sp, color = Col.Crema)
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f))) {
                Box(Modifier.fillMaxWidth(est.progreso.coerceIn(0f, 1f)).height(6.dp).background(Col.Oro))
            }
        }
        is Actualizador.Estado.Lista -> Boton3D(
            onClick = { Actualizador.instalar(ctx) }, modifier = modifier.fillMaxWidth(),
            relleno = RellenoCrema, canto = Col.CremaCanto,
        ) { TextoBoton("📲 Instalar la versión ${est.v.nombre}", 15, Col.TextoOscuro) }
        is Actualizador.Estado.Fallo -> Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(est.mensaje, fontSize = 13.sp, color = Color(0xFFFFB59E))
            Boton3D(
                onClick = { alcance.launch { Actualizador.bajar(ctx, est.v) } }, modifier = Modifier.fillMaxWidth(),
                relleno = RellenoCrema, canto = Col.CremaCanto,
            ) { TextoBoton("Intentar de nuevo", 15, Col.TextoOscuro) }
        }
        Actualizador.Estado.Nada -> if (siempre) Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Boton3D(
                onClick = {
                    buscando = true
                    alcance.launch { mensaje = Actualizador.buscar(); buscando = false }
                },
                modifier = Modifier.fillMaxWidth(),
                habilitado = !buscando,
                relleno = RellenoCrema, canto = Col.CremaCanto,
            ) { TextoBoton(if (buscando) "Buscando…" else "Buscar actualización", 15, Col.TextoOscuro) }
            Text(
                mensaje ?: "Versión de prueba ${BuildConfig.VERSION_NAME}. Las nuevas se bajan de GitHub.",
                fontSize = 12.sp, color = Col.TextoTenue, fontWeight = FontWeight.Normal,
            )
        }
    }
}
