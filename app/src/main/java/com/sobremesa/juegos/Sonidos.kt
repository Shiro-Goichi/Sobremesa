package com.sobremesa.juegos

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.random.Random

/** Sonidos de cartas grabados por el usuario: un barajeo y cinco golpes de carta. */
class Sonidos(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val barajeo = pool.load(ctx, R.raw.barajeo, 1)
    private val cartas = listOf(R.raw.carta1, R.raw.carta2, R.raw.carta3, R.raw.carta4, R.raw.carta5).map { pool.load(ctx, it, 1) }

    fun barajear() { pool.play(barajeo, 1f, 1f, 1, 0, 1f) }
    /** Uno de los cinco golpes al azar, para que no suene siempre igual. */
    fun carta() { pool.play(cartas[Random.nextInt(cartas.size)], 0.9f, 0.9f, 1, 0, 1f) }
    fun soltar() = pool.release()
}

@Composable
fun rememberSonidos(): Sonidos {
    val ctx = LocalContext.current
    val s = remember { Sonidos(ctx.applicationContext) }
    DisposableEffect(s) { onDispose { s.soltar() } }
    return s
}
