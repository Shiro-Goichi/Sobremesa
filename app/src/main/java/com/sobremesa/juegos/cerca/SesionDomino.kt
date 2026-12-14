package com.sobremesa.juegos.cerca

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sobremesa.juegos.domino.Accion
import com.sobremesa.juegos.domino.EstadoDomino
import com.sobremesa.juegos.domino.Ficha
import com.sobremesa.juegos.domino.GuardadoDomino
import com.sobremesa.juegos.domino.Lado
import com.sobremesa.juegos.domino.Modo
import com.sobremesa.juegos.domino.ReglasDomino
import com.sobremesa.juegos.domino.TAPADA
import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/** Versión de la "conversación" del dominó: todos en la mesa deben tener la misma. */
const val VERSION_DOMINO = 1

/** Frases fijas para la mesa (no hay chat libre). */
val FRASES = listOf("¡Buena!", "¡Ándale!", "Ya casi…", "¡Uy!", "😂", "👏")
private const val YA_VOLVI = 100
private const val JUEGA_COMPU = 101

/** Cómo está la mesa, metido en un solo número para que quepa en el anuncio. */
data class MesaDomino(val parejas: Boolean, val a100: Boolean, val sentados: Int, val jugando: Boolean) {
    fun aNumero() = (if (parejas) 1 else 0) + (if (a100) 2 else 0) + sentados * 4 + (if (jugando) 32 else 0)

    companion object {
        fun deNumero(n: Int) = MesaDomino(n and 1 != 0, n and 2 != 0, (n shr 2) and 7, n and 32 != 0)
    }
}

/** Alguien en la mesa, como lo ven los demás. [falta]: 0 está, 1 se cortó, 2 se levantó. */
data class Sentado(val nombre: String, val compu: Boolean, val falta: Int = 0) {
    fun aTexto() = "$nombre~${if (compu) 1 else 0}~$falta"

    companion object {
        fun deTexto(s: String): Sentado {
            val c = s.split("~")
            return Sentado(limpiarNombre(c[0]).ifEmpty { "Alguien" }, c[1] == "1", c[2].toInt())
        }
    }
}

/** Algo que pasó en la mano, para la lista de jugadas. */
data class Apunte(val lugar: Int, val texto: String)

data class SillaGuardada(val nombre: String, val llave: String, val compu: Boolean, val sustituto: Boolean)

/**
 * Mesa guardada para seguirla otro día. Quien puso la mesa guarda la partida completa;
 * los demás, solo cómo volver a su lugar ([llave]).
 */
data class GuardadaDomino(
    val id: String, val anfitrion: Boolean, val con: String, val llave: String = "",
    val paso: Int = 0, val sillas: List<SillaGuardada> = emptyList(), val estado: EstadoDomino? = null,
) {
    fun aTexto() = listOf(
        id, if (anfitrion) 1 else 0, con, llave, paso,
        sillas.joinToString(";") { "${it.nombre}~${it.llave}~${if (it.compu) 1 else 0}~${if (it.sustituto) 1 else 0}" },
        estado?.let(GuardadoDomino::aTexto) ?: "",
    ).joinToString("\n")

    companion object {
        fun deTexto(t: String): GuardadaDomino? = runCatching {
            val c = t.split("\n")
            require(c.size == 7)
            val g = GuardadaDomino(
                c[0], c[1] == "1", c[2], c[3], c[4].toInt(),
                if (c[5].isEmpty()) emptyList() else c[5].split(";").map { s ->
                    s.split("~").let { SillaGuardada(it[0], it[1], it[2] == "1", it[3] == "1") }
                },
                c[6].takeIf { it.isNotEmpty() }?.let { GuardadoDomino.deTexto(it)!! },
            )
            require(if (g.anfitrion) g.estado!!.jugadores == g.sillas.size else g.llave.isNotEmpty())
            g
        }.getOrNull()
    }
}

enum class FaseDomino { MENU, BUSCANDO, CONECTANDO, SALA, JUGANDO }

/**
 * Mesa de dominó para 2 a 4 teléfonos. El teléfono de quien pone la mesa reparte,
 * revisa cada jugada con las reglas y hace jugar a la compu. A cada quien le manda
 * la partida vista desde su lugar, con las fichas ajenas tapadas: ningún invitado
 * recibe las fichas de otro.
 * Todo corre en un solo hilo (el de la pantalla), al que lleva [despachar].
 */
