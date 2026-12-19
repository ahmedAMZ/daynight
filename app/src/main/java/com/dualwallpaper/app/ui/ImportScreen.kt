package com.dualwallpaper.app.ui

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dualwallpaper.app.Applier
import com.dualwallpaper.app.Images
import com.dualwallpaper.app.Mode
import com.dualwallpaper.app.R
import com.dualwallpaper.app.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Small dialog shown over the gallery app: use this image as Light, Dark or both wallpapers. */
@Composable
fun ImportDialog(uri: Uri, onFinish: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    val screen = remember { Images.screenSize(context) }
    val ratio = screen.first.toFloat() / screen.second

    val preview by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            try {
                Images.decodeCover(context, uri, 360, (360L * screen.second / screen.first).toInt())
            } catch (e: Throwable) {
                null
            }
        }
    }

    fun save(modes: List<Mode>) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                var all = true
                for (mode in modes) {
                    if (!Store.saveFromUri(context, uri, mode)) all = false
                }
                val current = Store.currentMode(context.resources.configuration)
                if (all && Store.isEnabled(context) && current in modes) {
                    Applier.apply(context, current)
                }
                all
            }
            Toast.makeText(
                context,
                if (ok) R.string.wallpaper_saved else R.string.save_failed,
                Toast.LENGTH_SHORT
            ).show()
            if (ok && !Store.isEnabled(context)) {
                Toast.makeText(context, R.string.gen_applied_off_hint, Toast.LENGTH_LONG).show()
            }
            onFinish()
        }
    }

    AlertDialog(
        onDismissRequest = { onFinish() },
        confirmButton = {
            TextButton(onClick = { onFinish() }) {
                Text(stringResource(R.string.cancel))
            }
        },
        title = { Text(stringResource(R.string.import_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val bitmap = preview
                if (bitmap != null) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .height(220.dp)
                            .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Button(
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { save(listOf(Mode.LIGHT)) }
                ) {
                    Text(stringResource(R.string.import_light))
                }
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { save(listOf(Mode.DARK)) }
                ) {
                    Text(stringResource(R.string.import_dark))
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { save(listOf(Mode.LIGHT, Mode.DARK)) }
                ) {
                    Text(stringResource(R.string.import_both))
                }
            }
        }
    )
}
