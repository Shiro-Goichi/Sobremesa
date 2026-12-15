package com.sobremesa.juegos.conquian

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ConquianTest {

    /** Las 40 cartas siguen ahí, sin repetirse, y todo lo bajado son juegos válidos. */
    private fun revisar(e: EstadoConquian) {
        val todas = e.manos.flatten() + e.bajadas.flatten().flatten() + e.mazo + e.tiradas + listOfNotNull(e.abierta?.carta)
        assertEquals(40, todas.size)
        assertEquals(40, todas.toSet().size)
        e.bajadas.flatten().forEach { assertNotNull("juego malo $it", ReglasConquian.agrupar(it)) }
        e.manos.indices.forEach { j -> assertTrue(e.manos[j].size + e.bajadas[j].sumOf { it.size } <= 9) }
    }

    /** Juega una partida entera con la computadora en todos los lugares. */
    private fun jugar(op: OpcionesConquian, semilla: Int, vigilar: (EstadoConquian, EstadoConquian) -> Unit = { _, _ -> }): EstadoConquian {
        val azar = Random(semilla)
        var e = ReglasConquian.nuevaPartida(op, semilla % 4, azar)
        var pasos = 0
        while (!e.terminada) {
            revisar(e)
            // Guardar y leer da lo mismo (sin los globos, que no se guardan)
            assertEquals(e.copy(avisos = List(e.jugadores) { "" }), GuardadoConquian.deTexto(GuardadoConquian.aTexto(e)))
            val antes = e
            e = if (e.fase == FaseConquian.FIN) ReglasConquian.siguienteMano(e, azar) else ReglasConquian.avanzar(e, azar)!!
            vigilar(antes, e)
            assertTrue("no termina", ++pasos < 30_000)
        }
        if (e.ganador >= 0) assertEquals(9, e.bajadas[e.ganador].sumOf { it.size })
        return e
    }

    @Test
    fun partidasCompletasCon2Con3YConLaBasura() {
        var clavadas = 0
        var reclamadas = 0
        for (n in 2..4) for (meta in listOf(1, 3)) repeat(40) { s ->
            val e = jugar(OpcionesConquian(n, meta, s % 2 == 0, s % 3 != 0), s) { antes, despues ->
                if (despues.fase == FaseConquian.PAGAR && antes.fase == FaseConquian.DECIDIR) clavadas++
                if (despues.fase == FaseConquian.DECIDIR) {
                    reclamadas++
                    // Gana el más cercano a la derecha de quien la soltó
                    assertEquals(antes.candidatos.first { it in despues.quieren }, despues.dueno)
                }
            }
            if (meta == 3) assertEquals(3, e.victorias.max())
        }
        assertTrue(clavadas > 20)
        assertTrue(reclamadas > 100)
    }

    @Test
    fun laBasuraEntraConLas8Primeras() {
        var entro = 0
        repeat(60) { s ->
            val azar = Random(s)
            var e = ReglasConquian.nuevaPartida(OpcionesConquian(4, 1, true, true), s % 4, azar)
            val quien = e.espera
            assertTrue(e.manos[quien].isEmpty())
            assertEquals(40 - 24, e.mazo.size)
            while (e.fase != FaseConquian.FIN && e.espera >= 0) {
                val antes = e.tiradas
                e = ReglasConquian.avanzar(e, azar)!!
                if (e.espera < 0) {
                    entro++
                    assertEquals(8, e.manos[quien].size)
                    assertTrue(e.manos[quien].toSet().containsAll(antes))
                }
            }
        }
        assertTrue(entro > 20)
    }

    @Test
    fun juegosValidosYNoValidos() {
        fun c(n: Int, palo: Int) = palo * 10 + n
        assertNotNull(ReglasConquian.agrupar(listOf(c(4, 0), c(4, 1), c(4, 3))))
        assertNotNull(ReglasConquian.agrupar(listOf(c(5, 2), c(6, 2), c(7, 2))))
        assertNull(ReglasConquian.agrupar(listOf(c(9, 0), c(0, 1), c(1, 1))))
        assertNull(ReglasConquian.agrupar(listOf(c(1, 0), c(2, 0), c(4, 0))))
        assertNull(ReglasConquian.agrupar(listOf(c(1, 0), c(1, 1))))
        val l = listOf(c(0, 0), c(1, 0), c(2, 0), c(3, 0), c(3, 1), c(3, 2), c(3, 3))
        assertEquals(2, ReglasConquian.agrupar(l)!!.size)
    }

    /** Tú tienes 0-1-2 de oros abajo; la compu 1 suelta el 3 de oros y tú lo reclamas. */
    private fun mesa(): EstadoConquian {
        val op = OpcionesConquian(3, 1, false, true)
        val manos = listOf(listOf(15, 25, 36, 37, 38), listOf(16, 18, 19, 20, 21, 22, 24, 26), listOf(4, 5, 6, 7, 8, 9, 10, 11))
        val usadas = (manos.flatten() + listOf(0, 1, 2, 3)).toSet()
        return EstadoConquian(
            op, manos, listOf(listOf(listOf(0, 1, 2)), emptyList(), emptyList()), (0 until 40).filter { it !in usadas }, emptyList(), 1,
            FaseConquian.MIRAR, abierta = Abierta(3, 1), victorias = listOf(0, 0, 0),
        )
    }

    @Test
    fun reclamarConPrioridadALaDerecha() {
        val r = ReglasConquian.noSirve(mesa())!!
        assertEquals(FaseConquian.RECLAMO, r.fase)
        assertEquals(listOf(2, 0), r.candidatos)
        // La compu 2 contesta sola; te espera a ti
        val c = ReglasConquian.avanzar(r, Random(1), humano = 0)!!
        assertEquals(listOf(0), c.pendientes)
        assertEquals(0, c.leToca)
        // Si los dos la quieren, gana la compu 2 (está más a la derecha de quien la soltó)
        val ambos = ReglasConquian.reclamar(ReglasConquian.reclamar(r, 2, true)!!, 0, true)!!
        assertEquals(2, ambos.dueno)
        // Nadie: se queda en la basura y saca el siguiente de quien la soltó
        val nadie = ReglasConquian.reclamar(ReglasConquian.reclamar(r, 2, false)!!, 0, false)!!
        assertEquals(FaseConquian.SACAR, nadie.fase)
        assertEquals(listOf(3), nadie.tiradas)
        assertEquals(2, nadie.turno)
    }

    @Test
    fun jugarlaOClavarla() {
        val r = ReglasConquian.noSirve(mesa())!!
        val mia = ReglasConquian.reclamar(ReglasConquian.reclamar(r, 2, false)!!, 0, true)!!
        assertEquals(FaseConquian.DECIDIR, mia.fase)
        // Jugarla: va con lo tuyo y luego tiras
        val baje = ReglasConquian.bajar(mia, emptyList())!!
        assertEquals(listOf(listOf(0, 1, 2, 3)), baje.bajadas[0])
        assertEquals(FaseConquian.TIRAR, baje.fase)
        assertNull(ReglasConquian.bajar(mia, listOf(36)))
        // Clavársela a otro: solo si le entra en lo que tiene abajo
        val otra = mesa().copy(bajadas = listOf(emptyList(), emptyList(), listOf(listOf(0, 1, 2))), manos = mesa().manos)
        val r2 = ReglasConquian.reclamar(ReglasConquian.reclamar(ReglasConquian.noSirve(otra)!!, 2, false)!!, 0, true)!!
        assertNull(ReglasConquian.clavar(r2, 1))
        val clave = ReglasConquian.clavar(r2, 2)!!
        assertEquals(listOf(listOf(0, 1, 2, 3)), clave.bajadas[2])
        assertEquals(FaseConquian.PAGAR, clave.fase)
        assertEquals(2, clave.leToca)
        // Paga con una de su mano y esa también se puede reclamar
        val pago = ReglasConquian.pagar(clave, 4)!!
        assertEquals(FaseConquian.RECLAMO, pago.fase)
        assertEquals(Abierta(4, 2), pago.abierta)
        assertEquals(7, pago.manos[2].size)
    }

    @Test
    fun seAcaboElTiempo() {
        val e = mesa().copy(fase = FaseConquian.SACAR, abierta = null, turno = 0)
        val tarde = ReglasConquian.sacarTarde(e)!!
        assertEquals(FaseConquian.RECLAMO, tarde.fase)
        assertEquals(e.mazo.last(), tarde.abierta!!.carta)
        assertEquals(listOf(1, 2), tarde.candidatos)
    }

    @Test
    fun juegoAvisaUnaVezAlTerminar() {
        repeat(20) { s ->
            val azar = Random(s)
            val avisos = mutableListOf<Int>()
            var guardado: EstadoConquian? = null
            val j = JuegoConquian(ReglasConquian.nuevaPartida(OpcionesConquian(3, 3, true, true), 0, azar), { guardado = it }, { avisos += it })
            var pasos = 0
            while (!j.estado.terminada) {
                if (j.estado.fase == FaseConquian.FIN) j.siguienteMano() else assertTrue(j.poner(ReglasConquian.avanzar(j.estado, azar)))
                assertTrue(++pasos < 30_000)
            }
            assertEquals(listOf(j.estado.ganador), avisos)
            assertNull(guardado)
        }
    }
}
