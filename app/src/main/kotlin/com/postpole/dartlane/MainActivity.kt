package com.postpole.dartlane

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.postpole.dartlane.ads.ConsentManager
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.data.ThemeMode
import com.postpole.dartlane.ui.AppNavHost
import com.postpole.dartlane.ui.MainViewModel
import com.postpole.dartlane.ui.theme.DartlaneTheme
import com.postpole.dartlane.update.InAppUpdate
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    @Inject lateinit var analytics: Analytics
    @Inject lateinit var consent: ConsentManager

    private lateinit var update: InAppUpdate

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        update = InAppUpdate(this, onError = analytics::recordNonFatal)
        if (savedInstanceState == null) update.check()
        setContent {
            val theme by viewModel.theme.collectAsStateWithLifecycle()
            val updateReady by update.readyToInstall.collectAsStateWithLifecycle()
            var dismissed by rememberSaveable { mutableStateOf(false) }
            val dark = when (theme.mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DartlaneTheme(darkTheme = dark, dynamicColor = theme.dynamicColor, boardTheme = theme.boardTheme) {
                val isPro by viewModel.isPro.collectAsStateWithLifecycle()
                AppNavHost(onScreen = viewModel::onScreen, isPro = isPro)
                if (updateReady && !dismissed) {
                    AlertDialog(
                        onDismissRequest = { dismissed = true },
                        title = { Text(stringResource(R.string.update_ready_title)) },
                        text = { Text(stringResource(R.string.update_ready_message)) },
                        confirmButton = {
                            TextButton(onClick = update::completeUpdate) { Text(stringResource(R.string.update_restart)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { dismissed = true }) { Text(stringResource(R.string.update_later)) }
                        },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Only the first resume of the process does anything: consent, then (if allowed) the SDK.
        consent.onActivityResumed(this)
    }

    override fun onDestroy() {
        update.release()
        super.onDestroy()
    }
}
