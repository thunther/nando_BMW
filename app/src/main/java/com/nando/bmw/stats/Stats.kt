package com.nando.bmw.stats

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import com.nando.bmw.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** Una centralita encontrada durante el escaneo. */
data class EcuInfo(
    val address: Int,          // p. ej. 0x12
    val name: String,          // p. ej. "Motor (BMS)"
    val swVersion: String? = null,
    val hwVersion: String? = null,
    val dtcCount: Int? = null,
)

/**
 * Datos de una moto escaneada. Nunca se envía el bastidor completo:
 * solo la parte que identifica el modelo (posiciones 4-8 del VIN), sin el número de serie.
 */
data class BikeScan(
    val vinModelPart: String?, // posiciones 4-8 del VIN
    val modelName: String?,    // p. ej. "F 900 R"
    val modelYear: String?,
    val ecus: List<EcuInfo>,
)

/**
 * Estadísticas anónimas:
 *  - Aptabase (uso de la app) si hay APTABASE_KEY.
 *  - Registro propio en tu web (motos escaneadas) si hay STATS_URL.
 * El usuario puede desactivarlas desde la app.
 */
object Stats {
    private const val TAG = "Stats"
    private const val PREFS = "stats"
    private const val SESSION_TIMEOUT_MS = 60 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefs: SharedPreferences
    private var sessionId = newSessionId()
    private var lastEventAt = 0L

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.contains("install_id")) {
            prefs.edit().putString("install_id", UUID.randomUUID().toString()).apply()
        }
    }

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) { prefs.edit().putBoolean("enabled", value).apply() }

    /** true hasta que el usuario haya visto el aviso de estadísticas. */
    var noticePending: Boolean
        get() = !prefs.getBoolean("notice_seen", false)
        set(value) { prefs.edit().putBoolean("notice_seen", !value).apply() }

    /** No se envía nada hasta que el usuario haya visto el aviso, ni si lo ha desactivado. */
    private fun canSend() = enabled && !noticePending

    private val installId: String get() = prefs.getString("install_id", "") ?: ""

    // ── Aptabase ────────────────────────────────────────────────────────────

    fun track(event: String, props: Map<String, Any> = emptyMap()) {
        if (!canSend() || BuildConfig.APTABASE_KEY.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now - lastEventAt > SESSION_TIMEOUT_MS) sessionId = newSessionId()
        lastEventAt = now

        val body = JSONObject().apply {
            put("timestamp", isoNow())
            put("sessionId", sessionId)
            put("eventName", event)
            put("systemProps", JSONObject().apply {
                put("isDebug", BuildConfig.DEBUG)
                put("osName", "Android")
                put("osVersion", Build.VERSION.RELEASE ?: "")
                put("locale", Locale.getDefault().toLanguageTag())
                put("appVersion", BuildConfig.VERSION_NAME)
                put("appBuildNumber", BuildConfig.VERSION_CODE.toString())
                put("sdkVersion", "nando_bmw@1")
                put("deviceModel", Build.MODEL ?: "")
            })
            put("props", JSONObject().apply {
                props.forEach { (k, v) -> put(k, if (v is Number) v else v.toString()) }
            })
        }
        scope.launch { post(aptabaseUrl() ?: return@launch, body.toString(), mapOf("App-Key" to BuildConfig.APTABASE_KEY)) }
    }

    private fun aptabaseUrl(): String? {
        val region = BuildConfig.APTABASE_KEY.split("-").getOrNull(1) ?: return null
        val host = when (region) {
            "EU" -> "https://eu.aptabase.com"
            "US" -> "https://us.aptabase.com"
            else -> return null
        }
        return "$host/api/v0/event"
    }

    // ── Registro de motos en tu web ─────────────────────────────────────────

    fun reportBike(scan: BikeScan) {
        if (!canSend()) return
        track("moto_escaneada", buildMap<String, Any> {
            put("modelo", scan.modelName ?: "desconocido")
            put("anio", scan.modelYear ?: "?")
            put("centralitas", scan.ecus.size)
        })
        if (BuildConfig.STATS_URL.isEmpty()) return

        val body = JSONObject().apply {
            put("install_id", installId)
            put("app_version", BuildConfig.VERSION_NAME)
            put("android", Build.VERSION.RELEASE ?: "")
            put("device", Build.MODEL ?: "")
            put("vin_model", scan.vinModelPart ?: JSONObject.NULL)
            put("model", scan.modelName ?: JSONObject.NULL)
            put("year", scan.modelYear ?: JSONObject.NULL)
            put("ecus", JSONArray().apply {
                scan.ecus.forEach { e ->
                    put(JSONObject().apply {
                        put("addr", "%02X".format(e.address))
                        put("name", e.name)
                        put("sw", e.swVersion ?: JSONObject.NULL)
                        put("hw", e.hwVersion ?: JSONObject.NULL)
                        put("dtc", e.dtcCount ?: JSONObject.NULL)
                    })
                }
            })
        }
        scope.launch {
            post(BuildConfig.STATS_URL, body.toString(), mapOf("X-Token" to BuildConfig.STATS_TOKEN))
        }
    }

    // ── Utilidades ──────────────────────────────────────────────────────────

    private fun post(url: String, json: String, headers: Map<String, String>) {
        try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            conn.outputStream.use { it.write(json.toByteArray()) }
            val code = conn.responseCode
            if (code >= 300) Log.w(TAG, "POST $url → $code")
            conn.disconnect()
        } catch (e: Exception) {
            Log.w(TAG, "POST $url falló: ${e.message}")
        }
    }

    private fun isoNow(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date())

    private fun newSessionId() = UUID.randomUUID().toString().lowercase()
}
