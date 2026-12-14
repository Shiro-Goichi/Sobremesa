package com.sobremesa.juegos.cerca

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.sobremesa.juegos.Preferencias

/** Lo que hace falta antes de jugar cerca, igual en todos los juegos: nombre, permiso y Bluetooth. */
class Preparativos(private val prefs: Preferencias, private val red: RedAndroid, private val reiniciar: () -> Unit) {
    var estadoBt by mutableStateOf(red.estadoBluetooth())
        private set
    var editando by mutableStateOf(false)
        private set
    internal var pedirPermiso: () -> Unit = {}
    internal var encender: () -> Unit = {}
    private var trasNombre: (() -> Unit)? = null
    private var trasPermiso: (() -> Unit)? = null
    private var yaPedi = false

    fun abrirNombre() { editando = true }
    fun cerrarNombre() { editando = false; trasNombre = null }

    /** Antes de conectarse: que haya nombre, y pedir el permiso de Bluetooth una vez. */
    fun preparar(accion: () -> Unit) {
        val conPermiso: () -> Unit = {
            if (red.estadoBluetooth() == EstadoBluetooth.SIN_PERMISO && !yaPedi) {
                yaPedi = true
                trasPermiso = accion
                pedirPermiso()
            } else accion()
        }
        if (prefs.nombre.isEmpty()) { trasNombre = conPermiso; editando = true } else conPermiso()
    }

    fun arreglarBt() {
        when (red.estadoBluetooth()) {
            EstadoBluetooth.SIN_PERMISO -> pedirPermiso()
            EstadoBluetooth.APAGADO -> encender()
            else -> {}
        }
    }

    /** Al volver a la app, tal vez el Bluetooth ya se prendió o se apagó. */
    internal fun revisar() {
        val ahora = red.estadoBluetooth()
        if (ahora != estadoBt) { estadoBt = ahora; reiniciar() }
    }

    internal fun respondioPermiso() {
        estadoBt = red.estadoBluetooth()
        // Con permiso o sin él se sigue: sin Bluetooth queda el Wi-Fi
        val hacer = trasPermiso
        trasPermiso = null
        if (hacer != null) hacer() else reiniciar()
    }

    internal fun seEncendio() { estadoBt = red.estadoBluetooth(); reiniciar() }

    /** Ventana para escribir el nombre, si está abierta. */
    @Composable
    fun Ventana() {
        if (!editando) return
        EditarNombre(
            prefs.nombre,
            alCerrar = ::cerrarNombre,
            alListo = { n ->
                prefs.cambiarNombre(n)
                val hacer = trasNombre
                cerrarNombre()
                if (prefs.nombre.isNotEmpty()) hacer?.invoke()
            },
        )
    }
}

@Composable
fun rememberPreparativos(prefs: Preferencias, red: RedAndroid, reiniciar: () -> Unit): Preparativos {
    val p = remember { Preparativos(prefs, red, reiniciar) }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { p.respondioPermiso() }
    val encendido = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) p.seEncendio()
    }
    p.pedirPermiso = { permiso.launch(PERMISOS_BLUETOOTH) }
    p.encender = { runCatching { encendido.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } }
    val ciclo by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(ciclo) { if (ciclo.isAtLeast(Lifecycle.State.RESUMED)) p.revisar() }
    return p
}
