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
            EcuDef(0x12, "MOT", "Motor (DME Bosch ME17.2.42)"),
            EcuDef(0x72, "BCO", "Body-Controller Light"),
            EcuDef(0x15, "?15", "Centralita 0x15"),
            EcuDef(0x20, "?20", "Centralita 0x20"),
            EcuDef(0x39, "ESA", "Suspensión semiactiva (ESA)"),
            EcuDef(0x40, "SLZ", "Keyless (sin llave)"),
            // Responde en el log de MotoScan completo (ID 0F9095, proveedor D0, fab. 13.09.2025).
            EcuDef(0x61, "KOMBI", "Cuadro de instrumentos (KOMBI)"),
        ),
        live = listOf(
            LiveBlock(
                ecu = 0x12, did = 0x6400,
                params = listOf(
                    // MotoScan mostró 15,55 °C en aire y refrigerante con 0x0137 en ambas posiciones.
                    // Falta saber cuál de las dos es cada una: se confirmará con el motor en marcha.
                    LiveParam("Temperatura A (aire/refrigerante)", "°C", 0, signed = true, convert = { it * 0.05 }, decimals = 2),
                    LiveParam("Temperatura B (aire/refrigerante)", "°C", 4, signed = true, convert = { it * 0.05 }, decimals = 2),
                    LiveParam("Tensión batería (motor)", "V", 2, convert = { it / 256.0 }, decimals = 2),
                ),
            ),
        ),
    )

    val all = listOf(K83)
    fun byCode(code: String?) = all.firstOrNull { it.code == code } ?: K83

    /** Direcciones que se prueban además de las del perfil, para descubrir centralitas en otros modelos. */
    val extraScan = listOf(0x22, 0x29, 0x2C, 0x5C, 0x56, 0x60, 0x63, 0x68, 0x6A, 0x6C, 0x7A)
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
