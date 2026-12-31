package com.nando.bmw.bmw

/** Un ajuste de codificación leído de una centralita (solo lectura). */
data class ConfigItem(val label: String, val value: String)

/** Bloque de codificación que la app sabe interpretar. */
data class ConfigReader(val did: Int, val parse: (ByteArray) -> List<ConfigItem>)

/** Centralita conocida de un modelo. */
data class EcuDef(
    val address: Int,
    val shortName: String,
    val name: String,
    val config: ConfigReader? = null,
)

/** Parámetro en vivo dentro de un bloque leído con 22 + DID. */
data class LiveParam(
    val name: String,
    val unit: String,
    val offset: Int,                 // posición en los datos (tras 62 + DID)
    val size: Int = 2,
    val signed: Boolean = false,
    val convert: (Long) -> Double,
    val decimals: Int = 1,
    val invalidRaw: Long? = 0x7FFE,  // valor que significa "sin dato"
)

data class LiveBlock(val ecu: Int, val did: Int, val params: List<LiveParam>)

data class BikeProfile(
    val code: String,         // código de serie BMW, p. ej. K83
    val model: String,
    val ecus: List<EcuDef>,
    val live: List<LiveBlock>,
)

object Profiles {

    /** F 900 R. Datos sacados del log de MotoScan (docs/protocolo_F900R.md). */
    val K83 = BikeProfile(
        code = "K83",
        model = "F 900 R",
        ecus = listOf(
            // Direcciones confirmadas con los logs y capturas de MotoScan (20/12/2026)
            EcuDef(0x12, "MOT", "Motor (DME Bosch ME17.2.42)"),
            EcuDef(0x29, "ABS", "ABS integral (Bosch)"),
            EcuDef(0x39, "ESA", "Suspensión semiactiva (ESA)"),
            EcuDef(0x40, "SLZ", "Keyless (sin llave)"),
            EcuDef(0x60, "KOMBI", "Cuadro de instrumentos (KOMBI)"),
            EcuDef(0x61, "TPM", "Módulo telemático 4G (TPM)"),
            EcuDef(0x72, "BCO", "Body-Controller Light", config = ConfigReader(0x3001, Coding::bcoK83)),
        ),
        live = listOf(
            LiveBlock(
                ecu = 0x12, did = 0x6400,
                params = listOf(
                    // Descifrado con el log del 20/12/2026 (motor arrancado y calentando).
                    // Refrigerante confirmado: 51,35 °C en la app = 51 °C en el cuadro de la moto.
                    // palabra 0 sube despacio (aire), palabra 2 sube rápido (refrigerante);
                    // las palabras 1 y 3 son la lectura en bruto de esos mismos sensores.
                    LiveParam("Temperatura aire de admisión", "°C", 0, signed = true, convert = { it * 0.05 }, decimals = 1),
                    LiveParam("Temperatura refrigerante", "°C", 4, signed = true, convert = { it * 0.05 }, decimals = 1),
                    // Sube a escalones (17 → 18 → 19 → 21 °C) con retraso respecto al refrigerante: probablemente el aceite.
                    LiveParam("Temperatura aceite (por confirmar)", "°C", 12, signed = true, convert = { it * 0.05 }, decimals = 0),
                ),
            ),
            // Bloques siguientes descifrados comparando el log del 31/12/2026 con las pantallas de EOBD Facile.
            LiveBlock(
                ecu = 0x12, did = 0x6404,
                params = listOf(
                    // Tensiones en milivoltios (EOBD: batería 11,866 V, bomba 1,901 V, sonda 1 3,362 V)
                    LiveParam("Tensión de batería", "V", 0, convert = { it * 0.001 }, decimals = 2, invalidRaw = 0xFFFF),
                    LiveParam("Bomba de combustible", "V", 8, convert = { it * 0.001 }, decimals = 2, invalidRaw = 0xFFFF),
                    LiveParam("Sonda lambda 1", "V", 32, convert = { it * 0.001 }, decimals = 2, invalidRaw = 0xFFFF),
                ),
            ),
            LiveBlock(
                ecu = 0x12, did = 0x6402,
                params = listOf(
                    LiveParam("Presión ambiente", "mbar", 0, convert = { it / 25.6 }, decimals = 0, invalidRaw = 0xFFFF),
                ),
            ),
            LiveBlock(
                ecu = 0x12, did = 0x6410,
                params = listOf(
                    LiveParam("Mariposa, sensor 1", "%", 0, convert = { it * 0.01 }, decimals = 1, invalidRaw = 0xFFFF),
                    LiveParam("Mariposa, sensor 2", "%", 6, convert = { it * 0.01 }, decimals = 1, invalidRaw = 0xFFFF),
                ),
            ),
            LiveBlock(
                ecu = 0x12, did = 0x64D1,
                params = listOf(
                    LiveParam("Adaptación acelerador, tope superior", "%", 0, convert = { it * 0.01 }, decimals = 2, invalidRaw = 0xFFFF),
                    LiveParam("Adaptación acelerador, tope inferior", "%", 2, convert = { it * 0.01 }, decimals = 2, invalidRaw = 0xFFFF),
                ),
            ),
            LiveBlock(
                ecu = 0x12, did = 0x6431,
                params = listOf(
                    LiveParam("Adaptación mariposa, tope superior", "%", 0, convert = { it * 0.01 }, decimals = 2, invalidRaw = 0xFFFF),
                    LiveParam("Adaptación mariposa, tope inferior", "%", 2, convert = { it * 0.01 }, decimals = 2, invalidRaw = 0xFFFF),
                ),
            ),
        ),
    )

