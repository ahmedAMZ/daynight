package com.dualwallpaper.app.ui

import android.Manifest
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.dualwallpaper.app.Applier
import com.dualwallpaper.app.R
import com.dualwallpaper.app.SkyMath
import com.dualwallpaper.app.SkyRenderer
import com.dualwallpaper.app.SkyStore
import com.dualwallpaper.app.SkyWallpaperService
import com.dualwallpaper.app.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale

private val presetNames = listOf(
    R.string.live_horizon, R.string.live_hills, R.string.live_ocean, R.string.live_abstract
)

private fun currentHour(): Float {
    val now = System.currentTimeMillis()
    return ((now - SkyMath.dayStart(now)) / 3_600_000f).coerceIn(0f, 23.99f)
}

private fun formatHour(hour: Float): String {
    val total = (hour * 60f).toInt().coerceIn(0, 24 * 60 - 1)
    return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
}

/** Third main tab: the sky live wallpaper (preview, styles, location, apply). */
@Composable
fun LiveSection() {
    val context = LocalContext.current

    var preset by remember { mutableIntStateOf(SkyStore.preset(context)) }
    var hour by remember { mutableFloatStateOf(currentHour()) }
    var locationRevision by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(SkyStore.isActive(context)) }

    // Refresh "active" when the user comes back from the system wallpaper screen.
    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) active = SkyStore.isActive(context)
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    val location = remember(locationRevision) { SkyStore.location(context) }
    val lat = location.first
    val lon = location.second
    val hasLocation = remember(locationRevision) { SkyStore.hasLocation(context) }

    val dayStart = remember { SkyMath.dayStart(System.currentTimeMillis()) }
    val previewMillis = dayStart + (hour * 3_600_000f).toLong()

    val previews by produceState<List<Bitmap>>(emptyList(), hour, lat, lon) {
        value = withContext(Dispatchers.Default) {
            val sun = SkyMath.sunPosition(previewMillis, lat, lon)
            val list = ArrayList<Bitmap>()
            for (i in 0 until SkyStore.PRESET_COUNT) {
                list.add(SkyRenderer(i).render(120, 240, sun, 3f))
            }
            list
        }
    }
    val bigPreview by produceState<Bitmap?>(null, hour, lat, lon, preset) {
        value = withContext(Dispatchers.Default) {
            val sun = SkyMath.sunPosition(previewMillis, lat, lon)
            SkyRenderer(preset).render(360, 720, sun, 3f)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            SkyStore.updateLocation(context) { ok ->
                if (ok) locationRevision++
                Toast.makeText(
                    context,
                    if (ok) R.string.live_location_updated else R.string.live_location_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            Toast.makeText(context, R.string.live_location_failed, Toast.LENGTH_SHORT).show()
        }
    }

    fun updateLocation() {
        if (SkyStore.hasLocationPermission(context)) {
            SkyStore.updateLocation(context) { ok ->
                if (ok) locationRevision++
                Toast.makeText(
                    context,
                    if (ok) R.string.live_location_updated else R.string.live_location_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    fun setLive() {
        val component = ComponentName(context, SkyWallpaperService::class.java)
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
        try {
            context.startActivity(direct)
        } catch (e: Exception) {
            try {
                context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            } catch (e2: Exception) {
                Toast.makeText(context, R.string.live_open_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun backToStatic() {
        val mode = Store.currentMode(context.resources.configuration)
        val ok = Applier.apply(context, mode)
        if (ok) {
            active = SkyStore.isActive(context)
        } else {
            Toast.makeText(context, R.string.live_back_failed, Toast.LENGTH_SHORT).show()
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.live_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(Modifier.height(16.dp))

        // big preview
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Card(
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth(0.56f)
                    .aspectRatio(0.5f)
            ) {
                val bmp = bigPreview
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // time-of-day slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.live_time, formatHour(hour)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 8.dp)
            )
            TextButton(onClick = { hour = currentHour() }) {
                Text(stringResource(R.string.live_now))
            }
        }
        Slider(
            value = hour,
            onValueChange = { hour = it },
            valueRange = 0f..23.99f
        )

        Spacer(Modifier.height(8.dp))

        // style thumbnails
        Text(
            text = stringResource(R.string.live_styles),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 0 until SkyStore.PRESET_COUNT) {
                val selected = i == preset
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            preset = i
                            SkyStore.setPreset(context, i)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.5f)
                    ) {
                        val thumb = previews.getOrNull(i)
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text(
                        text = stringResource(presetNames[i]),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // location + sun times
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) {
                Text(
                    text = stringResource(R.string.live_location),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = if (hasLocation) {
                        stringResource(
                            R.string.live_location_saved,
                            String.format(Locale.US, "%.2f°", lat),
                            String.format(Locale.US, "%.2f°", lon)
                        )
                    } else {
                        stringResource(R.string.live_location_approx)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                val times = remember(lat, lon) { SkyMath.sunTimes(dayStart, lat, lon) }
                val rise = times.first
                val set = times.second
                val timeFormat = remember { DateFormat.getTimeFormat(context) }
                Text(
                    text = if (rise != null && set != null) {
                        stringResource(
                            R.string.live_sun_times,
                            timeFormat.format(Date(rise)),
                            timeFormat.format(Date(set))
                        )
                    } else {
                        stringResource(R.string.live_no_sun)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                FilledTonalButton(onClick = { updateLocation() }) {
                    Text(stringResource(R.string.live_update_location))
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (active) {
            Text(
                text = stringResource(R.string.live_active),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = { setLive() }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.live_set))
        }
        if (active) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { backToStatic() }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.live_back))
            }
        }
    }
}
