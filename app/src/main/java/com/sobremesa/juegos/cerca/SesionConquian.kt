package com.sobremesa.juegos.cerca

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sobremesa.juegos.conquian.EstadoConquian
import com.sobremesa.juegos.conquian.FaseConquian
import com.sobremesa.juegos.conquian.GuardadoConquian
import com.sobremesa.juegos.conquian.Jugada
import com.sobremesa.juegos.conquian.OCULTA
import com.sobremesa.juegos.conquian.OpcionesConquian
import com.sobremesa.juegos.conquian.ReglasConquian
import com.sobremesa.juegos.conquian.aplicar
import com.sobremesa.juegos.conquian.duracionReparto
import com.sobremesa.juegos.conquian.fresca
import com.sobremesa.juegos.conquian.jugadaTarde
import com.sobremesa.juegos.conquian.vistaDe
import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/** Versión de la "conversación" del Conquián: todos en la mesa deben tener la misma. */
const val VERSION_CONQUIAN = 1
private const val VOLVIO = 100
private const val POR_COMPU = 101

/** Cómo está la mesa, metido en un solo número para que quepa en el anuncio. */
data class MesaConquian(val meta: Int, val sentados: Int, val jugando: Boolean) {
    fun aNumero() = (if (meta > 1) 1 else 0) + sentados * 4 + (if (jugando) 32 else 0)

    companion object {
        fun deNumero(n: Int) = MesaConquian(if (n and 1 != 0) 3 else 1, (n shr 2) and 7, n and 32 != 0)
    }
}

/** Mesa de Conquián guardada para seguirla otro día (igual que la del dominó). */
data class GuardadaConquian(
    val id: String, val anfitrion: Boolean, val con: String, val llave: String = "",
    val paso: Int = 0, val sillas: List<SillaGuardada> = emptyList(), val estado: EstadoConquian? = null,
) {
    fun aTexto() = listOf(
        id, if (anfitrion) 1 else 0, con, llave, paso,
        sillas.joinToString(";") { "${it.nombre}~${it.llave}~${if (it.compu) 1 else 0}~${if (it.sustituto) 1 else 0}" },
        estado?.let(GuardadoConquian::aTexto) ?: "",
    ).joinToString("\n")

    companion object {
        fun deTexto(t: String): GuardadaConquian? = runCatching {
            val c = t.split("\n")
            require(c.size == 7)
            val g = GuardadaConquian(
                c[0], c[1] == "1", c[2], c[3], c[4].toInt(),
                if (c[5].isEmpty()) emptyList() else c[5].split(";").map { s ->
                    s.split("~").let { SillaGuardada(it[0], it[1], it[2] == "1", it[3] == "1") }
                },
                c[6].takeIf { it.isNotEmpty() }?.let { GuardadoConquian.deTexto(it)!! },
            )
            require(if (g.anfitrion) g.estado!!.jugadores == g.sillas.size else g.llave.isNotEmpty())
            g
        }.getOrNull()
    }
}

/**
 * Mesa de Conquián para 2 a 4 teléfonos. El teléfono de quien pone la mesa baraja,
 * revisa cada jugada con las reglas, lleva los relojes y hace jugar a la compu.
 * A cada quien le manda la partida vista desde su lugar: sin las cartas de los demás,
 * sin el mazo y sin la carta que otro está mirando.
 * Todo corre en un solo hilo (el de la pantalla), al que lleva [despachar].
 */
