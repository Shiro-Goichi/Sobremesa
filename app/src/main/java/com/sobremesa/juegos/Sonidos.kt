package com.sobremesa.juegos

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Sonidos de cartas grabados por el usuario: un barajeo y cinco golpes de carta. */
class Sonidos(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    @Volatile private var cargados = 0
    init { pool.setOnLoadCompleteListener { _, _, _ -> cargados++ } }
    private val barajeo = pool.load(ctx, R.raw.barajeo, 1)
    private val cartas = listOf(R.raw.carta1, R.raw.carta2, R.raw.carta3, R.raw.carta4, R.raw.carta5).map { pool.load(ctx, it, 1) }

    /** Espera (hasta 2 s) a que estén cargados, para que suenen a tiempo. */
    suspend fun listos() { var t = 0; while (cargados < 1 + cartas.size && t < 2_000) { delay(50); t += 50 } }
    fun barajear() { pool.play(barajeo, 1f, 1f, 1, 0, 1f) }
    /** Uno de los cinco golpes al azar, para que no suene siempre igual. */
    fun carta() { pool.play(cartas[Random.nextInt(cartas.size)], 0.9f, 0.9f, 1, 0, 1f) }
    fun soltar() = pool.release()

    companion object {
        /** Lo que dura la grabación del barajeo. */
        const val BARAJEO_MS = 1_600L
    }
}

@Composable
fun rememberSonidos(): Sonidos {
    val ctx = LocalContext.current
    val s = remember { Sonidos(ctx.applicationContext) }
    DisposableEffect(s) { onDispose { s.soltar() } }
    return s
}
