package com.nando.bmw.obd

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** Información de la interfaz tras inicializarla. */
data class AdapterInfo(val elmVersion: String, val stnChip: String?, val deviceId: String?) {
    val isStn: Boolean get() = stnChip != null
}

/**
 * Capa de comandos ELM327 / STN sobre la conexión serie.
 * Envía un comando y devuelve las líneas de respuesta hasta el prompt '>'.
 */
class Elm(private val link: BluetoothSpp) {

    private val mutex = Mutex()
    var info: AdapterInfo? = null
        private set

    /** Log de lo que se envía y recibe, para depurar desde la app. */
    val log = ArrayDeque<String>()

    suspend fun command(cmd: String, timeoutMs: Long = 3000): List<String> = mutex.withLock {
        link.write("$cmd\r")
        addLog("> $cmd")
        val sb = StringBuilder()
        try {
            withTimeout(timeoutMs) {
                while (true) {
                    val c = link.incoming.receive()
                    if (c == '>') break
                    sb.append(c)
                }
            }
        } catch (e: TimeoutCancellationException) {
            addLog("! timeout en $cmd")
        }
        val lines = sb.toString()
            .split('\r', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != cmd && it != "SEARCHING..." }
        lines.forEach { addLog("< $it") }
        lines
    }

    private fun addLog(s: String) {
        if (log.size > 500) log.removeFirst()
        log.addLast(s)
    }

    /** Inicialización general, igual que hace MotoScan. */
    suspend fun init(): AdapterInfo {
        command("ATWS", 4000)
        command("ATE0"); command("ATL0"); command("ATS0"); command("ATH1")
        val elm = command("ATI").lastOrNull() ?: "?"
        val sti = command("STI").lastOrNull()
        val stn = sti?.takeIf { it.startsWith("STN", ignoreCase = true) }
        val di = if (stn != null) command("STDI").lastOrNull() else null
        return AdapterInfo(elm, stn, di).also { info = it }
    }

    /** Tensión de la batería que mide la propia interfaz (ATRV). */
    suspend fun batteryVoltage(): Double? =
        command("ATRV").firstOrNull()?.removeSuffix("V")?.toDoubleOrNull()
}
