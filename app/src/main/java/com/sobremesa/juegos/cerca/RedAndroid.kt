package com.sobremesa.juegos.cerca

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import kotlin.concurrent.thread

enum class EstadoBluetooth { NO_HAY, SIN_PERMISO, APAGADO, LISTO }

/** Cada juego se anuncia aparte: en dominó no salen las mesas de ajedrez, ni al revés. */
enum class JuegoCerca(val tipo: String, val uuid: String, val version: Int) {
    AJEDREZ("_sobremesa._tcp", "6f1d7c52-3a0e-4c4b-9a57-5b0be3e1a7c4", VERSION_CERCA),
    DOMINO("_sobremesa-dom._tcp", "6f1d7c53-3a0e-4c4b-9a57-5b0be3e1a7c4", VERSION_DOMINO),
    CONQUIAN("_sobremesa-con._tcp", "6f1d7c54-3a0e-4c4b-9a57-5b0be3e1a7c4", VERSION_CONQUIAN),
}

/** Permisos de "Dispositivos cercanos" (Android 12 en adelante). */
val PERMISOS_BLUETOOTH = arrayOf(
    Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT,
)

/**
 * Encuentra y conecta teléfonos cercanos:
 *  - Wi-Fi: la mesa se anuncia en la red local (NSD) y se conecta directo, sin salir a internet.
 *  - Bluetooth de bajo consumo: no hay que emparejar. Solo desde Android 12, porque
 *    antes Android exigía el permiso de ubicación y esta app no lo pide.
 * Los métodos públicos se llaman desde el hilo principal.
 */
@SuppressLint("MissingPermission")
class RedAndroid(private val ctx: Context, private val juego: JuegoCerca) : Red {
    private val principal = Handler(Looper.getMainLooper())
    private val nsd = ctx.getSystemService(NsdManager::class.java)
    private val bt get() = ctx.getSystemService(BluetoothManager::class.java)?.adapter

