package com.nando.bmw

import android.os.Bundle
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
                    Updater.check()?.let { update = UpdateState.Available(it) }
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
                        modifier = Modifier.padding(padding),
                    )
                }
            }
        }
    }
}
