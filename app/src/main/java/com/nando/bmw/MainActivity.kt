package com.nando.bmw

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nando.bmw.stats.Stats
import com.nando.bmw.ui.MainScreen
import com.nando.bmw.ui.NandoBmwTheme
import com.nando.bmw.ui.NbColors
import com.nando.bmw.ui.UpdateState
import com.nando.bmw.update.Updater
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var afterPermission: (() -> Unit)? = null

    private val btPermissions: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.all { it }) afterPermission?.invoke()
        else Toast.makeText(this, "Sin permiso de Bluetooth no se puede conectar con la interfaz", Toast.LENGTH_LONG).show()
        afterPermission = null
    }

    /** Ejecuta [action] cuando haya permisos de Bluetooth (los pide si hace falta). */
    private fun withBtPermission(action: () -> Unit) {
        val missing = btPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) action() else {
            afterPermission = action
            permissionLauncher.launch(missing.toTypedArray())
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Stats.init(this)
        Stats.track("app_abierta")

        setContent {
            NandoBmwTheme {
                val scope = rememberCoroutineScope()
                var update by remember { mutableStateOf<UpdateState>(UpdateState.None) }
                var statsEnabled by remember { mutableStateOf(Stats.enabled) }
                var showNotice by remember { mutableStateOf(Stats.noticePending) }

                LaunchedEffect(Unit) {
                    // En Google Play las actualizaciones las gestiona la propia tienda
                    if (BuildConfig.SELF_UPDATE) Updater.check()?.let { update = UpdateState.Available(it) }
                }

                Scaffold(modifier = Modifier.fillMaxSize(), containerColor = NbColors.Fondo) { padding ->
                    MainScreen(
                        versionName = BuildConfig.VERSION_NAME,
                        update = update,
                        onUpdate = { info ->
                            if (Updater.needsInstallPermission(this)) {
                                Updater.openInstallPermissionSettings(this)
                                return@MainScreen
                            }
                            scope.launch {
                                try {
                                    update = UpdateState.Downloading(info, 0f)
                                    val apk = Updater.download(this@MainActivity, info) { p ->
                                        update = UpdateState.Downloading(info, p)
                                    }
                                    Stats.track("actualizacion", mapOf("a" to info.version))
                                    update = UpdateState.Available(info)
                                    Updater.install(this@MainActivity, apk)
                                } catch (e: Exception) {
                                    update = UpdateState.Error("No se pudo descargar la actualización: ${e.message}")
                                }
                            }
                        },
                        onDismissUpdate = { update = UpdateState.None },
                        statsEnabled = statsEnabled,
                        onStatsChange = {
                            Stats.enabled = it
                            statsEnabled = it
                        },
                        showStatsNotice = showNotice,
                        onStatsNoticeClosed = {
                            Stats.noticePending = false
                            showNotice = false
                        },
                        withBtPermission = ::withBtPermission,
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }
    }
}