class SesionConquian(
    private val red: Red,
    private val despachar: (() -> Unit) -> Unit,
    private val programar: (Long, () -> Unit) -> Unit,
    private val guardar: (GuardadaConquian?) -> Unit,
    private val latido: Long = 3_000,
    private val paciencia: Long = 10_000,
    private val azar: Random = SecureRandom().asKotlinRandom(),
) {
    var fase by mutableStateOf(FaseDomino.MENU)
        private set
    var anfitrion by mutableStateOf(false)
        private set
    var mesas by mutableStateOf<List<MesaVista>>(emptyList())
        private set
    var aviso by mutableStateOf<String?>(null)
    var duenio by mutableStateOf("")
        private set

    // ---- Sala ----
    /** 1: una mano; 3: gana quien gane 3 manos. */
    var meta by mutableStateOf(1)
        private set
    var cambio by mutableStateOf(true)
        private set
    var conReloj by mutableStateOf(true)
        private set
    var sala by mutableStateOf<List<Sentado?>>(List(4) { null })
        private set
    var miSilla by mutableStateOf(0)
        private set

    // ---- Partida (siempre vista desde mi lugar, que es el 0) ----
    var vista by mutableStateOf<EstadoConquian?>(null)
        private set
    var sentados by mutableStateOf<List<Sentado>>(emptyList())
        private set
    /** Lugares que ya pasaron su carta en el cambio. */
    var cambiaron by mutableStateOf<Set<Int>>(emptySet())
        private set
    var dichos by mutableStateOf<Map<Int, String>>(emptyMap())
        private set
    var conectado by mutableStateOf(false)
        private set
    var porWifi by mutableStateOf(true)
        private set
    var duenioSalio by mutableStateOf(false)
        private set
    /** Invitado: ya mandé mi jugada y espero la respuesta. */
    var esperando by mutableStateOf(false)
        private set

    val faltaAlguien get() = sentados.any { it.falta != 0 }
    /** Puedo tocar mis cartas y botones ahora. */
    val puedoJugar get() = vista != null && !faltaAlguien && !esperando && (anfitrion || conectado)
    val puedeRepartir get() = sala.count { it != null } >= 2

    private var miNombre = ""
    private var id = ""
    private var paso = 0
    private var turnoSesion = 0
    private var reloj = 0

    // ------------------------------ Quien pone la mesa ------------------------------

    private class Silla(val nombre: String, val llave: String, val compu: Boolean) {
        var enlace: Enlace? = null
        var sustituto = false
        var salio = false
        val falta get() = if (llave.isEmpty() || sustituto || enlace != null) 0 else if (salio) 2 else 1
        fun visto() = Sentado(nombre, compu || sustituto, falta)
    }

    private val sillas = arrayOfNulls<Silla>(4)
    private var jugadores: List<Silla> = emptyList()
    /** La partida con todas las cartas: nunca sale de este teléfono ni se enseña en la pantalla. */
    private var completo: EstadoConquian? = null
    /** Cartas escogidas para el cambio, por lugar. */
    private val escogidas = mutableMapOf<Int, Int>()
    private val visitas = mutableListOf<Enlace>()
    private var anunciado = -1

    fun crearMesa(nombre: String, meta: Int, cambio: Boolean, conReloj: Boolean) {
        salir()
        miNombre = nombre; duenio = nombre; this.meta = meta; this.cambio = cambio; this.conReloj = conReloj
        id = azarTexto(); anfitrion = true
        sillas[0] = Silla(nombre, "", false)
        fase = FaseDomino.SALA
        abrir()
        publicarSala()
    }

    private fun anuncio(): Anuncio {
        val n = if (fase == FaseDomino.JUGANDO) jugadores.size else sillas.count { it != null }
        return Anuncio(SesionDomino.etiqueta(id), miNombre, MesaConquian(meta, n, fase == FaseDomino.JUGANDO).aNumero())
    }

    private fun abrir() {
        val t = turnoSesion
        val a = anuncio()
        anunciado = a.color
        red.cerrarMesa()
        red.abrirMesa(a) { canal -> despachar { if (t == turnoSesion) llego(canal) else canal.cerrar() } }
    }

    private fun anunciarCambio() {
        val a = anuncio()
        if (a.color == anunciado) return
        anunciado = a.color
        red.cambiarAnuncio(a)
    }

    private fun publicarSala() {
        sala = sillas.map { it?.visto() }
        anunciarCambio()
        sillas.forEachIndexed { i, s ->
            s?.enlace?.enviar("SALA", id, "$i", "$meta", if (cambio) "1" else "0", if (conReloj) "1" else "0", sala.joinToString(";") { it?.aTexto() ?: "" })
        }
    }

    private val enSala get() = anfitrion && fase == FaseDomino.SALA

    fun cambiarMeta(v: Int) { if (enSala && v != meta) { meta = v; publicarSala() } }
    fun cambiarCambio(v: Boolean) { if (enSala && v != cambio) { cambio = v; publicarSala() } }
    fun cambiarReloj(v: Boolean) { if (enSala && v != conReloj) { conReloj = v; publicarSala() } }

    /** Silla libre: se sienta la compu. Silla de la compu: se quita. */
    fun tocarSilla(i: Int) {
        if (!enSala || i !in 1..3) return
        val s = sillas[i]
        when {
            s == null -> {
                val nombre = (1..3).map { if (it == 1) "Compu" else "Compu $it" }.first { n -> sillas.none { it?.compu == true && it.nombre == n } }
                sillas[i] = Silla(nombre, "", true)
            }
            s.compu -> sillas[i] = null
            else -> return
        }
        publicarSala()
    }

    fun levantar(i: Int) {
        if (!enSala || i !in 1..3) return
        val e = sillas[i]?.enlace ?: return
        sillas[i] = null
        e.enviar("NO", "retiro")
        e.cerrar()
        publicarSala()
    }

    private fun llego(canal: Canal) {
        if (visitas.size >= 6) { canal.cerrar(); return }
        val e = Enlace(canal, despachar, latido, paciencia)
        visitas += e
        e.alMensaje = { m -> if (m[0] == "HOLA") atenderHola(e, m) }
        e.alCerrar = { visitas -= e }
        e.empezar()
        programar(10_000) { despachar { if (visitas.remove(e)) e.cerrar() } }
    }

    private fun negar(e: Enlace, motivo: String) {
        visitas -= e
        e.enviar("NO", motivo)
        e.cerrar()
    }

    /** HOLA | versión | nombre | llave | id de la mesa (vacío si es nueva) */
    private fun atenderHola(e: Enlace, m: List<String>) {
        if (m.getOrNull(1) != "$VERSION_CONQUIAN") return negar(e, "version")
        val nombre = limpiarNombre(m.getOrNull(2) ?: "").ifEmpty { "Invitado" }
        val llave = m.getOrNull(3)?.takeIf { l -> l.length == 32 && l.all { it.isLetterOrDigit() } } ?: return negar(e, "distinta")
        val suId = m.getOrNull(4) ?: ""
        when {
            suId.isEmpty() && fase == FaseDomino.SALA -> {
                val i = listOf(2, 1, 3).firstOrNull { sillas[it] == null } ?: return negar(e, "llena")
                if (sillas.any { it?.llave == llave }) return negar(e, "distinta")
                val s = Silla(nombre, llave, false)
                sillas[i] = s
                usar(s, e)
                publicarSala()
            }
            suId == id && fase == FaseDomino.JUGANDO -> {
                val s = jugadores.firstOrNull { it.llave == llave } ?: return negar(e, "distinta")
                val faltaba = s.sustituto || s.enlace == null
                s.enlace?.cerrar()
                s.sustituto = false
                usar(s, e)
                publicar()
                if (faltaba) decir(jugadores.indexOf(s), VOLVIO)
            }
            else -> negar(e, if (fase == FaseDomino.SALA) "distinta" else "jugando")
        }
    }

    private fun usar(s: Silla, e: Enlace) {
        visitas -= e
        s.enlace = e
        s.salio = false
        e.alMensaje = { m -> if (s.enlace === e) deInvitado(s, m) }
        e.alCerrar = { if (s.enlace === e) seFue(s, false) }
    }

    private fun seFue(s: Silla, aProposito: Boolean) {
        s.enlace?.let { if (aProposito) it.cerrar() }
        s.enlace = null
        s.salio = aProposito
        if (fase == FaseDomino.JUGANDO) return publicar()
        val i = sillas.indexOf(s)
        if (i > 0) { sillas[i] = null; publicarSala() }
    }

    private fun deInvitado(s: Silla, m: List<String>) {
        val j = jugadores.indexOf(s)
        when (m[0]) {
            "ADIOS" -> seFue(s, true)
            "SALUDO" -> if (j >= 0) m.getOrNull(1)?.toIntOrNull()?.takeIf { it in FRASES.indices }?.let { decir(j, it) }
            "HACE" -> {
                if (j < 0) return
                val a = Jugada.deTexto(m.getOrNull(2) ?: "")
                // El cambio y el reclamo los contestan todos a la vez: ahí no importa el paso
                val vale = a != null && (m.getOrNull(1) == "$paso" || a is Jugada.Cambio || a is Jugada.Reclamo)
                // Si no vale, se le manda otra vez cómo va la partida
                if (!vale || !aplicarDe(j, a!!)) mandarEstado(j)
            }
        }
    }

    fun repartir() {
        if (!enSala || !puedeRepartir) return
        jugadores = sillas.filterNotNull()
        fase = FaseDomino.JUGANDO
        nuevaPartida()
        anunciarCambio()
    }

    private fun nuevaPartida() {
        escogidas.clear()
        completo = ReglasConquian.nuevaPartida(OpcionesConquian(jugadores.size, meta, cambio, conReloj), azar = azar)
        paso++
        publicar()
    }

    /** Solo quien puso la mesa reparte la siguiente mano. */
    fun siguienteMano() {
        val e = completo ?: return
        if (e.fase != FaseConquian.FIN || e.terminada) return
        escogidas.clear()
        completo = ReglasConquian.siguienteMano(e, azar)
        paso++
        publicar()
    }

    fun otraPartida() { if (completo?.terminada == true) nuevaPartida() }

    /** La compu juega por quien falta, hasta que regrese. */
    fun ponerCompu() {
        val faltan = jugadores.filter { it.falta != 0 }
        if (!anfitrion || faltan.isEmpty()) return
        faltan.forEach { it.sustituto = true }
        publicar()
        faltan.forEach { decir(jugadores.indexOf(it), POR_COMPU) }
    }

    /** Lugares donde decide una persona (la compu no juega por ellos). */
    private fun humanos() = jugadores.indices.filter { !jugadores[it].compu && !jugadores[it].sustituto }.toSet()

    private fun aplicarDe(j: Int, a: Jugada): Boolean {
        val e = completo ?: return false
        if (faltaAlguien) return false
        if (a is Jugada.Cambio) {
            if (ReglasConquian.aplicar(e, j, a) == null || j in escogidas) return false
            escogidas[j] = a.carta
            cerrarCambio()
            return true
        }
        poner(ReglasConquian.aplicar(e, j, a) ?: return false)
        return true
    }

    /** Cuando todas las personas escogieron su carta, se pasan todas a la vez. */
    private fun cerrarCambio() {
        val e = completo ?: return
        if (humanos().any { e.juega(it) && it !in escogidas }) return publicar()
        poner(ReglasConquian.cambiar(e, escogidas.toMap(), azar) ?: return publicar())
    }

    private fun poner(nuevo: EstadoConquian) {
        completo = nuevo
        if (nuevo.fase != FaseConquian.CAMBIO) escogidas.clear()
        paso++
        publicar()
    }

    /** Enseña cómo va la partida, la guarda, la manda a todos y pone a correr a la compu y los relojes. */
    private fun publicar() {
        val e = completo ?: return
        vista = e.vistaDe(0)
        sentados = jugadores.map { it.visto() }
        cambiaron = escogidas.keys.toSet()
        guardarAnfitrion()
        jugadores.indices.forEach(::mandarEstado)
        val k = ++reloj
        if (e.fase == FaseConquian.FIN || faltaAlguien) return
        // Mientras se reparte en las pantallas nadie juega
        val reparto = if (fresca(e)) duracionReparto(e, true) else 0L
        ReglasConquian.avanzar(e, humanos(), azar)?.let { siguiente ->
            val pausa = when {
                e.avisos.contains("¡Entro!") && e.fase == FaseConquian.SACAR -> 1_800L
                e.fase == FaseConquian.RECLAMO -> 700L
                e.fase == FaseConquian.MIRAR -> 1_300L
                else -> 950L
            }
            programar(reparto + pausa) { despachar { if (k == reloj && completo === e) poner(siguiente) } }
            return
        }
        // Reloj de las personas: si alguien no contesta a tiempo, se juega solo (con un poco de margen)
        if (!e.op.reloj || e.fase !in CON_RELOJ_RED) return
        val segundos = if (e.fase == FaseConquian.CAMBIO) 30 else ReglasConquian.SEGUNDOS
        programar(reparto + segundos * 1_000L + 2_500) { despachar { if (k == reloj && completo === e) vencer() } }
    }

    /** Se acabó el tiempo: cada persona que faltaba "contesta" lo de siempre. */
    private fun vencer() {
        val e = completo ?: return
        val gente = humanos()
        when (e.fase) {
            FaseConquian.CAMBIO -> {
                gente.filter { e.juega(it) && it !in escogidas }.forEach { j -> e.manos[j].randomOrNull(azar)?.let { escogidas[j] = it } }
                cerrarCambio()
            }
            FaseConquian.RECLAMO -> poner(gente.filter { it in e.pendientes }.fold(e) { r, j -> ReglasConquian.reclamar(r, j, false) ?: r })
            else -> {
                val j = if (e.fase == FaseConquian.DECIDIR) e.dueno else e.turno
                val a = jugadaTarde(e.vistaDe(j)) ?: return
                ReglasConquian.aplicar(e, j, a)?.let(::poner)
            }
        }
    }

    private fun guardarAnfitrion() {
        val e = completo ?: return
        guardar(if (e.terminada) null else GuardadaConquian(
            id, true, jugadores.filter { it.llave.isNotEmpty() }.joinToString(", ") { it.nombre }.ifEmpty { "la compu" }, "", paso,
            jugadores.map { SillaGuardada(it.nombre, it.llave, it.compu, it.sustituto) }, e,
        ))
    }

    /** ESTADO | id | paso | gente | globos | ya pasaron | partida (20 campos). Todo girado para el jugador [j]. */
    private fun mandarEstado(j: Int) {
        val enlace = jugadores[j].enlace ?: return
        val v = completo!!.vistaDe(j)
        val n = jugadores.size
        enlace.enviar(
            "ESTADO", id, "$paso",
            (0 until n).joinToString(";") { jugadores[(it + j) % n].visto().aTexto() },
            v.avisos.joinToString("~"),
            escogidas.keys.joinToString(" ") { "${(it - j + n) % n}" },
            GuardadoConquian.aTexto(v),
        )
    }

    private fun decir(j: Int, codigo: Int) {
        val n = jugadores.size
        mostrarDicho(j, codigo)
        jugadores.forEachIndexed { k, s -> if (k != j || codigo >= VOLVIO) s.enlace?.enviar("DICE", "${(j - k + n) % n}", "$codigo") }
    }

    // ------------------------------ Quien se sienta ------------------------------

    private var enlace: Enlace? = null
    private var llave = ""
    private var intentando = false
    private var yaGuarde = false

    fun buscarMesas(nombre: String) {
        salir()
        miNombre = nombre
        llave = azarTexto()
        fase = FaseDomino.BUSCANDO
        buscar()
    }

    private fun buscar() {
        val t = turnoSesion
        red.dejarDeBuscar()
        mesas = emptyList()
        red.buscar { l -> despachar { if (t == turnoSesion) { mesas = l; intentarVolver() } } }
    }

    fun sentarme(m: MesaVista) {
        if (fase != FaseDomino.BUSCANDO) return
        if (m.version != VERSION_CONQUIAN) { aviso = MOTIVOS["version"]; return }
        duenio = m.nombre
        fase = FaseDomino.CONECTANDO
        conectarA(m)
    }

    fun cancelar() { if (fase == FaseDomino.CONECTANDO) buscarMesas(miNombre) }

    private fun conectarA(m: MesaVista) {
        val t = turnoSesion
        intentando = true
        red.conectar(m) { canal ->
            despachar {
                if (t != turnoSesion) { canal?.cerrar(); return@despachar }
                if (canal == null) { fallo("No se pudo conectar con la mesa"); return@despachar }
                val e = Enlace(canal, despachar, latido, paciencia)
                enlace = e
                e.alMensaje = { x -> if (enlace === e) deAnfitrion(e, x) }
                e.alCerrar = { if (enlace === e) fallo("Se cortó la conexión con la mesa") }
                e.empezar()
                e.enviar("HOLA", "$VERSION_CONQUIAN", miNombre, llave, if (fase == FaseDomino.JUGANDO) id else "")
            }
        }
    }

    private fun fallo(texto: String?) {
        enlace = null
        intentando = false
        conectado = false
        esperando = false
        if (fase != FaseDomino.JUGANDO) {
            fase = FaseDomino.BUSCANDO
            aviso = texto
            return buscar()
        }
        val t = turnoSesion
        if (mesas.isEmpty()) buscar()
        programar(3_000) { despachar { if (t == turnoSesion) intentarVolver() } }
    }

    private fun intentarVolver() {
        if (fase != FaseDomino.JUGANDO || anfitrion || conectado || intentando) return
        mesas.firstOrNull { it.etiqueta == SesionDomino.etiqueta(id) && it.version == VERSION_CONQUIAN }?.let(::conectarA)
    }

    private fun deAnfitrion(e: Enlace, m: List<String>) {
        when (m[0]) {
            "NO" -> {
                val motivo = MOTIVOS[m.getOrNull(1)] ?: "No se pudo entrar a la mesa"
                e.cerrar()
                if (fase == FaseDomino.JUGANDO) aviso = motivo
                fallo(motivo)
            }
            "SALA" -> if (fase != FaseDomino.JUGANDO) runCatching {
                val gente = m[6].split(";").map { if (it.isEmpty()) null else Sentado.deTexto(it) }
                require(gente.size == 4 && m[2].toInt() in 1..3 && m[1].length == 32 && m[3].toInt() in 1..9)
                id = m[1]; miSilla = m[2].toInt(); meta = m[3].toInt(); cambio = m[4] == "1"; conReloj = m[5] == "1"; sala = gente
                gente[0]?.let { duenio = it.nombre }
                entre(e)
                fase = FaseDomino.SALA
            }
            "ESTADO" -> if (leerEstado(m)) {
                entre(e)
                fase = FaseDomino.JUGANDO
                val seguira = vista?.terminada == false
                if (seguira != yaGuarde) {
                    yaGuarde = seguira
                    guardar(if (seguira) GuardadaConquian(id, false, duenio, llave) else null)
                }
            }
            "DICE" -> {
                val lugar = m.getOrNull(1)?.toIntOrNull() ?: return
                m.getOrNull(2)?.toIntOrNull()?.let { mostrarDicho(lugar, it) }
            }
            "ADIOS" -> {
                e.cerrar()
                duenioSalio = true
                fallo("$duenio quitó la mesa")
            }
        }
    }

    private fun entre(e: Enlace) {
        if (conectado) return
        conectado = true; intentando = false; duenioSalio = false
        porWifi = e.porWifi
        aviso = null
        red.dejarDeBuscar()
        mesas = emptyList()
    }

    private fun leerEstado(m: List<String>): Boolean = runCatching {
        require(m[1] == id)
        val gente = m[3].split(";").map(Sentado::deTexto)
        val globos = m[4].split("~").map { it.take(16) }
        val listos = if (m[5].isBlank()) emptySet() else m[5].split(" ").map { it.toInt() }.toSet()
        val e = GuardadoConquian.deTexto(m.drop(6).joinToString("|"))!!
        require(coherente(e) && gente.size == e.jugadores && globos.size == e.jugadores && listos.all { it in gente.indices })
        paso = m[2].toInt()
        meta = e.op.meta; cambio = e.op.cambio; conReloj = e.op.reloj
        vista = e.copy(avisos = globos); sentados = gente; cambiaron = listos
        esperando = false
    }.isSuccess

    // ------------------------------ Jugar ------------------------------

    /** Tu jugada (tú eres el lugar 0). Devuelve false si no vale. */
    fun hacer(a: Jugada): Boolean {
        val e = vista ?: return false
        if (!puedoJugar || ReglasConquian.aplicar(e, 0, a) == null) return false
        if (a is Jugada.Cambio && 0 in cambiaron) return false
        if (anfitrion) return aplicarDe(0, a)
        esperando = true
        enlace?.enviar("HACE", "$paso", a.aTexto())
        return true
    }

    fun saludar(i: Int) {
        if (i !in FRASES.indices) return
        if (anfitrion) decir(0, i)
        else if (conectado) { mostrarDicho(0, i); enlace?.enviar("SALUDO", "$i") }
    }

    private fun mostrarDicho(lugar: Int, codigo: Int) {
        val texto = when (codigo) { VOLVIO -> "¡Ya volví!"; POR_COMPU -> "Juega la compu"; else -> FRASES.getOrNull(codigo) } ?: return
        if (lugar !in sentados.indices) return
        val nuevo = String(texto.toCharArray())
        dichos = dichos + (lugar to nuevo)
        programar(4_000) { despachar { if (dichos[lugar] === nuevo) dichos = dichos - lugar } }
    }

    // ------------------------------ Seguir otro día y salir ------------------------------

    fun seguirGuardada(nombre: String, g: GuardadaConquian) {
        salir()
        miNombre = nombre
        id = g.id; paso = g.paso; anfitrion = g.anfitrion
        fase = FaseDomino.JUGANDO
        if (g.anfitrion) {
            val e = g.estado!!
            duenio = nombre
            meta = e.op.meta; cambio = e.op.cambio; conReloj = e.op.reloj
            jugadores = g.sillas.mapIndexed { i, s ->
                Silla(if (i == 0) nombre else s.nombre, s.llave, s.compu).also { it.sustituto = s.sustituto }
            }
            completo = e
            abrir()
            publicar()
        } else {
            duenio = g.con; llave = g.llave; yaGuarde = true
            buscar()
        }
    }

    fun reiniciarRed() {
        when {
            anfitrion && fase != FaseDomino.MENU -> abrir()
            fase == FaseDomino.BUSCANDO || (fase == FaseDomino.JUGANDO && !conectado) -> buscar()
        }
    }

    fun salir() {
        turnoSesion++; reloj++
        red.cerrarMesa()
        red.dejarDeBuscar()
        ((sillas.toList() + jugadores).mapNotNull { it?.enlace } + listOfNotNull(enlace)).distinct().forEach { it.enviar("ADIOS"); it.cerrar() }
        visitas.forEach { it.cerrar() }
        visitas.clear()
        sillas.fill(null); jugadores = emptyList(); completo = null; escogidas.clear(); enlace = null
        fase = FaseDomino.MENU
        anfitrion = false; mesas = emptyList(); aviso = null; duenio = ""; id = ""; paso = 0; anunciado = -1
        sala = List(4) { null }; vista = null; sentados = emptyList(); cambiaron = emptySet(); dichos = emptyMap()
        conectado = false; duenioSalio = false; esperando = false; intentando = false; yaGuarde = false
    }

    companion object {
        /** Fases donde corre el reloj de las personas. */
        private val CON_RELOJ_RED = setOf(
            FaseConquian.CAMBIO, FaseConquian.SACAR, FaseConquian.MIRAR, FaseConquian.RECLAMO, FaseConquian.DECIDIR,
        )

        private val MOTIVOS = mapOf(
            "version" to "Todos necesitan la misma versión de Sobremesa",
            "llena" to "Esa mesa ya está llena",
            "jugando" to "En esa mesa ya están jugando",
            "retiro" to "Esta vez te quitaron de la mesa",
            "distinta" to "Esa mesa ya no tiene tu lugar",
        )

        private fun azarTexto() = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

        /** Revisa lo que llega, para que un teléfono con datos raros no tumbe la app. */
        private fun coherente(e: EstadoConquian): Boolean {
            val n = e.jugadores
            val lugar = { i: Int -> i in -1 until n }
            val visibles = e.manos.drop(1).flatten() + e.mazo
            val todas = e.manos.flatten() + e.bajadas.flatten().flatten() + e.mazo + e.tiradas + listOfNotNull(e.abierta?.carta)
            val abiertas = todas.filter { it != OCULTA }
            return n in 2..4 && e.op.jugadores == n && e.manos.size == n && OCULTA !in e.manos[0] &&
                visibles.all { it == OCULTA || it in 0 until 40 } && abiertas.all { it in 0 until 40 } &&
                abiertas.size == abiertas.toSet().size && todas.size == 40 &&
                e.turno in 0 until n && lugar(e.dueno) && lugar(e.espera) && lugar(e.ultimaEspera) && lugar(e.ganador) &&
                (e.quieren + e.contestaron).all { it in 0 until n } && (e.abierta?.de?.let { it in 0 until n } ?: true)
        }
    }
}
