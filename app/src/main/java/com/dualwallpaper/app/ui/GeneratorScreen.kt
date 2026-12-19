package com.dualwallpaper.app.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.dualwallpaper.app.Applier
import com.dualwallpaper.app.GenStyle
import com.dualwallpaper.app.Generator
import com.dualwallpaper.app.Images
import com.dualwallpaper.app.Mode
import com.dualwallpaper.app.R
import com.dualwallpaper.app.Store
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Swatch(val hue: Float, val sat: Float, val color: Color)

private val presetHues = listOf(355f, 25f, 48f, 130f, 175f, 205f, 255f, 285f, 325f)

private fun hslColor(h: Float, s: Float, l: Float): Color =
    Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))

@Composable
fun GeneratorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val (screenW, screenH) = remember { Images.screenSize(context) }
    val previewW = 360
    val previewH = (previewW.toLong() * screenH / screenW).toInt()

    var hue by remember { mutableFloatStateOf(200f) }
    var sat by remember { mutableFloatStateOf(0.65f) }
    var style by remember { mutableStateOf<GenStyle?>(null) }
    var seed by remember { mutableLongStateOf(System.nanoTime()) }
    var light by remember { mutableStateOf<Bitmap?>(null) }
    var dark by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }

    val swatches = remember {
        val sysColor = ContextCompat.getColor(context, android.R.color.system_accent1_600)
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(sysColor, hsl)
        val sysSat = hsl[1].coerceIn(0.35f, 0.9f)
        val list = ArrayList<Swatch>()
        list.add(Swatch(hsl[0], sysSat, Color(sysColor)))
        for (h in presetHues) {
            list.add(Swatch(h, 0.65f, hslColor(h, 0.65f, 0.5f)))
        }
        list
    }

    // Regenerate the preview whenever an input changes (slider moves are debounced).
    LaunchedEffect(hue, sat, style, seed) {
        delay(120)
        val pair = withContext(Dispatchers.Default) {
            Pair(
                Generator.generate(previewW, previewH, hue, sat, style, seed, false),
                Generator.generate(previewW, previewH, hue, sat, style, seed, true)
            )
        }
        light = pair.first
        dark = pair.second
    }

    val seedColor = hslColor(hue, sat, 0.5f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back)
                )
            }
            Text(
                text = stringResource(R.string.generator_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(12.dp))

        // Previews: light + dark side by side
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PreviewCard(label = stringResource(R.string.light), bitmap = light, modifier = Modifier.weight(1f), ratio = screenW.toFloat() / screenH)
            PreviewCard(label = stringResource(R.string.dark), bitmap = dark, modifier = Modifier.weight(1f), ratio = screenW.toFloat() / screenH)
        }

        Spacer(Modifier.height(20.dp))

        Text(stringResource(R.string.gen_color), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(swatches) { sw ->
                val selected = abs(sw.hue - hue) < 1f
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(sw.color)
                        .then(
                            if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            else Modifier
                        )
                        .clickable {
                            hue = sw.hue
                            sat = sw.sat
                        }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.gen_hue), style = MaterialTheme.typography.labelLarge)
        Slider(
            value = hue,
            onValueChange = { hue = it },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(thumbColor = seedColor, activeTrackColor = seedColor)
        )
        Text(stringResource(R.string.gen_saturation), style = MaterialTheme.typography.labelLarge)
        Slider(
            value = sat,
            onValueChange = { sat = it },
            valueRange = 0.3f..1f,
            colors = SliderDefaults.colors(thumbColor = seedColor, activeTrackColor = seedColor)
        )

        Spacer(Modifier.height(12.dp))

        Text(stringResource(R.string.gen_style), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        val styles: List<GenStyle?> = listOf<GenStyle?>(null) + GenStyle.values().toList()
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(styles) { option ->
                FilterChip(
                    selected = style == option,
                    onClick = { style = option },
                    label = { Text(stringResource(styleLabel(option))) }
                )
            }
        }

        Spacer(Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = { seed = System.nanoTime() },
                enabled = !busy,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.gen_shuffle))
            }
            Button(
                enabled = !busy,
                modifier = Modifier.weight(1f),
                onClick = {
                    val h = hue
                    val s = sat
                    val st = style
                    val sd = seed
                    scope.launch {
                        busy = true
                        val ok = withContext(Dispatchers.IO) {
                            try {
                                val l = Generator.generate(screenW, screenH, h, s, st, sd, false)
                                val d = Generator.generate(screenW, screenH, h, s, st, sd, true)
                                val savedLight = Store.saveBitmap(context, Mode.LIGHT, l)
                                val savedDark = Store.saveBitmap(context, Mode.DARK, d)
                                l.recycle()
                                d.recycle()
                                savedLight && savedDark &&
                                    Applier.apply(context, Store.currentMode(context.resources.configuration))
                            } catch (e: Throwable) {
                                false
                            }
                        }
                        busy = false
                        Toast.makeText(
                            context,
                            if (ok) R.string.gen_applied else R.string.gen_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                        if (ok && !Store.isEnabled(context)) {
                            Toast.makeText(context, R.string.gen_applied_off_hint, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            ) {
                Text(stringResource(R.string.gen_use))
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

private fun styleLabel(style: GenStyle?): Int = when (style) {
    null -> R.string.style_random
    GenStyle.BLOBS -> R.string.style_blobs
    GenStyle.WAVES -> R.string.style_waves
    GenStyle.RINGS -> R.string.style_rings
    GenStyle.SHAPES -> R.string.style_shapes
    GenStyle.BANDS -> R.string.style_bands
}

@Composable
private fun PreviewCard(label: String, bitmap: Bitmap?, ratio: Float, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Card(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}
