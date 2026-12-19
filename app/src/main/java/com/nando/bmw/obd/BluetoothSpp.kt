package com.nando.bmw.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import kotlin.concurrent.thread

/** Interfaz OBD emparejada en Android (vLinker, OBDLink, ELM327…). */
data class ObdDevice(val name: String, val address: String)

/**
 * Conexión Bluetooth clásica (perfil serie SPP) con la interfaz.
 * Un hilo lector va metiendo los caracteres recibidos en [incoming].
 */
@SuppressLint("MissingPermission") // los permisos se piden en MainActivity
class BluetoothSpp(private val context: Context) {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private var socket: BluetoothSocket? = null
    val incoming = Channel<Char>(capacity = 64 * 1024)

    private val adapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun isBluetoothOn(): Boolean = adapter?.isEnabled == true

    /** Dispositivos emparejados; los que parecen interfaces OBD salen primero. */
    fun pairedDevices(): List<ObdDevice> {
        val list = adapter?.bondedDevices?.map { ObdDevice(it.name ?: it.address, it.address) } ?: emptyList()
        val hints = listOf("obd", "vlink", "elm", "obdlink", "v-link", "obdii", "unicarscan", "kiwi", "veepeak")
        return list.sortedByDescending { d -> hints.any { d.name.lowercase().contains(it) } }
    }

    suspend fun connect(address: String) = withContext(Dispatchers.IO) {
        close()
        val device: BluetoothDevice = adapter?.getRemoteDevice(address)
            ?: throw IOException("Bluetooth no disponible")
        adapter?.cancelDiscovery()
        val s = try {
            device.createRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
        } catch (e: IOException) {
            // Algunos clones solo aceptan el canal 1 directamente
            val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            (m.invoke(device, 1) as BluetoothSocket).also { it.connect() }
        }
        socket = s
        while (incoming.tryReceive().isSuccess) { /* vaciar restos */ }
        thread(name = "obd-reader", isDaemon = true) {
            val buf = ByteArray(1024)
            try {
                val input = s.inputStream
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    for (i in 0 until n) incoming.trySend((buf[i].toInt() and 0xFF).toChar())
                }
            } catch (_: IOException) {
            }
        }
    }

    suspend fun write(text: String) = withContext(Dispatchers.IO) {
        val out = socket?.outputStream ?: throw IOException("No conectado")
        out.write(text.toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    val isConnected: Boolean get() = socket?.isConnected == true

    fun close() {
        try { socket?.close() } catch (_: IOException) {}
        socket = null
    }
}
