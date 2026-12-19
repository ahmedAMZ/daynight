package com.dualwallpaper.app.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.dualwallpaper.app.Applier
import com.dualwallpaper.app.Gallery
import com.dualwallpaper.app.GenStyle
import com.dualwallpaper.app.Generator
import com.dualwallpaper.app.Images
import com.dualwallpaper.app.Library
import com.dualwallpaper.app.Mode
import com.dualwallpaper.app.R
import com.dualwallpaper.app.Store
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Swatch(val hue: Float, val sat: Float, val color: Color)

/** One generated wallpaper pair (everything needed to rebuild it). */
private class Params(
    val hue: Float,
    val sat: Float,
    val style: GenStyle?,
    val seed: Long,
    val count: Int
)

private val presetHues = listOf(355f, 25f, 48f, 130f, 175f, 205f, 255f, 285f, 325f)

private fun hslColor(h: Float, s: Float, l: Float): Color =
    Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))

private fun styleFromName(name: String): GenStyle? =
    GenStyle.values().firstOrNull { it.name == name }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneratorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val (screenW, screenH) = remember { Images.screenSize(context) }
    val previewW = 360
    val previewH = (previewW.toLong() * screenH / screenW).toInt()

    val saved = remember { Store.loadGen(context) }
    val initialStyle = remember { styleFromName(saved.style) }
    val initialSeed = remember { System.nanoTime() }
    val initialCount = remember {
        val sp = Generator.spec(initialStyle ?: Generator.resolveStyle(null, initialSeed))
        saved.count.coerceIn(sp.min, sp.max)
    }

    var hue by remember { mutableFloatStateOf(saved.hue) }
    var sat by remember { mutableFloatStateOf(saved.sat) }
    var count by remember { mutableIntStateOf(initialCount) }
    var style by remember { mutableStateOf(initialStyle) }
    var seed by remember { mutableLongStateOf(initialSeed) }
    var light by remember { mutableStateOf<Bitmap?>(null) }
    var dark by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var favKey by remember { mutableStateOf<String?>(null) }
    var favId by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }

    // History of generated wallpapers, for the previous / next arrows.
    val history = remember {
        mutableStateListOf(Params(saved.hue, saved.sat, initialStyle, initialSeed, initialCount))
    }
    var idx by remember { mutableIntStateOf(0) }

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
    LaunchedEffect(hue, sat, style, seed, count) {
        val snap = Params(hue, sat, style, seed, count)
        val at = idx
        delay(120)
        val pair = withContext(Dispatchers.Default) {
            Pair(
                Generator.generate(previewW, previewH, snap.hue, snap.sat, snap.style, snap.seed, false, snap.count),
                Generator.generate(previewW, previewH, snap.hue, snap.sat, snap.style, snap.seed, true, snap.count)
            )
        }
        light = pair.first
        dark = pair.second
        if (at in history.indices) history[at] = snap
        Store.saveGen(context, snap.hue, snap.sat, snap.style?.name ?: "", snap.count)
    }

    val seedColor = hslColor(hue, sat, 0.5f)
    val resolvedStyle = Generator.resolveStyle(style, seed)
    val countSpec = Generator.spec(resolvedStyle)
    val shownCount = count.coerceIn(countSpec.min, countSpec.max)
    val currentKey = "$hue|$sat|${style?.name}|$seed|$shownCount"
    val isFavorite = favKey == currentKey

    fun toast(resId: Int) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    fun applyParams(p: Params) {
        hue = p.hue
        sat = p.sat
        style = p.style
        seed = p.seed
        count = p.count
    }

    fun goTo(i: Int) {
        idx = i
        applyParams(history[i])
    }

    fun generateNew() {
        val newSeed = System.nanoTime()
        var newCount = shownCount
        if (style == null) {
            val after = Generator.resolveStyle(null, newSeed)
            if (after != resolvedStyle) newCount = Generator.spec(after).default
        }
        val p = Params(hue, sat, style, newSeed, newCount)
        history.add(p)
        while (history.size > 60) history.removeAt(0)
        idx = history.size - 1
        applyParams(p)
    }

    val previewHeight: Dp = (LocalConfiguration.current.screenHeightDp * 0.27f).dp
    val ratio = screenW.toFloat() / screenH

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back)
                )
            }
            Text(
                text = stringResource(R.string.generator_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        // Smaller previews with previous / next arrows.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (idx > 0) goTo(idx - 1) },
                enabled = idx > 0 && !busy
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.gen_prev)
                )
            }
            PreviewCard(
                label = stringResource(R.string.light),
                bitmap = light,
                ratio = ratio,
                height = previewHeight
            )
            Spacer(Modifier.width(10.dp))
            PreviewCard(
                label = stringResource(R.string.dark),
                bitmap = dark,
                ratio = ratio,
                height = previewHeight
            )
            IconButton(
                onClick = { if (idx < history.size - 1) goTo(idx + 1) else generateNew() },
                enabled = !busy
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.gen_next)
                )
            }
        }

        // Two menus: Colors | Shapes.
        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text(stringResource(R.string.tab_colors)) }
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text(stringResource(R.string.tab_shapes)) }
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (tab == 0) {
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
            } else {
                Text(stringResource(R.string.gen_style), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                val styles: List<GenStyle?> = listOf<GenStyle?>(null) + GenStyle.values().toList()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    styles.forEach { option ->
                        FilterChip(
                            selected = style == option,
                            onClick = {
                                style = option
                                count = if (option != null) {
                                    Generator.spec(option).default
                                } else {
                                    val sp = Generator.spec(Generator.resolveStyle(null, seed))
                                    shownCount.coerceIn(sp.min, sp.max)
                                }
                            },
                            label = { Text(stringResource(styleLabel(option))) }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.gen_count), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = shownCount.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = shownCount.toFloat(),
                    onValueChange = { count = it.roundToInt() },
                    valueRange = countSpec.min.toFloat()..countSpec.max.toFloat()
                )
            }
        }

        // Actions pinned at the bottom.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { generateNew() },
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
                        val cn = shownCount
                        scope.launch {
                            busy = true
                            val ok = withContext(Dispatchers.IO) {
                                try {
                                    val l = Generator.generate(screenW, screenH, h, s, st, sd, false, cn)
                                    val d = Generator.generate(screenW, screenH, h, s, st, sd, true, cn)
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
                            toast(if (ok) R.string.gen_applied else R.string.gen_failed)
                            if (ok && !Store.isEnabled(context)) {
                                Toast.makeText(context, R.string.gen_applied_off_hint, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.gen_use))
                }
            }

            // Save to device + heart (save inside the app)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalButton(
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val h = hue
                        val s = sat
                        val st = style
                        val sd = seed
                        val cn = shownCount
                        scope.launch {
                            busy = true
                            val ok = withContext(Dispatchers.IO) {
                                try {
                                    val l = Generator.generate(screenW, screenH, h, s, st, sd, false, cn)
                                    val d = Generator.generate(screenW, screenH, h, s, st, sd, true, cn)
                                    val stamp = System.currentTimeMillis()
                                    val a = Gallery.saveBitmap(context, l, "DualWallpaper_${stamp}_light")
                                    val b = Gallery.saveBitmap(context, d, "DualWallpaper_${stamp}_dark")
                                    l.recycle()
                                    d.recycle()
                                    a && b
                                } catch (e: Throwable) {
                                    false
                                }
                            }
                            busy = false
                            toast(if (ok) R.string.gen_saved_device else R.string.gen_save_failed)
                        }
                    }
                ) {
                    Text(stringResource(R.string.gen_save_device))
                }
                IconButton(
                    enabled = !busy,
                    onClick = {
                        val key = currentKey
                        val h = hue
                        val s = sat
                        val st = style
                        val sd = seed
                        val cn = shownCount
                        val existing = favId
                        scope.launch {
                            busy = true
                            if (favKey == key && existing != null) {
                                withContext(Dispatchers.IO) { Library.delete(context, existing) }
                                favKey = null
                                favId = null
                                toast(R.string.fav_removed)
                            } else {
                                val id = withContext(Dispatchers.IO) {
                                    try {
                                        val l = Generator.generate(screenW, screenH, h, s, st, sd, false, cn)
                                        val d = Generator.generate(screenW, screenH, h, s, st, sd, true, cn)
                                        val newId = Library.add(context, l, d)
                                        l.recycle()
                                        d.recycle()
                                        newId
                                    } catch (e: Throwable) {
                                        null
                                    }
                                }
                                if (id != null) {
                                    favKey = key
                                    favId = id
                                    toast(R.string.fav_saved)
                                } else {
                                    toast(R.string.gen_save_failed)
                                }
                            }
                            busy = false
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = stringResource(R.string.gen_favorite),
                        tint = if (isFavorite) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

private fun styleLabel(style: GenStyle?): Int = when (style) {
    null -> R.string.style_random
    GenStyle.BLOBS -> R.string.style_blobs
    GenStyle.WAVES -> R.string.style_waves
    GenStyle.RINGS -> R.string.style_rings
    GenStyle.SHAPES -> R.string.style_shapes
    GenStyle.BANDS -> R.string.style_bands
    GenStyle.MOSAIC -> R.string.style_mosaic
    GenStyle.NESTED -> R.string.style_nested
    GenStyle.CONFETTI -> R.string.style_confetti
    GenStyle.ORGANIC -> R.string.style_organic
    GenStyle.PETALS -> R.string.style_petals
    GenStyle.AURORA -> R.string.style_aurora
    GenStyle.TILES -> R.string.style_tiles
    GenStyle.CONTOUR -> R.string.style_contour
    GenStyle.PASTEL -> R.string.style_pastel
    GenStyle.GRAIN -> R.string.style_grain
    GenStyle.EDGE -> R.string.style_edge
    GenStyle.CARDS -> R.string.style_cards
}

@Composable
private fun PreviewCard(label: String, bitmap: Bitmap?, ratio: Float, height: Dp, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Card(
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .height(height)
                .aspectRatio(ratio, matchHeightConstraintsFirst = true)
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
        Spacer(Modifier.height(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}
