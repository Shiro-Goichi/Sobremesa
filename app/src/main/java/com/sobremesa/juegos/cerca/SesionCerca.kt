package com.sobremesa.juegos.cerca

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sobremesa.juegos.ajedrez.EN_RED
import com.sobremesa.juegos.ajedrez.Final
import com.sobremesa.juegos.ajedrez.GuardadoAjedrez
import com.sobremesa.juegos.ajedrez.JuegoAjedrez
import com.sobremesa.juegos.ajedrez.Mov
import com.sobremesa.juegos.ajedrez.PartidaAjedrez
import com.sobremesa.juegos.ajedrez.Pos
import com.sobremesa.juegos.ajedrez.ReglasAjedrez
import java.security.SecureRandom
import kotlin.random.Random

/** Versión de la "conversación" entre teléfonos: los dos deben tener la misma. */
const val VERSION_CERCA = 1
const val LARGO_NOMBRE = 14

/** Frases fijas para saludar (no hay chat libre, así nadie puede molestar). */
val SALUDOS = listOf("👋 ¡Hola!", "👏 ¡Buena jugada!", "😮 ¡Uy!", "🤔 Déjame pensar…", "🤝 ¡Buena partida!")

/** Deja un nombre corto y sin símbolos que confundan los mensajes. */
fun limpiarNombre(s: String): String {
    val l = s.filter { it != '|' && it != ';' && it != '~' && !it.isISOControl() && it.category != CharCategory.FORMAT }
        .trim().replace(Regex("\\s+"), " ")
    // Sin partir un emoji a la mitad
    return if (l.length <= LARGO_NOMBRE) l else l.take(LARGO_NOMBRE).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }.trim()
}

/** Lo que una mesa anuncia a los teléfonos cercanos. [color]: piezas del anfitrión, 0 blancas, 1 negras, 2 al azar. */
data class Anuncio(val etiqueta: String, val nombre: String, val color: Int)

/** Una mesa encontrada. [destino] lo entiende solo la [Red] que la encontró. */
data class MesaVista(val etiqueta: String, val nombre: String, val color: Int, val version: Int, val wifi: Boolean, val destino: Any)

/** Encontrarse y conectarse. Los avisos pueden llegar desde cualquier hilo. */
interface Red {
    fun abrirMesa(a: Anuncio, alLlegar: (Canal) -> Unit)
    /** Cambia lo que anuncia la mesa abierta, sin molestar a quien ya se conectó o va llegando. */
    fun cambiarAnuncio(a: Anuncio)
    fun cerrarMesa()
    fun buscar(alCambiar: (List<MesaVista>) -> Unit)
    fun dejarDeBuscar()
    fun conectar(m: MesaVista, alListo: (Canal?) -> Unit)
}

/** Partida en red guardada, para seguirla otro día con la misma persona. */
data class GuardadaCerca(
    val id: String, val ronda: Int, val anfitrion: Boolean, val rival: String,
    /** ¿Tengo tablas ofrecidas sin respuesta? */
    val ofreci: Boolean, val partida: PartidaAjedrez,
) {
    fun aTexto() = listOf(id, ronda, if (anfitrion) 1 else 0, rival, if (ofreci) 1 else 0, GuardadoAjedrez.aTexto(partida)).joinToString(";")

    companion object {
        fun deTexto(s: String): GuardadaCerca? = runCatching {
            val c = s.split(";", limit = 6)
            GuardadaCerca(c[0], c[1].toInt(), c[2] == "1", c[3], c[4] == "1", GuardadoAjedrez.deTexto(c[5])!!)
        }.getOrNull()
    }
}

enum class Fase { MENU, ESPERANDO, SOLICITUD, BUSCANDO, CONECTANDO, JUGANDO }

/**
 * Lleva todo lo de "Jugar cerca": abrir o buscar mesa, sentarse, mandar y
 * recibir jugadas, y volver a conectarse si se corta.
 *
 * Cada teléfono revisa las jugadas que le llegan con las reglas completas, así
 * que el otro no puede mandar una jugada ilegal ni mover las piezas ajenas.
 * Todo corre en un solo hilo (el de la pantalla), al que lleva [despachar].
 */
