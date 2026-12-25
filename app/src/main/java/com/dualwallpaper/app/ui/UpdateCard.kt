package com.dualwallpaper.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dualwallpaper.app.BuildConfig
import com.dualwallpaper.app.R
import com.dualwallpaper.app.Update
import com.dualwallpaper.app.Updater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/** "Check for updates" button, then download and install. */
@Composable
fun UpdateCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<Update?>(null) }
    var apk by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }

    fun run(error: Int, block: suspend () -> Unit) {
        busy = true
        message = null
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = error
            }
            busy = false
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val found = update
            val file = apk
            if (found != null) {
                Text(
                    stringResource(R.string.update_available, found.version),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(found.notes, style = MaterialTheme.typography.bodyMedium)
            }
            message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
            if (busy && found != null) {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
            Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    when {
                        BuildConfig.GITHUB_REPO.isEmpty() -> message = R.string.update_no_source
                        file != null -> Updater.install(context, file)
                        found != null -> run(R.string.update_download_failed) {
                            progress = 0f
                            val downloaded = Updater.download(context, found) { progress = it }
                            apk = downloaded
                            Updater.install(context, downloaded)
                        }
                        else -> run(R.string.update_check_failed) {
                            update = Updater.check()
                            if (update == null) message = R.string.update_latest
                        }
                    }
                }
            ) {
                Text(
                    stringResource(
                        when {
                            busy && found != null -> R.string.update_downloading
                            busy -> R.string.update_checking
                            file != null -> R.string.update_install
                            found != null -> R.string.update_now
                            else -> R.string.update_check
                        }
                    )
                )
            }
        }
    }
}