    fun estadoBluetooth(): EstadoBluetooth = when {
        Build.VERSION.SDK_INT < 31 || bt == null || !ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) -> EstadoBluetooth.NO_HAY
        PERMISOS_BLUETOOTH.any { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED } -> EstadoBluetooth.SIN_PERMISO
        bt?.isEnabled != true -> EstadoBluetooth.APAGADO
        else -> EstadoBluetooth.LISTO
    }

    // ------------------------------ Poner la mesa ------------------------------

    private var servidor: ServerSocket? = null
    private var registro: NsdManager.RegistrationListener? = null
    private var servidorBt: BluetoothServerSocket? = null
    private var anuncioBt: AdvertiseCallback? = null
    private val uuidMesa = ParcelUuid(UUID.fromString(juego.uuid))
    /** Cada anuncio por Wi-Fi lleva otro número, para no confundir el nuevo con el que se va. */
    private var vuelta = kotlin.random.Random.nextInt(1_000)

    override fun abrirMesa(a: Anuncio, alLlegar: (Canal) -> Unit) {
        cerrarMesa()
        runCatching { abrirWifi(a, alLlegar) }
        if (estadoBluetooth() == EstadoBluetooth.LISTO) runCatching { abrirBluetooth(a, alLlegar) }
    }

    private fun abrirWifi(a: Anuncio, alLlegar: (Canal) -> Unit) {
        val s = ServerSocket(0)
        servidor = s
        thread(isDaemon = true, name = "mesa-wifi") {
            try {
                while (true) {
                    val c = s.accept()
                    // Solo teléfonos de la misma red, nunca alguien de internet
                    if (esLocal(c.inetAddress)) alLlegar(canal(c)) else c.close()
                }
            } catch (e: Exception) {
                // Se cerró la mesa
            }
        }
        anunciarWifi(a, s.localPort)
    }

    private fun anunciarWifi(a: Anuncio, puerto: Int) {
        val info = NsdServiceInfo().apply {
            serviceName = "$PREFIJO${a.etiqueta}-${++vuelta}"
            serviceType = juego.tipo
            port = puerto
            setAttribute("v", "${juego.version}")
            setAttribute("c", "${a.color}")
            setAttribute("n", a.nombre)
        }
        val r = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, error: Int) {}
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, error: Int) {}
        }
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, r)
        registro = r
    }

    private fun abrirBluetooth(a: Anuncio, alLlegar: (Canal) -> Unit) {
        if (Build.VERSION.SDK_INT < 31) return
        if (bt?.bluetoothLeAdvertiser == null) return
        val s = bt!!.listenUsingInsecureL2capChannel()
        servidorBt = s
        thread(isDaemon = true, name = "mesa-bt") {
            try {
                while (true) alLlegar(canal(s.accept()))
            } catch (e: Exception) {
                // Se cerró la mesa
            }
        }
        anunciarBluetooth(a, s.psm)
    }

    private fun anunciarBluetooth(a: Anuncio, psm: Int) {
        val anunciador = bt?.bluetoothLeAdvertiser ?: return
        // El anuncio lleva el identificador del juego; la respuesta, los datos de la mesa
        val datos = AdvertiseData.Builder().addServiceUuid(uuidMesa).build()
        val respuesta = AdvertiseData.Builder().addManufacturerData(FABRICANTE, DatosBt(juego.version, psm, a.color, a.etiqueta, a.nombre).aBytes()).build()
        val ajustes = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true).setTimeout(0).build()
        val cb = object : AdvertiseCallback() {}
        anunciador.startAdvertising(ajustes, datos, respuesta, cb)
        anuncioBt = cb
    }

    override fun cambiarAnuncio(a: Anuncio) {
        callarAnuncios()
        servidor?.let { s -> runCatching { anunciarWifi(a, s.localPort) } }
        if (Build.VERSION.SDK_INT >= 31) servidorBt?.let { s -> runCatching { anunciarBluetooth(a, s.psm) } }
    }

    private fun callarAnuncios() {
        registro?.let { runCatching { nsd.unregisterService(it) } }
        registro = null
        anuncioBt?.let { runCatching { bt?.bluetoothLeAdvertiser?.stopAdvertising(it) } }
        anuncioBt = null
    }

    override fun cerrarMesa() {
        callarAnuncios()
        runCatching { servidor?.close() }
        servidor = null
        runCatching { servidorBt?.close() }
        servidorBt = null
    }

    // ------------------------------ Buscar mesas ------------------------------

    private class DestinoWifi(val direccion: InetAddress, val puerto: Int)
    private class DestinoBt(val equipo: BluetoothDevice, val psm: Int)

    private class VistaBt(val mesa: MesaVista, var cuando: Long)

    private val porWifi = LinkedHashMap<String, MesaVista>()
    /** Con qué nombre se anunció por última vez cada mesa de Wi-Fi. */
    private val servicioDe = HashMap<String, String>()
    private val porBt = LinkedHashMap<String, VistaBt>()
    private var avisar: ((List<MesaVista>) -> Unit)? = null
    private var ultima: List<MesaVista>? = null
    private var descubridor: NsdManager.DiscoveryListener? = null
    private var escaner: ScanCallback? = null
    private var candado: WifiManager.MulticastLock? = null

    override fun buscar(alCambiar: (List<MesaVista>) -> Unit) {
        dejarDeBuscar()
        avisar = alCambiar
        runCatching { buscarWifi() }
        if (estadoBluetooth() == EstadoBluetooth.LISTO) runCatching { buscarBluetooth() }
        principal.postDelayed(limpieza, 3_000)
    }

    /** Las mesas de Bluetooth que dejaron de anunciarse se quitan de la lista. */
    private val limpieza = object : Runnable {
        override fun run() {
            porBt.values.removeAll { SystemClock.elapsedRealtime() - it.cuando > 8_000 }
            publicar()
            principal.postDelayed(this, 3_000)
        }
    }

    private fun publicar() {
        // Si una mesa se ve por los dos lados, se prefiere Wi-Fi (más rápido)
        val l = porWifi.values + porBt.values.map { it.mesa }.filter { it.etiqueta !in porWifi }
        if (l == ultima) return
        ultima = l
        avisar?.invoke(l)
    }

    private fun buscarWifi() {
        candado = ctx.applicationContext.getSystemService(WifiManager::class.java)
            ?.createMulticastLock("sobremesa")?.apply { setReferenceCounted(false); runCatching { acquire() } }
        val d = object : NsdManager.DiscoveryListener {
            /** Android solo deja averiguar una mesa a la vez: las demás hacen fila. */
            private val fila = ArrayDeque<Pair<NsdServiceInfo, Int>>()
            private var ocupado = false

            private fun enHilo(f: () -> Unit) { principal.post { if (descubridor === this) f() } }

            override fun onServiceFound(i: NsdServiceInfo) = enHilo {
                if (i.serviceName.startsWith(PREFIJO)) {
                    servicioDe[etiquetaDe(i)] = i.serviceName
                    fila.addLast(i to 0); siguiente()
                }
            }

            override fun onServiceLost(i: NsdServiceInfo) = enHilo {
                // Si ya se anunció de nuevo, este aviso es del anuncio viejo
                if (servicioDe[etiquetaDe(i)] == i.serviceName) { servicioDe -= etiquetaDe(i); porWifi.remove(etiquetaDe(i)); publicar() }
            }

            @Suppress("DEPRECATION")
            private fun siguiente() {
                if (ocupado) return
                val (i, intentos) = fila.removeFirstOrNull() ?: return
                ocupado = true
                nsd.resolveService(i, object : NsdManager.ResolveListener {
                    override fun onServiceResolved(r: NsdServiceInfo) = enHilo {
                        ocupado = false
                        if (servicioDe[etiquetaDe(i)] == i.serviceName) mesaWifi(r)?.let { porWifi[it.etiqueta] = it; publicar() }
                        siguiente()
                    }

                    override fun onResolveFailed(r: NsdServiceInfo, error: Int) = enHilo {
                        ocupado = false
                        if (intentos < 4) principal.postDelayed({ enHilo { fila.addLast(i to intentos + 1); siguiente() } }, 700)
                        siguiente()
                    }
                })
            }

            override fun onDiscoveryStarted(t: String) {}
            override fun onDiscoveryStopped(t: String) {}
            override fun onStartDiscoveryFailed(t: String, error: Int) {}
            override fun onStopDiscoveryFailed(t: String, error: Int) {}
        }
        descubridor = d
        nsd.discoverServices(juego.tipo, NsdManager.PROTOCOL_DNS_SD, d)
    }

    private fun etiquetaDe(i: NsdServiceInfo) = i.serviceName.removePrefix(PREFIJO).take(6)

    @Suppress("DEPRECATION")
    private fun mesaWifi(r: NsdServiceInfo): MesaVista? {
        fun dato(c: String) = r.attributes[c]?.toString(Charsets.UTF_8)
        val direccion = (if (Build.VERSION.SDK_INT >= 34) r.hostAddresses.firstOrNull { it is Inet4Address } else null) ?: r.host ?: return null
        return MesaVista(
            etiqueta = etiquetaDe(r),
            nombre = limpiarNombre(dato("n") ?: "").ifEmpty { "alguien" },
            color = dato("c")?.toIntOrNull() ?: 2,
            version = dato("v")?.toIntOrNull() ?: 0,
            wifi = true,
            destino = DestinoWifi(direccion, r.port),
        )
    }

    private fun buscarBluetooth() {
        val lector = bt?.bluetoothLeScanner ?: return
        val cb = object : ScanCallback() {
            override fun onScanResult(tipo: Int, r: ScanResult) {
                val d = r.scanRecord?.getManufacturerSpecificData(FABRICANTE)?.let(DatosBt::deBytes) ?: return
                principal.post {
                    if (escaner !== this) return@post
                    val antes = porBt[d.etiqueta]
                    val destino = DestinoBt(r.device, d.psm)
                    val igual = antes != null && (antes.mesa.destino as DestinoBt).let { it.equipo == destino.equipo && it.psm == destino.psm } &&
                        antes.mesa.color == d.color
                    if (igual) { antes!!.cuando = SystemClock.elapsedRealtime(); return@post }
                    val nombre = limpiarNombre(d.nombre).ifEmpty { "alguien" }
                    porBt[d.etiqueta] = VistaBt(MesaVista(d.etiqueta, nombre, d.color, d.version, false, destino), SystemClock.elapsedRealtime())
                    publicar()
                }
            }
        }
        escaner = cb
        lector.startScan(
            listOf(ScanFilter.Builder().setServiceUuid(uuidMesa).build()),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),
            cb,
        )
    }

    override fun dejarDeBuscar() {
        principal.removeCallbacks(limpieza)
        descubridor?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        descubridor = null
        escaner?.let { runCatching { bt?.bluetoothLeScanner?.stopScan(it) } }
        escaner = null
        candado?.let { runCatching { it.release() } }
        candado = null
        avisar = null
        ultima = null
        porWifi.clear()
        servicioDe.clear()
        porBt.clear()
    }

    // ------------------------------ Conectar ------------------------------

    override fun conectar(m: MesaVista, alListo: (Canal?) -> Unit) {
        // Si por Wi-Fi no se puede (hay redes que no dejan), se intenta por Bluetooth
        val respaldo = if (m.wifi) porBt[m.etiqueta]?.mesa?.destino else null
        thread(isDaemon = true, name = "conectar") {
            alListo(conectarA(m.destino) ?: respaldo?.let(::conectarA))
        }
    }

    private fun conectarA(d: Any): Canal? = when (d) {
        is DestinoWifi -> conectarWifi(d)
        is DestinoBt -> runCatching { conectarBt(d) }.getOrNull()
        else -> null
    }

    private fun conectarWifi(d: DestinoWifi): Canal? {
        // Primero por la red Wi-Fi directamente: así funciona aunque haya una VPN prendida
        for (red in listOf(redWifi(), null).distinct()) {
            val s = Socket()
            try {
                red?.bindSocket(s)
                s.connect(InetSocketAddress(d.direccion, d.puerto), 4_000)
                return canal(s)
            } catch (e: Exception) {
                runCatching { s.close() }
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun redWifi(): Network? {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return null
        return cm.allNetworks.firstOrNull { r ->
            cm.getNetworkCapabilities(r)?.let {
                it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            } == true
        }
    }

    private fun conectarBt(d: DestinoBt): Canal? {
        if (Build.VERSION.SDK_INT < 31) return null
        val s = d.equipo.createInsecureL2capChannel(d.psm)
        // Bluetooth puede quedarse esperando mucho: se corta a los 12 segundos
        val corte = Runnable { thread(isDaemon = true) { runCatching { s.close() } } }
        principal.postDelayed(corte, 12_000)
        return try {
            s.connect()
            canal(s)
        } catch (e: Exception) {
            runCatching { s.close() }
            null
        } finally {
            principal.removeCallbacks(corte)
        }
    }

    private fun esLocal(a: InetAddress) =
        a.isSiteLocalAddress || a.isLinkLocalAddress || a.isLoopbackAddress || (a.address.size == 16 && (a.address[0].toInt() and 0xFE) == 0xFC)

    private fun canal(s: Socket): Canal {
        s.tcpNoDelay = true
        return Canal(s.getInputStream(), s.getOutputStream(), true, s)
    }

    private fun canal(s: BluetoothSocket) = Canal(s.inputStream, s.outputStream, false, s)

    private companion object {
        const val PREFIJO = "Sobremesa-"
        /** 0xFFFF: número reservado para quien no es fabricante registrado. */
        const val FABRICANTE = 0xFFFF
    }
}

/** Datos de la mesa en el anuncio de Bluetooth, donde solo caben 27 bytes. */
data class DatosBt(val version: Int, val psm: Int, val color: Int, val etiqueta: String, val nombre: String) {
    fun aBytes(): ByteArray {
        val id = etiqueta.chunked(2).map { it.toInt(16).toByte() }
        // Se recorta por letras completas, para no partir un acento o un emoji
        var n = nombre
        while (n.toByteArray().size > 20) n = n.dropLast(if (n.last().isLowSurrogate()) 2 else 1)
        return byteArrayOf(version.toByte(), psm.toByte(), color.toByte()) + id + n.toByteArray()
    }

    companion object {
        fun deBytes(b: ByteArray): DatosBt? {
            if (b.size < 6) return null
            return DatosBt(
                b[0].toInt() and 0xFF, b[1].toInt() and 0xFF, b[2].toInt() and 0xFF,
                (3..5).joinToString("") { "%02x".format(b[it].toInt() and 0xFF) }, String(b, 6, b.size - 6),
            )
        }
    }
}