    val all = listOf(K83)

    /** Perfil del modelo detectado; si no hay perfil propio, uno genérico que prueba todas las direcciones conocidas. */
    fun forSeries(series: String?): BikeProfile =
        all.firstOrNull { it.code == series } ?: generic(series)

    private fun generic(series: String?): BikeProfile {
        val known = all.flatMap { it.ecus }.distinctBy { it.address }
        val extra = extraScan.filter { a -> known.none { it.address == a } }
            .map { EcuDef(it, "?%02X".format(it), "Centralita 0x%02X".format(it)) }
        return BikeProfile(
            code = series ?: "?",
            model = if (series != null) "BMW $series (sin perfil propio)" else "Modelo no detectado",
            ecus = (known + extra).sortedBy { it.address },
            live = emptyList(),
        )
    }

    /** Direcciones que se prueban además de las del perfil, para descubrir centralitas en otros modelos. */
    val extraScan = listOf(0x0E, 0x15, 0x20, 0x22, 0x2C, 0x38, 0x41, 0x56, 0x5C, 0x63, 0x68, 0x6A, 0x6C, 0x7A)
}

/** Textos de averías conocidas. Se irá ampliando con los logs. */
object DtcTexts {
    private val map = mapOf(
        0x80402B to "Bloqueo eléctrico del manillar",
    )
    fun text(code: Int): String = map[code] ?: when (code shr 16) {
        // En BMW, el rango E1xxxx corresponde a averías de comunicación por el bus
        0xE1 -> "Comunicación CAN: falta o falla un mensaje de otra centralita"
        else -> "Avería desconocida"
    }
}

/**
 * Interpretación de bloques de codificación (solo lectura).
 * Descifrado comparando el Body-Controller con 3 y con 5 niveles de puños (logs del 19/12 y 28/12/2026).
 */
object Coding {
    /** Body-Controller Light de la K83, bloque 22 3001 (datos sin 62 + DID). */
    fun bcoK83(d: ByteArray): List<ConfigItem> {
        if (d.size < 80) return emptyList()
        fun u8(i: Int) = d[i].toInt() and 0xFF
        val steps = u8(69)
        if (steps !in 1..5) return emptyList()
        val items = mutableListOf(ConfigItem("Puños calefactables: niveles", "$steps"))
        for (i in 0 until steps) {
            val left = u8(70 + 2 * i)
            val right = u8(71 + 2 * i)
            items += ConfigItem(
                "Puños, nivel ${i + 1}",
                if (left == right) "$left %" else "izq. $left % · der. $right %",
            )
        }
        return items
    }
}

/** Extrae y convierte un parámetro de los datos de un bloque. */
fun LiveParam.decode(data: ByteArray): Double? {
    if (offset + size > data.size) return null
    var raw = 0L
    for (i in 0 until size) raw = (raw shl 8) or (data[offset + i].toLong() and 0xFF)
    if (invalidRaw != null && raw == invalidRaw) return null
    if (signed) {
        val bits = size * 8
        if (raw and (1L shl (bits - 1)) != 0L) raw -= (1L shl bits)
    }
    return convert(raw)
}
