package com.nando.bmw.bmw

/** Centralita conocida de un modelo. */
data class EcuDef(val address: Int, val shortName: String, val name: String)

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
            EcuDef(0x72, "BCO", "Body-Controller Light"),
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
    fun text(code: Int): String = map[code] ?: "Avería desconocida"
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