class SesionDomino(
    private val red: Red,
    private val despachar: (() -> Unit) -> Unit,
    private val programar: (Long, () -> Unit) -> Unit,
    private val guardar: (GuardadaDomino?) -> Unit,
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
    /** Nombre de quien puso la mesa. */
    var duenio by mutableStateOf("")
        private set

    // ---- Sala ----
    var parejas by mutableStateOf(false)
        private set
    var a100 by mutableStateOf(true)
        private set
    /** Las 4 sillas; null es una silla libre. */
    var sala by mutableStateOf<List<Sentado?>>(List(4) { null })
        private set
    var miSilla by mutableStateOf(0)
        private set

    // ---- Partida (siempre vista desde mi lugar, que es el 0) ----
    var vista by mutableStateOf<EstadoDomino?>(null)
        private set
    var sentados by mutableStateOf<List<Sentado>>(emptyList())
        private set
    var bitacora by mutableStateOf<List<Apunte>>(emptyList())
        private set
    /** Frases que se ven en este momento, por lugar. */
    var dichos by mutableStateOf<Map<Int, String>>(emptyMap())
        private set
    /** Invitado: ¿hay conexión con quien puso la mesa? */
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
    val miTurno: Boolean
        get() = vista?.let { it.turno == 0 && it.resultado == null } == true && !faltaAlguien && !esperando && (anfitrion || conectado)
    val puedeRepartir get() = sala.count { it != null }.let { if (parejas) it == 4 else it >= 2 }

    private var miNombre = ""
    private var id = ""
    private var paso = 0
    private var nivel = 1
    /** Sube al salir: los avisos atrasados de antes ya no cuentan. */
    private var turnoSesion = 0
    private var reloj = 0

    // ------------------------------ Quien pone la mesa ------------------------------

    private class Silla(val nombre: String, val llave: String, val compu: Boolean) {
        var enlace: Enlace? = null
        /** La compu juega por esta persona mientras no está. */
        var sustituto = false
        var salio = false
        val esPersona get() = llave.isNotEmpty()
        val falta get() = if (!esPersona || sustituto || enlace != null) 0 else if (salio) 2 else 1
        fun visto() = Sentado(nombre, compu || sustituto, falta)
    }

    private val sillas = arrayOfNulls<Silla>(4)
    private var jugadores: List<Silla> = emptyList()
    /** La partida con todas las fichas: nunca sale de este teléfono ni se enseña en la pantalla. */
    private var completo: EstadoDomino? = null
    private val apuntes = mutableListOf<Apunte>()
    private val visitas = mutableListOf<Enlace>()
    private var anunciado = -1

    fun crearMesa(nombre: String, parejas: Boolean, a100: Boolean, nivel: Int) {
        salir()
        miNombre = nombre; duenio = nombre; this.parejas = parejas; this.a100 = a100; this.nivel = nivel
        id = azarTexto(); anfitrion = true
        sillas[0] = Silla(nombre, "", false)
        fase = FaseDomino.SALA
        abrir()
        publicarSala()
    }

    private fun anuncio(): Anuncio {
        val n = if (fase == FaseDomino.JUGANDO) jugadores.size else sillas.count { it != null }
        return Anuncio(etiqueta(id), miNombre, MesaDomino(parejas, a100, n, fase == FaseDomino.JUGANDO).aNumero())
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
            s?.enlace?.enviar("SALA", id, "$i", if (parejas) "1" else "0", if (a100) "1" else "0", sala.joinToString(";") { it?.aTexto() ?: "" })
        }
    }

    private val enSala get() = anfitrion && fase == FaseDomino.SALA

    fun cambiarParejas(v: Boolean) { if (enSala && v != parejas) { parejas = v; publicarSala() } }
    fun cambiarMeta(v: Boolean) { if (enSala && v != a100) { a100 = v; publicarSala() } }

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

    /** Quita a una persona de la mesa, antes de empezar. */
    fun levantar(i: Int) {
        if (!enSala || i !in 1..3) return
        val e = sillas[i]?.enlace ?: return
        sillas[i] = null
        e.enviar("NO", "retiro")
        e.cerrar()
        publicarSala()
    }

    /** En parejas: cambia quién queda enfrente de quien puso la mesa. */
    fun cambiarCompa() {
        if (!enSala) return
        val (a, b, c) = Triple(sillas[1], sillas[2], sillas[3])
        sillas[1] = b; sillas[2] = c; sillas[3] = a
        publicarSala()
    }

    private fun llego(canal: Canal) {
        if (visitas.size >= 6) { canal.cerrar(); return }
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

    /** HOLA | versión | nombre | llave | id de la mesa (vacío si es nueva) */
    private fun atenderHola(e: Enlace, m: List<String>) {
        if (m.getOrNull(1) != "$VERSION_DOMINO") return negar(e, "version")
        val nombre = limpiarNombre(m.getOrNull(2) ?: "").ifEmpty { "Invitado" }
        val llave = m.getOrNull(3)?.takeIf { l -> l.length == 32 && l.all { it.isLetterOrDigit() } } ?: return negar(e, "distinta")
        val suId = m.getOrNull(4) ?: ""
        when {
            suId.isEmpty() && fase == FaseDomino.SALA -> {
                // Primero enfrente, luego a los lados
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
                if (faltaba) decir(jugadores.indexOf(s), YA_VOLVI)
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
                val a = if (m.getOrNull(1) == "$paso") leerAccion(m.getOrNull(2) ?: "") else null
                // Si no vale, se le manda otra vez cómo va la partida
                if (a == null || !aplicarDe(j, a)) mandarEstado(j)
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
        apuntes.clear()
        completo = ReglasDomino.nuevaPartida(if (parejas) Modo.PAREJAS else Modo.LIBRE, nivel, if (a100) 100 else 0, azar, jugadores.size)
        paso++
        publicar()
    }

    /** Solo quien puso la mesa reparte la siguiente mano. */
    fun siguienteMano() {
        val e = completo ?: return
        if (e.resultado == null || e.ganadorPartida != null) return
        apuntes.clear()
        completo = ReglasDomino.siguienteMano(e, azar)
        paso++
        publicar()
    }

    fun otraPartida() { if (completo?.ganadorPartida != null) nuevaPartida() }

    /** La compu juega por quien falta, hasta que regrese. */
    fun ponerCompu() {
        val faltan = jugadores.filter { it.falta != 0 }
        if (!anfitrion || faltan.isEmpty()) return
        faltan.forEach { it.sustituto = true }
        publicar()
        faltan.forEach { decir(jugadores.indexOf(it), JUEGA_COMPU) }
    }

    private fun aplicarDe(j: Int, a: Accion): Boolean {
        val e = completo ?: return false
        if (e.turno != j || jugadores.any { it.falta != 0 }) return false
        val nuevo = ReglasDomino.aplicar(e, a) ?: return false
        apuntes += Apunte(j, when (a) { is Accion.Jugar -> "puso ${a.f.a}-${a.f.b}"; Accion.Robar -> "robó"; Accion.Pasar -> "pasó" })
        completo = nuevo
        paso++
        publicar()
        return true
    }

    /** Enseña cómo va la partida, la guarda, la manda a todos y, si le toca, hace jugar a la compu. */
    private fun publicar() {
        val e = completo ?: return
        vista = e.vistaDe(0)
        sentados = jugadores.map { it.visto() }
        bitacora = apuntes.toList()
        guardarAnfitrion()
        jugadores.indices.forEach(::mandarEstado)
        val k = ++reloj
        val s = jugadores[e.turno]
        if (e.resultado != null || faltaAlguien || !(s.compu || s.sustituto)) return
        programar(if (e.avisos[e.turno].startsWith("Robó")) 500 else 1_000) {
            despachar { if (k == reloj) completo?.let { aplicarDe(it.turno, ReglasDomino.decidir(it, azar = azar)) } }
        }
    }

    private fun guardarAnfitrion() {
        val e = completo ?: return
        // Si solo queda la compu, no hay a quién esperar otro día
        guardar(if (e.ganadorPartida != null) null else GuardadaDomino(
            id, true, jugadores.filter { it.esPersona }.joinToString(", ") { it.nombre }.ifEmpty { "la compu" }, "", paso,
            jugadores.map { SillaGuardada(it.nombre, it.llave, it.compu, it.sustituto) }, e,
        ))
    }

    /** ESTADO | id | paso | gente | globos | jugadas | partida (14 campos). Todo girado para el jugador [j]. */
    private fun mandarEstado(j: Int) {
        val enlace = jugadores[j].enlace ?: return
        val v = completo!!.vistaDe(j)
        val n = jugadores.size
        enlace.enviar(
            "ESTADO", id, "$paso",
            (0 until n).joinToString(";") { jugadores[(it + j) % n].visto().aTexto() },
            v.avisos.joinToString("~"),
            apuntes.takeLast(MAX_APUNTES).joinToString(";") { "${(it.lugar - j + n) % n}~${it.texto}" },
            GuardadoDomino.aTexto(v),
        )
    }

    /** Muestra una frase de [j] en todos los teléfonos. */
    private fun decir(j: Int, codigo: Int) {
        val n = jugadores.size
        mostrarDicho(j, codigo)
        jugadores.forEachIndexed { k, s -> if (k != j || codigo >= YA_VOLVI) s.enlace?.enviar("DICE", "${(j - k + n) % n}", "$codigo") }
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
        if (m.version != VERSION_DOMINO) { aviso = MOTIVOS["version"]; return }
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
                e.enviar("HOLA", "$VERSION_DOMINO", miNombre, llave, if (fase == FaseDomino.JUGANDO) id else "")
            }
        }
    }

    /** No se pudo entrar o se perdió la conexión: si había partida, se sigue intentando. */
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

    /** Si la mesa de mi partida está a la vista, me conecto solo. */
    private fun intentarVolver() {
        if (fase != FaseDomino.JUGANDO || anfitrion || conectado || intentando) return
        mesas.firstOrNull { it.etiqueta == etiqueta(id) && it.version == VERSION_DOMINO }?.let(::conectarA)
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
                val gente = m[5].split(";").map { if (it.isEmpty()) null else Sentado.deTexto(it) }
                require(gente.size == 4 && m[2].toInt() in 1..3 && m[1].length == 32)
                id = m[1]; miSilla = m[2].toInt(); parejas = m[3] == "1"; a100 = m[4] == "1"; sala = gente
                gente[0]?.let { duenio = it.nombre }
                entre(e)
                fase = FaseDomino.SALA
            }
            "ESTADO" -> if (leerEstado(m)) {
                entre(e)
                fase = FaseDomino.JUGANDO
                val seguira = vista?.ganadorPartida == null
                if (seguira != yaGuarde) {
                    yaGuarde = seguira
                    guardar(if (seguira) GuardadaDomino(id, false, duenio, llave) else null)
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
        // Debe ser la mesa donde me senté
        require(m[1] == id)
        val gente = m[3].split(";").map(Sentado::deTexto)
        val globos = m[4].split("~").map { it.take(16) }
        val e = GuardadoDomino.deTexto(m.drop(6).joinToString("|"))!!
        require(coherente(e) && gente.size == e.jugadores && globos.size == e.jugadores)
        val notas = if (m[5].isEmpty()) emptyList() else m[5].split(";").takeLast(MAX_APUNTES).map { s ->
            Apunte(s.substringBefore("~").toInt(), s.substringAfter("~").take(20)).also { require(it.lugar in gente.indices) }
        }
        paso = m[2].toInt()
        parejas = e.modo == Modo.PAREJAS; a100 = e.meta > 0
        vista = e.copy(avisos = globos); sentados = gente; bitacora = notas
        esperando = false
    }.isSuccess

    // ------------------------------ Jugar ------------------------------

    fun hacer(a: Accion): Boolean {
        val e = vista ?: return false
        if (!miTurno || ReglasDomino.aplicar(e, a) == null) return false
        if (anfitrion) return aplicarDe(0, a)
        esperando = true
        enlace?.enviar("HACE", "$paso", escribirAccion(a))
        return true
    }

    fun saludar(i: Int) {
        if (i !in FRASES.indices) return
        if (anfitrion) decir(0, i)
        else if (conectado) { mostrarDicho(0, i); enlace?.enviar("SALUDO", "$i") }
    }

    private fun mostrarDicho(lugar: Int, codigo: Int) {
        val texto = when (codigo) { YA_VOLVI -> "¡Ya volví!"; JUEGA_COMPU -> "Juega la compu"; else -> FRASES.getOrNull(codigo) } ?: return
        if (lugar !in sentados.indices) return
        // Un texto nuevo cada vez, para que el reloj del anterior no lo borre antes de tiempo
        val nuevo = String(texto.toCharArray())
        dichos = dichos + (lugar to nuevo)
        programar(4_000) { despachar { if (dichos[lugar] === nuevo) dichos = dichos - lugar } }
    }

    // ------------------------------ Seguir otro día y salir ------------------------------

    fun seguirGuardada(nombre: String, g: GuardadaDomino) {
        salir()
        miNombre = nombre
        id = g.id; paso = g.paso; anfitrion = g.anfitrion
        fase = FaseDomino.JUGANDO
        if (g.anfitrion) {
            val e = g.estado!!
            duenio = nombre
            parejas = e.modo == Modo.PAREJAS; a100 = e.meta > 0; nivel = e.nivel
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

    /** Vuelve a anunciar o a buscar (por ejemplo, después de prender el Bluetooth). */
    fun reiniciarRed() {
        when {
            anfitrion && fase != FaseDomino.MENU -> abrir()
            fase == FaseDomino.BUSCANDO || (fase == FaseDomino.JUGANDO && !conectado) -> buscar()
        }
    }

    /** Deja todo y vuelve al menú. La partida sin terminar ya quedó guardada. */
    fun salir() {
        turnoSesion++; reloj++
        red.cerrarMesa()
        red.dejarDeBuscar()
        ((sillas.toList() + jugadores).mapNotNull { it?.enlace } + listOfNotNull(enlace)).distinct().forEach { it.enviar("ADIOS"); it.cerrar() }
        visitas.forEach { it.cerrar() }
        visitas.clear()
        sillas.fill(null); jugadores = emptyList(); completo = null; apuntes.clear(); enlace = null
        fase = FaseDomino.MENU
        anfitrion = false; mesas = emptyList(); aviso = null; duenio = ""; id = ""; paso = 0; anunciado = -1
        sala = List(4) { null }; vista = null; sentados = emptyList(); bitacora = emptyList(); dichos = emptyMap()
        conectado = false; duenioSalio = false; esperando = false; intentando = false; yaGuarde = false
    }

    companion object {
        private const val MAX_APUNTES = 20

        private val MOTIVOS = mapOf(
            "version" to "Todos necesitan la misma versión de Sobremesa",
            "llena" to "Esa mesa ya está llena",
            "jugando" to "En esa mesa ya están jugando",
            "retiro" to "Esta vez te quitaron de la mesa",
            "distinta" to "Esa mesa ya no tiene tu lugar",
        )

        fun etiqueta(id: String) = id.take(6)

        private fun azarTexto() = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

        private fun escribirAccion(a: Accion) = when (a) {
            is Accion.Jugar -> "${a.f.a}${a.f.b}${if (a.lado == Lado.IZQ) "I" else "D"}"
            Accion.Robar -> "ROBA"
            Accion.Pasar -> "PASA"
        }

        private fun leerAccion(s: String): Accion? = when {
            s == "ROBA" -> Accion.Robar
            s == "PASA" -> Accion.Pasar
            s.length == 3 && s[0] in '0'..'6' && s[1] in '0'..'6' && s[2] in "ID" ->
                Accion.Jugar(Ficha(s[0] - '0', s[1] - '0'), if (s[2] == 'I') Lado.IZQ else Lado.DER)
            else -> null
        }

        /** Revisa lo que llega, para que un teléfono con datos raros no tumbe la app. */
        private fun coherente(e: EstadoDomino): Boolean {
            val n = e.jugadores
            val vistas = (e.manos.flatten() + e.cadena.map { it.f }).filter { it != TAPADA }
            return e.modo != Modo.UNO && n in 2..4 && (e.modo != Modo.PAREJAS || n == 4) &&
                e.turno in 0 until n && e.noTiene.size == n &&
                e.puntos.size == e.equipos && e.manosGanadas.size == e.equipos &&
                TAPADA !in e.manos[0] && e.cadena.none { it.f == TAPADA } &&
                vistas.all { it.a in 0..it.b && it.b <= 6 } && vistas.size == vistas.toSet().size &&
                e.manos.sumOf { it.size } + e.monton.size + e.cadena.size == 28 &&
                e.cadena.all { it.f.tiene(it.izq) && it.f.otro(it.izq) == it.der } &&
                e.cadena.zipWithNext().all { (a, b) -> a.der == b.izq } &&
                (e.resultado?.let { it.ganador in -1 until e.equipos && it.cerro in -1 until n && e.manos.all { m -> TAPADA !in m } } ?: true)
        }
    }
}