class SesionCerca(
    private val red: Red,
    private val despachar: (() -> Unit) -> Unit,
    private val programar: (Long, () -> Unit) -> Unit,
    private val guardar: (GuardadaCerca?) -> Unit,
    private val latido: Long = 3_000,
    private val paciencia: Long = 10_000,
) {
    var fase by mutableStateOf(Fase.MENU)
        private set
    var mesas by mutableStateOf<List<MesaVista>>(emptyList())
        private set
    /** Mensaje corto para la persona (por ejemplo, por qué no se pudo entrar). */
    var aviso by mutableStateOf<String?>(null)
    var rival by mutableStateOf("")
        private set
    var conectado by mutableStateOf(false)
        private set
    var porWifi by mutableStateOf(true)
        private set
    /** La otra persona salió a propósito (no fue una falla). */
    var rivalSalio by mutableStateOf(false)
        private set
    var juego by mutableStateOf<JuegoAjedrez?>(null)
        private set
    /** En la solicitud: ¿me tocan blancas a mí, que puse la mesa? */
    var tocanBlancas by mutableStateOf(true)
        private set
    var meOfrecenTablas by mutableStateOf(false)
        private set
    var ofreciTablas by mutableStateOf(false)
        private set
    var saludo by mutableStateOf<String?>(null)
    var quieroOtra by mutableStateOf(false)
        private set
    var rivalQuiereOtra by mutableStateOf(false)
        private set

    private var miNombre = ""
    private var color = 0
    private var id = ""
    private var ronda = 1
    private var anfitrion = false
    private var enlace: Enlace? = null
    /** Teléfonos que se conectaron pero todavía no se sientan. */
    private val visitas = mutableListOf<Enlace>()
    private var jugadaDeOferta = -1
    /** Sube al salir: los avisos atrasados de antes ya no cuentan. */
    private var turnoSesion = 0
    private var intentando = false

    // ------------------------------ Entrar ------------------------------

    fun crearMesa(nombre: String, color: Int) {
        salir()
        miNombre = nombre; this.color = color
        id = nuevoId(); ronda = 1; anfitrion = true
        fase = Fase.ESPERANDO
        anunciar()
    }

    /** Cambia con qué piezas juega quien puso la mesa, mientras espera. */
    fun cambiarColor(c: Int) {
        if (fase != Fase.ESPERANDO || c == color) return
        color = c
        anunciar()
    }

    fun buscarMesas(nombre: String) {
        salir()
        miNombre = nombre; anfitrion = false
        fase = Fase.BUSCANDO
        buscar()
    }

    fun seguirGuardada(nombre: String, g: GuardadaCerca) {
        salir()
        miNombre = nombre
        id = g.id; ronda = g.ronda; anfitrion = g.anfitrion; rival = g.rival
        armarJuego(g.partida)
        ofreciTablas = g.ofreci
        fase = Fase.JUGANDO
        if (anfitrion) anunciar() else buscar()
    }

    /** Vuelve a anunciar o a buscar (por ejemplo, después de prender el Bluetooth). */
    fun reiniciarRed() {
        when {
            fase == Fase.ESPERANDO || (fase == Fase.JUGANDO && anfitrion) -> anunciar()
            fase == Fase.BUSCANDO || (fase == Fase.JUGANDO && !conectado) -> buscar()
        }
    }

    private fun anunciar() {
        val t = turnoSesion
        red.cerrarMesa()
        red.abrirMesa(Anuncio(etiqueta(id), miNombre, color)) { canal ->
            despachar { if (t == turnoSesion) llego(canal) else canal.cerrar() }
        }
    }

    private fun buscar() {
        val t = turnoSesion
        red.dejarDeBuscar()
        mesas = emptyList()
        red.buscar { l -> despachar { if (t == turnoSesion) { mesas = l; intentarVolver() } } }
    }

    // ------------------------------ Quien pone la mesa ------------------------------

    private fun llego(canal: Canal) {
        if (visitas.size >= 4) { canal.cerrar(); return }
        val e = Enlace(canal, despachar, latido, paciencia)
        visitas += e
        e.alMensaje = { m -> if (m[0] == "HOLA") atenderHola(e, m) }
        e.alCerrar = { visitas -= e }
        e.empezar()
        // Quien no se presenta, no ocupa lugar
        programar(10_000) { despachar { if (visitas.remove(e)) e.cerrar() } }
    }

    private fun negar(e: Enlace, motivo: String) {
        visitas -= e
        e.enviar("NO", motivo)
        e.cerrar()
    }

    /** HOLA | versión | nombre | id | ronda | jugadas | final (los 4 últimos, vacíos si es nueva). */
    private fun atenderHola(e: Enlace, m: List<String>) {
        if (m.getOrNull(1) != "$VERSION_CERCA") return negar(e, "version")
        val nombre = limpiarNombre(m.getOrNull(2) ?: "").ifEmpty { "Invitado" }
        val suId = m.getOrNull(3) ?: ""
        when {
            fase == Fase.JUGANDO && suId == id -> volvio(e, m)
            fase == Fase.ESPERANDO && suId.isEmpty() -> {
                visitas -= e
                enlace = e
                e.alMensaje = {}
                e.alCerrar = {
                    if (enlace === e) { enlace = null; fase = Fase.ESPERANDO; aviso = "$nombre ya no está" }
                }
                rival = nombre
                tocanBlancas = when (color) { 0 -> true; 1 -> false; else -> Random.nextBoolean() }
                fase = Fase.SOLICITUD
            }
            else -> negar(e, "ocupada")
        }
    }

    fun aceptar() {
        val e = enlace ?: return
        if (fase != Fase.SOLICITUD) return
        armarJuego(PartidaAjedrez(EN_RED, jugadorBlancas = tocanBlancas))
        guardarAhora()
        fase = Fase.JUGANDO
        usar(e)
        mandarEmpieza()
    }

    fun rechazar() {
        val e = enlace ?: return
        if (fase != Fase.SOLICITUD) return
        enlace = null
        negar(e, "rechazo")
        fase = Fase.ESPERANDO
    }

    /** El invitado se volvió a conectar: se comparan las dos partidas y se sigue. */
    private fun volvio(e: Enlace, m: List<String>) {
        val suRonda = m.getOrNull(4)?.toIntOrNull() ?: return negar(e, "distinta")
        // Si ya empezamos otra y no se enteró, se le manda la nueva
        if (suRonda != ronda - 1 && (suRonda != ronda || !igualar(m.getOrNull(5), m.getOrNull(6)))) return negar(e, "distinta")
        visitas -= e
        enlace?.cerrar()
        usar(e)
        mandarEmpieza()
    }

    /** EMPIEZA | id | ronda | nombre | ¿invitado blancas? | jugadas | final */
    private fun mandarEmpieza() {
        val p = juego!!.partida
        enlace?.enviar("EMPIEZA", id, "$ronda", miNombre, if (p.jugadorBlancas) "0" else "1", jugadas(p), finalTexto(p.final))
        // Lo que se dijo antes del corte se perdió: se repite
        repetirPendientes()
    }

    // ------------------------------ Quien se une ------------------------------

    fun unirme(mesa: MesaVista) {
        if (fase != Fase.BUSCANDO) return
        if (mesa.version != VERSION_CERCA) { aviso = MOTIVOS["version"]; return }
        rival = mesa.nombre
        fase = Fase.CONECTANDO
        conectarA(mesa)
    }

    fun cancelarUnion() {
        if (fase != Fase.CONECTANDO) return
        buscarMesas(miNombre)
    }

    private fun conectarA(mesa: MesaVista) {
        val t = turnoSesion
        intentando = true
        red.conectar(mesa) { canal ->
            despachar {
                if (t != turnoSesion) { canal?.cerrar(); return@despachar }
                if (canal == null) { falloUnion("No se pudo conectar con la mesa"); return@despachar }
                val e = Enlace(canal, despachar, latido, paciencia)
                enlace = e
                e.alMensaje = { m -> recibirRespuesta(e, m) }
                e.alCerrar = { if (enlace === e) { enlace = null; falloUnion("Se cortó la conexión con la mesa") } }
                e.empezar()
                val p = juego?.partida
                if (p == null) e.enviar("HOLA", "$VERSION_CERCA", miNombre, "", "", "", "")
                else e.enviar("HOLA", "$VERSION_CERCA", miNombre, id, "$ronda", jugadas(p), finalTexto(p.final))
            }
        }
    }

    private fun falloUnion(texto: String) {
        intentando = false
        if (fase == Fase.CONECTANDO) {
            fase = Fase.BUSCANDO
            aviso = texto
            buscar()
        } else reintentarLuego()
    }

    private fun recibirRespuesta(e: Enlace, m: List<String>) {
        when (m[0]) {
            "NO" -> {
                enlace = null
                e.cerrar()
                val motivo = MOTIVOS[m.getOrNull(1)] ?: "No se pudo entrar a la mesa"
                if (fase == Fase.JUGANDO) aviso = motivo
                falloUnion(motivo)
            }
            "EMPIEZA" -> if (empezarInvitado(m)) {
                intentando = false
                red.dejarDeBuscar()
                fase = Fase.JUGANDO
                usar(e)
                repetirPendientes()
            } else {
                enlace = null
                e.cerrar()
                aviso = MOTIVOS["distinta"]
                falloUnion(MOTIVOS.getValue("distinta"))
            }
        }
    }

    private fun empezarInvitado(m: List<String>): Boolean {
        if (m.size < 7) return false
        val suRonda = m[2].toIntOrNull() ?: return false
        val blancas = m[4] == "1"
        val actual = juego
        if (actual != null) {
            if (m[1] != id) return false
            if (suRonda == ronda) return blancas == actual.partida.jugadorBlancas && igualar(m[5], m[6])
            // Otra partida solo si la mía ya terminó
            if (suRonda != ronda + 1 || !actual.terminada) return false
        }
        val base = PartidaAjedrez(EN_RED, jugadorBlancas = blancas)
        // Una partida nueva llega vacía, o con la primera jugada del anfitrión
        val movs = fusionar(emptyList(), leerJugadas(m[5]) ?: return false, blancas) ?: return false
        id = m[1].filter { it.isLetterOrDigit() }.take(32)
        ronda = suRonda
        rival = limpiarNombre(m[3]).ifEmpty { "Anfitrión" }
        armarJuego(base.copy(movs = movs))
        guardarAhora()
        return true
    }

    // ------------------------------ Jugando ------------------------------

    private fun armarJuego(p: PartidaAjedrez) {
        meOfrecenTablas = false; ofreciTablas = false; jugadaDeOferta = -1
        quieroOtra = false; rivalQuiereOtra = false
        juego = JuegoAjedrez(p, guardar = { if (it == null) guardar(null) else guardarAhora() }, alTerminar = {})
    }

    private fun guardarAhora() {
        val p = juego?.partida ?: return
        guardar(if (p.final != null) null else GuardadaCerca(id, ronda, anfitrion, rival, ofreciTablas, p))
    }

    private fun usar(e: Enlace) {
        enlace = e
        conectado = true; rivalSalio = false; porWifi = e.porWifi
        e.alMensaje = ::recibir
        e.alCerrar = { if (enlace === e) perdida() }
    }

    private fun perdida() {
        enlace = null
        conectado = false
        saludo = null
        // El anfitrión sigue con la mesa abierta; el invitado es quien busca
        if (!anfitrion) { intentando = false; buscar() }
    }

    /** Invitado: si la mesa de esta partida está a la vista, se conecta solo. */
    private fun intentarVolver() {
        if (fase != Fase.JUGANDO || anfitrion || conectado || intentando) return
        mesas.firstOrNull { it.etiqueta == etiqueta(id) && it.version == VERSION_CERCA }?.let(::conectarA)
    }

    private fun reintentarLuego() {
        val t = turnoSesion
        programar(3_000) { despachar { if (t == turnoSesion) intentarVolver() } }
    }

    private fun recibir(m: List<String>) {
        val j = juego ?: return
        val p = j.partida
        when (m[0]) {
            "JUEGA" -> {
                val n = m.getOrNull(1)?.toIntOrNull() ?: return
                if (n < p.movs.size) return  // repetida
                val mov = m.getOrNull(2)?.let { runCatching { Mov.deTexto(it) }.getOrNull() }
                val vale = n == p.movs.size && !j.terminada && !j.turnoPersona && mov != null && mov in ReglasAjedrez.legales(j.pos)
                // No cuadra: se corta, y al volver a conectarse se comparan las partidas
                if (!vale) { enlace?.cerrar(); perdida(); return }
                ofreciTablas = false
                j.jugar(mov!!)
            }
            "TABLAS?" -> if (!j.terminada) meOfrecenTablas = true
            "TABLAS_SI" -> if (ofreciTablas && !j.terminada) { ofreciTablas = false; j.tablas() }
            "TABLAS_NO" -> if (ofreciTablas) { ofreciTablas = false; guardarAhora(); aviso = "$rival prefiere seguir jugando" }
            "RINDE" -> if (!j.terminada) j.terminar(Final(if (p.jugadorBlancas) 1 else -1, RENDICION))
            "SALUDO" -> saludo = m.getOrNull(1)?.toIntOrNull()?.let(SALUDOS::getOrNull)
            "OTRA" -> if (j.terminada) { rivalQuiereOtra = true; quizaOtra() }
            // Otra partida en la misma mesa (solo la manda quien puso la mesa)
            "EMPIEZA" -> if (!anfitrion) empezarInvitado(m)
            "ADIOS" -> { enlace?.cerrar(); rivalSalio = true; perdida() }
        }
    }

    fun jugar(m: Mov) {
        val j = juego ?: return
        if (!conectado || !j.turnoPersona) return
        val n = j.partida.movs.size
        j.jugar(m)
        if (j.partida.movs.size == n) return
        meOfrecenTablas = false  // mover es decir que no
        enlace?.enviar("JUEGA", "$n", m.aTexto())
    }

    /** Se pueden ofrecer tablas una vez por jugada, para no fastidiar. */
    val puedeOfrecer: Boolean
        get() = conectado && !ofreciTablas && juego?.let { !it.terminada && it.partida.movs.size != jugadaDeOferta } == true

    fun ofrecerTablas() {
        if (!puedeOfrecer) return
        if (meOfrecenTablas) return responderTablas(true)
        jugadaDeOferta = juego!!.partida.movs.size
        ofreciTablas = true
        guardarAhora()
        enlace?.enviar("TABLAS?")
    }

    fun responderTablas(si: Boolean) {
        if (!meOfrecenTablas || !conectado) return
        meOfrecenTablas = false
        if (si) juego?.tablas()
        enlace?.enviar(if (si) "TABLAS_SI" else "TABLAS_NO")
    }

    fun rendirse() {
        val j = juego ?: return
        if (j.terminada) return
        j.terminar(Final(if (j.partida.jugadorBlancas) -1 else 1, RENDICION))
        enlace?.enviar("RINDE")
    }

    fun saludar(i: Int) { enlace?.enviar("SALUDO", "$i") }

    fun otraPartida() {
        if (juego?.terminada != true || !conectado || quieroOtra) return
        quieroOtra = true
        enlace?.enviar("OTRA")
        quizaOtra()
    }

    /** Cuando los dos quieren, quien puso la mesa arranca la nueva con los colores cambiados. */
    private fun quizaOtra() {
        if (!anfitrion || !quieroOtra || !rivalQuiereOtra) return
        ronda++
        armarJuego(PartidaAjedrez(EN_RED, jugadorBlancas = !juego!!.partida.jugadorBlancas))
        guardarAhora()
        mandarEmpieza()
    }

    private fun repetirPendientes() {
        if (ofreciTablas && juego?.terminada == false) enlace?.enviar("TABLAS?")
        if (quieroOtra) enlace?.enviar("OTRA")
    }

    // ------------------------------ Salir ------------------------------

    /** Deja todo y vuelve al menú. Si había partida sin terminar, ya quedó guardada. */
    fun salir() {
        turnoSesion++
        if (fase == Fase.JUGANDO) guardarAhora()
        red.cerrarMesa()
        red.dejarDeBuscar()
        enlace?.let { if (conectado) it.enviar("ADIOS"); it.cerrar() }
        enlace = null
        visitas.forEach { it.cerrar() }
        visitas.clear()
        fase = Fase.MENU
        mesas = emptyList(); juego = null; rival = ""; id = ""
        conectado = false; rivalSalio = false; intentando = false
        aviso = null; saludo = null
        meOfrecenTablas = false; ofreciTablas = false; quieroOtra = false; rivalQuiereOtra = false
    }

    // ------------------------------ Comparar partidas ------------------------------

    /** Pone mi partida al día con la del otro teléfono. false si no se pueden juntar. */
    private fun igualar(jugadas: String?, final: String?): Boolean {
        val j = juego ?: return false
        val movs = fusionar(j.partida.movs, leerJugadas(jugadas ?: "") ?: return false, j.partida.jugadorBlancas) ?: return false
        if (movs.size > j.partida.movs.size) { ofreciTablas = false; j.jugar(movs.last()) }
        if (!j.terminada && !final.isNullOrEmpty()) {
            val g = final.substringBefore("~").toIntOrNull()
            val motivo = final.substringAfter("~")
            val ganoYo = if (j.partida.jugadorBlancas) 1 else -1
            // Solo se le cree si se rindió, o si aceptó las tablas que yo ofrecí
            if (motivo == RENDICION && g == ganoYo) j.terminar(Final(ganoYo, RENDICION))
            else if (g == 0 && ofreciTablas) { ofreciTablas = false; j.tablas() }
            else return false
        }
        return true
    }

    companion object {
        const val RENDICION = "Rendición"

        private val MOTIVOS = mapOf(
            "version" to "Los dos necesitan la misma versión de Sobremesa",
            "ocupada" to "Esa mesa ya está ocupada",
            "rechazo" to "Esta vez no te aceptaron en la mesa",
            "distinta" to "La partida guardada no coincide con la del otro teléfono",
        )

        fun etiqueta(id: String) = id.take(6)

        private fun nuevoId() = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

        private fun jugadas(p: PartidaAjedrez) = p.movs.joinToString(",") { it.aTexto() }
        private fun finalTexto(f: Final?) = f?.let { "${it.ganador}~${it.motivo}" } ?: ""
        private fun leerJugadas(s: String): List<Mov>? =
            if (s.isEmpty()) emptyList() else runCatching { s.split(",").map(Mov::deTexto) }.getOrNull()

        /**
         * Junta dos versiones de la misma partida. Solo pueden diferir en la última
         * jugada (la que se perdió con el corte), y esa debe ser de quien la trae.
         */
        fun fusionar(mias: List<Mov>, suyas: List<Mov>, soyBlancas: Boolean): List<Mov>? {
            fun deBlancas(i: Int) = i % 2 == 0
            return when {
                mias == suyas -> mias
                suyas.size == mias.size + 1 && suyas.dropLast(1) == mias && deBlancas(mias.size) != soyBlancas -> {
                    val pos = mias.fold(Pos.inicial()) { p, m -> ReglasAjedrez.hacer(p, m) }
                    if (suyas.last() in ReglasAjedrez.legales(pos)) suyas else null
                }
                mias.size == suyas.size + 1 && mias.dropLast(1) == suyas && deBlancas(suyas.size) == soyBlancas -> mias
                else -> null
            }
        }
    }
}
