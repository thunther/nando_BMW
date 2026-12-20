package com.nando.bmw.bmw

/** Identidad de la moto leída de sus centralitas. */
data class BikeIdent(
    val series: String?,     // p. ej. "K83"
    val typeCode: String?,   // p. ej. "0K81" (código de tipo, posiciones 4-7 del VIN)
    val buildDate: String?,  // p. ej. "07/2025"
    val vin: String?,        // bastidor completo, solo se muestra en la app, nunca se envía
) {
    /** Parte del VIN que identifica el modelo, sin número de serie. */
    val vinModelPart: String? get() = vin?.substring(3, 7) ?: typeCode
}

object BikeIdentDecoder {

    /**
     * Orden de fabricación (DID 3F06 del motor): texto en caracteres de 6 bits (valor + 0x20).
     * Empieza por fecha MMAA, serie (K083) y código de tipo (0K81), seguidos del equipamiento.
     * El desplazamiento de bits inicial puede variar, así que se prueban los 6 posibles.
     */
    private val faPattern = Regex("""(\d{2})(\d{2})([A-Z])(\d{3})(\d[A-Z][0-9A-Z]{2})""")

    fun decodeFa(data: ByteArray): Triple<String, String, String>? {
        val bits = StringBuilder()
        data.forEach { bits.append(String.format("%8s", Integer.toBinaryString(it.toInt() and 0xFF)).replace(' ', '0')) }
        for (start in 0 until 6) {
            val sb = StringBuilder()
            var i = start
            while (i + 6 <= bits.length) {
                sb.append((bits.substring(i, i + 6).toInt(2) + 0x20).toChar())
                i += 6
            }
            val m = faPattern.find(sb.toString()) ?: continue
            val (mm, yy, letter, num, type) = m.destructured
            if (mm.toInt() !in 1..12) continue
            // K083 → K83 (BMW añade un 0 delante del número de serie)
            val series = letter + num.trimStart('0').padStart(2, '0')
            return Triple(series, type, "$mm/20$yy")
        }
        return null
    }

    /** Acepta un VIN de 17 caracteres válido (sin I, O, Q) que no sea todo ceros. */
    fun cleanVin(data: ByteArray): String? {
        val s = String(data, Charsets.US_ASCII).trim()
        return s.takeIf {
            it.length == 17 && it.all { c -> c.isDigit() || (c in 'A'..'Z' && c !in "IOQ") } && it.any { c -> c != '0' }
        }
    }
}
