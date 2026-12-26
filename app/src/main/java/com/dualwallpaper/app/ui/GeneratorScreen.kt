package com.dualwallpaper.app.ui

import androidx.compose.foundation.horizontalScroll
import com.dualwallpaper.app.Tune
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.graphicsLayer
import com.dualwallpaper.app.Recipe
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import com.dualwallpaper.app.ShapeKind
import com.dualwallpaper.app.Shapes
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
    val count: Int,
    val kinds: List<ShapeKind>,
    val size: Float,
    val tune: Tune
)

private val presetHues = listOf(355f, 25f, 48f, 130f, 175f, 205f, 255f, 285f, 325f)

private fun hslColor(h: Float, s: Float, l: Float): Color =
    Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))

private fun styleFromName(name: String): GenStyle? =
    GenStyle.values().firstOrNull { it.name == name }

/** Number of shapes the user last chose for [target] (or the style's default). */
private fun savedCount(context: android.content.Context, target: GenStyle): Int {
    val sp = Generator.spec(target)
    return (Store.styleCount(context, target.name) ?: sp.default).coerceIn(sp.min, sp.max)
}

/** Shape types the user last chose for [target] (or the style's default). */
private fun savedKinds(context: android.content.Context, target: GenStyle): List<ShapeKind> {
    val parsed = (Store.styleShapes(context, target.name) ?: "").split(",").mapNotNull { name ->
        ShapeKind.values().firstOrNull { it.name == name }
    }
    return if (parsed.isEmpty()) Generator.defaultKinds(target) else parsed
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GeneratorScreen(editId: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val (screenW, screenH) = remember { Images.screenSize(context) }
    val previewW = 360
    val previewH = (previewW.toLong() * screenH / screenW).toInt()

    val saved = remember { Store.loadGen(context) }
    val edit = remember { editId?.let { Library.recipe(context, it) } }
    val initialStyle = remember { styleFromName(edit?.style ?: saved.style) }
    val initialSeed = remember { edit?.seed ?: System.nanoTime() }
    val initialCount = remember {
        edit?.count ?: savedCount(context, initialStyle ?: Generator.resolveStyle(null, initialSeed))
    }

    val initialKinds = remember {
        val stored = edit?.kinds.orEmpty().split(",").mapNotNull { name ->
            ShapeKind.values().firstOrNull { it.name == name }
        }
        stored.ifEmpty { savedKinds(context, initialStyle ?: Generator.resolveStyle(null, initialSeed)) }
    }

    var hue by remember { mutableFloatStateOf(edit?.hue ?: saved.hue) }
    var sat by remember { mutableFloatStateOf(edit?.sat ?: saved.sat) }
    var count by remember { mutableIntStateOf(initialCount) }
    var shapeSize by remember { mutableFloatStateOf(edit?.size ?: Store.genSize(context)) }
    var tune by remember { mutableStateOf(Tune.parse(edit?.tune ?: Store.genTune(context))) }
    var style by remember { mutableStateOf(initialStyle) }
    var seed by remember { mutableLongStateOf(initialSeed) }
    var kinds by remember { mutableStateOf(initialKinds) }
    var light by remember { mutableStateOf<Bitmap?>(null) }
    var dark by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    // Saved pairs of this session: generator state -> library id.
    val favorites = remember { mutableStateMapOf<String, String>() }
    var favBusy by remember { mutableStateOf(false) }
    val heartScale = remember { Animatable(1f) }
    var sheet by rememberSaveable { mutableIntStateOf(-1) }
    var tool by rememberSaveable { mutableIntStateOf(0) }

    // History of generated wallpapers, for the previous / next arrows.
    val history = remember {
        mutableStateListOf(Params(hue, sat, initialStyle, initialSeed, initialCount, initialKinds, shapeSize, tune))
    }
    var idx by remember { mutableIntStateOf(0) }
    var showColorDialog by remember { mutableStateOf(false) }
    var swipeTipDone by remember { mutableStateOf(Store.swipeTipDone(context)) }
    var customColors by remember {
        mutableStateOf(Store.customColors(context).split(";").mapNotNull { entry ->
            val p = entry.split(":")
            val h = p.getOrNull(0)?.toFloatOrNull()
            val s = p.getOrNull(1)?.toFloatOrNull()
            if (h != null && s != null) h to s else null
        })
    }
    fun sameColor(h: Float, s: Float) = abs(h - hue) < 1f && abs(s - sat) < 0.01f
    fun saveColors(list: List<Pair<Float, Float>>) {
        customColors = list
        Store.setCustomColors(context, list.joinToString(";") { "${it.first}:${it.second}" })
    }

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
    LaunchedEffect(hue, sat, style, seed, count, kinds, shapeSize, tune) {
        val snap = Params(hue, sat, style, seed, count, kinds, shapeSize, tune)
        val at = idx
        delay(120)
        val pair = withContext(Dispatchers.Default) {
            Pair(
                Generator.generate(previewW, previewH, snap.hue, snap.sat, snap.style, snap.seed, false, snap.count, snap.kinds, snap.size, snap.tune),
                Generator.generate(previewW, previewH, snap.hue, snap.sat, snap.style, snap.seed, true, snap.count, snap.kinds, snap.size, snap.tune)
            )
        }
        light = pair.first
        dark = pair.second
        if (at in history.indices) history[at] = snap
        Store.saveGen(context, snap.hue, snap.sat, snap.style?.name ?: "", snap.count, snap.kinds.joinToString(",") { it.name })
        Store.setGenSize(context, snap.size)
        Store.setGenTune(context, snap.tune.serialize())
    }

    val seedColor = hslColor(hue, sat, 0.5f)
    val resolvedStyle = Generator.resolveStyle(style, seed)
    val countSpec = Generator.spec(resolvedStyle)
    val shownCount = count.coerceIn(countSpec.min, countSpec.max)
    val currentKey = "$hue|$sat|${style?.name}|$seed|$shownCount|${kinds.joinToString(",") { it.name }}|$shapeSize|${tune.serialize()}"
    val isFavorite = favorites.containsKey(currentKey)
    LaunchedEffect(Unit) {
        if (edit != null && editId != null) favorites[currentKey] = editId
    }

    fun toast(resId: Int) {
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    fun applyParams(p: Params) {
        hue = p.hue
        sat = p.sat
        style = p.style
        seed = p.seed
        count = p.count
        shapeSize = p.size
        tune = p.tune
        kinds = p.kinds
    }

    fun goTo(i: Int) {
        idx = i
        applyParams(history[i])
    }

    fun generateNew() {
        val newSeed = System.nanoTime()
        var newCount = shownCount
        var newKinds = kinds
        if (style == null) {
            val after = Generator.resolveStyle(null, newSeed)
            if (after != resolvedStyle) {
                newCount = savedCount(context, after)
                newKinds = savedKinds(context, after)
            }
        }
        val p = Params(hue, sat, style, newSeed, newCount, newKinds, shapeSize, tune)
        history.add(p)
        while (history.size > 60) history.removeAt(0)
        idx = history.size - 1
        applyParams(p)
    }

    val swipeX = remember { Animatable(0f) }
    val swipeThreshold = with(LocalDensity.current) { 70.dp.toPx() }

    // Swipe on the previews: left = next (a new one after the last), right = previous.
    fun finishSwipe(total: Float) {
        val next = total < 0f
        val canGo = if (next) true else idx > 0
        if (abs(total) >= swipeThreshold && !busy && canGo) {
            if (!swipeTipDone) {
                swipeTipDone = true
                Store.setSwipeTipDone(context, true)
            }
            if (next) {
                if (idx < history.size - 1) goTo(idx + 1) else generateNew()
            } else {
                goTo(idx - 1)
            }
            scope.launch {
                swipeX.snapTo(if (next) 160f else -160f)
                swipeX.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy))
            }
        } else {
            scope.launch { swipeX.animateTo(0f, spring()) }
        }
    }
    val onSwipeEnd = rememberUpdatedState<(Float) -> Unit> { finishSwipe(it) }
    val ratio = screenW.toFloat() / screenH

    if (showColorDialog) {
        ColorPickerDialog(
            initialHue = hue,
            initialSat = sat,
            onApply = { h, s ->
                hue = h
                sat = s
                val others = customColors.filterNot { abs(it.first - h) < 1f && abs(it.second - s) < 0.01f }
                saveColors((others + (h to s)).takeLast(20))
                showColorDialog = false
            },
            onDismiss = { showColorDialog = false }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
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

        // Previews fill all the free space; swipe left / right to browse the generated wallpapers.
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val byHeight = maxHeight - 36.dp
            val byWidth = (maxWidth - 36.dp) / (2f * ratio)
            val cardH = maxOf(minOf(byHeight, byWidth), 120.dp)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = { onSwipeEnd.value(total) },
                            onDragCancel = { onSwipeEnd.value(0f) },
                            onHorizontalDrag = { change, amount ->
                                change.consume()
                                total += amount
                                scope.launch { swipeX.snapTo(swipeX.value + amount * 0.6f) }
                            }
                        )
                    }
                    .offset { IntOffset(swipeX.value.roundToInt(), 0) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PreviewCard(
                    label = stringResource(R.string.light),
                    bitmap = light,
                    ratio = ratio,
                    height = cardH
                )
                Spacer(Modifier.width(14.dp))
                PreviewCard(
                    label = stringResource(R.string.dark),
                    bitmap = dark,
                    ratio = ratio,
                    height = cardH
                )
            }
        }

        Text(
            text = "${idx + 1} / ${history.size}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        AnimatedVisibility(visible = !swipeTipDone) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("\u21C6", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.gen_tip_swipe),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        swipeTipDone = true
                        Store.setSwipeTipDone(context, true)
                    }) {
                        Text(stringResource(R.string.gen_tip_gotit))
                    }
                }
            }
        }

        // Actions: one compact bar of icons, right above the Colors / Style / Shapes bar.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (editId != null) {
                Button(
                    enabled = !busy && !favBusy,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val key = currentKey
                        val recipe = Recipe(hue, sat, resolvedStyle.name, seed, shownCount, kinds.joinToString(",") { it.name }, shapeSize, tune.serialize())
                        val st = style
                        val kd = kinds
                        scope.launch {
                            busy = true
                            val ok = withContext(Dispatchers.IO) {
                                try {
                                    val l = Generator.generate(screenW, screenH, recipe.hue, recipe.sat, st, recipe.seed, false, recipe.count, kd, recipe.size, Tune.parse(recipe.tune))
                                    val d = Generator.generate(screenW, screenH, recipe.hue, recipe.sat, st, recipe.seed, true, recipe.count, kd, recipe.size, Tune.parse(recipe.tune))
                                    val done = Library.add(context, l, d, recipe, editId) != null
                                    l.recycle()
                                    d.recycle()
                                    done
                                } catch (e: Throwable) {
                                    false
                                }
                            }
                            if (ok) {
                                favorites.entries.removeAll { it.value == editId }
                                favorites[key] = editId
                            }
                            busy = false
                            toast(if (ok) R.string.fav_updated else R.string.gen_save_failed)
                        }
                    }
                ) {
                    Text(stringResource(R.string.lib_save_changes))
                }
            }
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(
                        onClick = { generateNew() },
                        enabled = !busy
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_action_shuffle),
                            contentDescription = stringResource(R.string.gen_shuffle)
                        )
                    }
                    FilledIconButton(
                        enabled = !busy,
                        onClick = {
                        val h = hue
                        val s = sat
                        val st = style
                        val sd = seed
                        val cn = shownCount
                        val kd = kinds
                        val sz = shapeSize
                        val tn = tune
                        scope.launch {
                            busy = true
                            val ok = withContext(Dispatchers.IO) {
                                try {
                                    val l = Generator.generate(screenW, screenH, h, s, st, sd, false, cn, kd, sz, tn)
                                    val d = Generator.generate(screenW, screenH, h, s, st, sd, true, cn, kd, sz, tn)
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
                        Icon(
                            painterResource(R.drawable.ic_action_wallpaper),
                            contentDescription = stringResource(R.string.gen_use)
                        )
                    }
                    IconButton(
                        enabled = !busy,
                        onClick = {
                        val h = hue
                        val s = sat
                        val st = style
                        val sd = seed
                        val cn = shownCount
                        val kd = kinds
                        val sz = shapeSize
                        val tn = tune
                        scope.launch {
                            busy = true
                            val ok = withContext(Dispatchers.IO) {
                                try {
                                    val l = Generator.generate(screenW, screenH, h, s, st, sd, false, cn, kd, sz, tn)
                                    val d = Generator.generate(screenW, screenH, h, s, st, sd, true, cn, kd, sz, tn)
                                    val stamp = System.currentTimeMillis()
                                    val a = Gallery.saveBitmap(context, l, "DayNight_${stamp}_light")
                                    val b = Gallery.saveBitmap(context, d, "DayNight_${stamp}_dark")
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
                        Icon(
                            painterResource(R.drawable.ic_action_download),
                            contentDescription = stringResource(R.string.gen_save_device)
                        )
                    }
                    IconButton(
                        // Saving a favorite leaves the other buttons alone, so nothing flashes.
                        enabled = !busy,
                        onClick = heart@{
                        if (favBusy) return@heart
                        val key = currentKey
                        val recipe = Recipe(hue, sat, resolvedStyle.name, seed, shownCount, kinds.joinToString(",") { it.name }, shapeSize, tune.serialize())
                        val st = style
                        val kd = kinds
                        val existing = favorites[key]
                        favBusy = true
                        if (existing != null) {
                            favorites.remove(key)
                            scope.launch {
                                withContext(Dispatchers.IO) { Library.delete(context, existing) }
                                favBusy = false
                                toast(R.string.fav_removed)
                            }
                        } else {
                            favorites[key] = "" // turns red at once
                            scope.launch {
                                heartScale.snapTo(0.7f)
                                heartScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                            }
                            scope.launch {
                                val id = withContext(Dispatchers.IO) {
                                    try {
                                        val l = Generator.generate(screenW, screenH, recipe.hue, recipe.sat, st, recipe.seed, false, recipe.count, kd, recipe.size, Tune.parse(recipe.tune))
                                        val d = Generator.generate(screenW, screenH, recipe.hue, recipe.sat, st, recipe.seed, true, recipe.count, kd, recipe.size, Tune.parse(recipe.tune))
                                        val newId = Library.add(context, l, d, recipe)
                                        l.recycle()
                                        d.recycle()
                                        newId
                                    } catch (e: Throwable) {
                                        null
                                    }
                                }
                                if (id != null) {
                                    favorites[key] = id
                                    toast(R.string.fav_saved)
                                } else {
                                    favorites.remove(key)
                                    toast(R.string.gen_save_failed)
                                }
                                favBusy = false
                            }
                        }
                    }
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.gen_favorite),
                            tint = if (isFavorite) Color(0xFFFF1744) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(26.dp)
                                .graphicsLayer {
                                    scaleX = heartScale.value
                                    scaleY = heartScale.value
                                }
                        )
                    }
                }
            }
        }
        // room for the floating bar
        Spacer(Modifier.height(88.dp))
    }

    // Floating panel that grows out of the tapped button of the floating bar.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var lastSheet by remember { mutableIntStateOf(0) }
    if (sheet >= 0) lastSheet = sheet
    val pivot = ((lastSheet + 0.5f) / 4f).let { if (rtl) 1f - it else it }
    val tabs = listOf(
        Triple(R.drawable.ic_tab_color, R.string.tab_colors, R.string.tab_colors),
        Triple(R.drawable.ic_tab_adjust, R.string.tab_adjust, R.string.tab_adjust),
        Triple(R.drawable.ic_tab_style, R.string.gen_style, R.string.gen_style),
        Triple(R.drawable.ic_tab_shapes, R.string.tab_shapes, R.string.tab_shapes)
    )
    AnimatedVisibility(
        visible = sheet >= 0,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
        enter = fadeIn() + scaleIn(initialScale = 0.4f, transformOrigin = TransformOrigin(pivot, 1f)),
        exit = fadeOut() + scaleOut(targetScale = 0.4f, transformOrigin = TransformOrigin(pivot, 1f))
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.40f).dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(tabs[lastSheet].second),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { sheet = -1 }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.back))
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    Crossfade(targetState = lastSheet, label = "page") { page ->
                        Column {
                            when (page) {
                    0 -> {
                Text(stringResource(R.string.gen_color), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(swatches) { sw ->
                        val selected = abs(sw.hue - hue) < 1f && customColors.none { sameColor(it.first, it.second) }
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
                    items(customColors) { (h, s) ->
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(hslColor(h, s, 0.5f))
                                .then(
                                    if (sameColor(h, s)) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .combinedClickable(
                                    onClick = {
                                        hue = h
                                        sat = s
                                    },
                                    onLongClick = { saveColors(customColors - (h to s)) }
                                )
                        )
                    }
                    item {
                                                Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Brush.sweepGradient((0..6).map { hslColor(it * 60f, 1f, 0.5f) }))
                                .clickable { showColorDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                if (customColors.isNotEmpty()) {
                    Text(stringResource(R.string.gen_color_hint), style = MaterialTheme.typography.bodySmall)
                }

                Spacer(Modifier.height(4.dp))
                    }
                    1 -> {
                val tools = listOf(
                    R.drawable.ic_tab_color to R.string.gen_hue,
                    R.drawable.ic_tool_saturation to R.string.gen_saturation,
                    R.drawable.ic_tool_brightness to R.string.tool_brightness,
                    R.drawable.ic_tool_contrast to R.string.tool_contrast,
                    R.drawable.ic_tool_warmth to R.string.tool_warmth,
                    R.drawable.ic_tool_tint to R.string.tool_tint,
                    R.drawable.ic_tool_fade to R.string.tool_fade,
                    R.drawable.ic_tool_vignette to R.string.tool_vignette
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    tools.forEachIndexed { i, (icon, label) ->
                        val picked = tool == i
                        val modified = i >= 2 && tune[i - 2] != 0f
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { tool = i }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (picked) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            ) {
                                Icon(
                                    painterResource(icon),
                                    contentDescription = null,
                                    tint = if (picked) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (modified) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(label),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (picked) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                val ti = tool - 2
                val toolValue = when (tool) {
                    0 -> hue
                    1 -> sat
                    else -> tune[ti]
                }
                val toolRange = when (tool) {
                    0 -> 0f..360f
                    1 -> 0.3f..1f
                    else -> if (ti >= 4) 0f..1f else -1f..1f
                }
                val toolText = when (tool) {
                    0 -> "${hue.roundToInt()}\u00B0"
                    1 -> "${(sat * 100).roundToInt()}%"
                    else -> "${(tune[ti] * 100).roundToInt()}"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(tools[tool].second), style = MaterialTheme.typography.labelLarge)
                    Text(toolText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = toolValue,
                    onValueChange = { v ->
                        when (tool) {
                            0 -> hue = v
                            1 -> sat = v
                            else -> tune = tune.with(ti, v)
                        }
                    },
                    valueRange = toolRange,
                    colors = SliderDefaults.colors(thumbColor = seedColor, activeTrackColor = seedColor)
                )
                if (!tune.isNeutral) {
                    TextButton(onClick = { tune = Tune.NONE }) {
                        Text(stringResource(R.string.adjust_reset))
                    }
                }
                    }
                    2 -> {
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
                                val target = option ?: Generator.resolveStyle(null, seed)
                                count = savedCount(context, target)
                                kinds = savedKinds(context, target)
                            },
                            label = { Text(stringResource(styleLabel(option))) }
                        )
                    }
                }

                    }
                    else -> {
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
                    onValueChange = {
                        val v = it.roundToInt()
                        count = v
                        Store.saveStyleCount(context, resolvedStyle.name, v)
                    },
                    valueRange = countSpec.min.toFloat()..countSpec.max.toFloat()
                )

                if (Generator.usesSize(resolvedStyle)) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.gen_size), style = MaterialTheme.typography.labelLarge)
                        Text("${(shapeSize * 100).roundToInt()}%", fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = shapeSize,
                        onValueChange = { shapeSize = it },
                        valueRange = 0.5f..1.5f
                    )
                }

                if (Generator.usesShapes(resolvedStyle)) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.gen_shape_types), style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = {
                            kinds = Generator.defaultKinds(resolvedStyle)
                            Store.saveStyleShapes(context, resolvedStyle.name, null)
                        }) {
                            Text(stringResource(R.string.gen_shapes_default))
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShapeKind.values().forEach { kind ->
                            ShapeTile(
                                kind = kind,
                                selected = kind in kinds,
                                onClick = {
                                    val next = if (kind in kinds) kinds - kind
                                    else (kinds + kind).sortedBy { it.ordinal }
                                    if (next.isNotEmpty()) {
                                        kinds = next
                                        Store.saveStyleShapes(context, resolvedStyle.name, next.joinToString(",") { it.name })
                                    }
                                }
                            )
                        }
                    }
                }
                    }
                            }
                        }
                    }
                }
            }
        }
    }

    // Floating navigation bar, like a photo editor toolbar.
    Surface(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .height(64.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp
    ) {
        Row(
            modifier = Modifier.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { i, (icon, label, _) ->
                val selected = sheet == i
                val bg by animateColorAsState(
                    if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    label = "tab"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(26.dp))
                        .background(bg)
                        .clickable { sheet = if (selected) -1 else i },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        painterResource(icon),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(label),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    }
}

private fun styleLabel(style: GenStyle?): Int = when (style) {
    GenStyle.MOLECULE -> R.string.style_chem_molecule
    GenStyle.ATOM -> R.string.style_chem_atom
    GenStyle.MOSQUE -> R.string.style_mosque
    GenStyle.NIGHT_MOSQUE -> R.string.style_night_mosque
    GenStyle.MIHRAB -> R.string.style_mihrab
    GenStyle.LANTERNS -> R.string.style_lanterns
    GenStyle.DUNES -> R.string.style_dunes
    GenStyle.LEAVES -> R.string.style_leaves
    GenStyle.STARS -> R.string.style_stars
    null -> R.string.style_random
    GenStyle.BLOBS -> R.string.style_blobs
    GenStyle.SHAPES -> R.string.style_shapes
    GenStyle.ORGANIC -> R.string.style_organic
    GenStyle.AURORA -> R.string.style_aurora
    GenStyle.TILES -> R.string.style_tiles
    GenStyle.CONTOUR -> R.string.style_contour
    GenStyle.PASTEL -> R.string.style_pastel
    GenStyle.EDGE -> R.string.style_edge
    GenStyle.GLASS -> R.string.style_glass
    GenStyle.FLOW -> R.string.style_flow
    GenStyle.RIPPLES -> R.string.style_ripples
}

/** Tile that shows one Material-style shape and toggles it on / off. */
@Composable
private fun ShapeTile(kind: ShapeKind, selected: Boolean, onClick: () -> Unit) {
    val fill = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(34.dp)) {
            val r = size.minDimension * 0.42f
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            paint.color = fill.toArgb()
            paint.pathEffect = Shapes.effect(kind, r)
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                nc.save()
                nc.translate(size.width / 2f, size.height / 2f)
                nc.drawPath(Shapes.path(kind, r), paint)
                nc.restore()
            }
        }
    }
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

private fun hexOf(hue: Float, sat: Float): String {
    val color = ColorUtils.HSLToColor(floatArrayOf(hue, sat, 0.5f))
    return String.format("#%06X", color and 0xFFFFFF)
}

/** Pick any color: hue slider on a rainbow bar, saturation slider or a hex code. */
@Composable
private fun ColorPickerDialog(
    initialHue: Float,
    initialSat: Float,
    onApply: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var h by remember { mutableFloatStateOf(initialHue) }
    var s by remember { mutableFloatStateOf(initialSat) }
    var hex by remember { mutableStateOf(hexOf(initialHue, initialSat)) }
    val preview = hslColor(h, s, 0.5f)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.color_custom)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(preview)
                )
                Spacer(Modifier.height(12.dp))
                // Flexible grid of round swatches: the number of columns adapts to the dialog width and the
                // circles stretch to fill it. 24 hues in 4 saturation bands.
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val gap = 8.dp
                    val cols = ((maxWidth + gap) / (30.dp + gap)).toInt().coerceAtLeast(4)
                    val swatches = listOf(1f, 0.8f, 0.6f, 0.4f).flatMap { rowSat ->
                        (0 until 24).map { it * 15f to rowSat }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        swatches.chunked(cols).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                rowItems.forEach { (cellHue, rowSat) ->
                                    val picked = abs(cellHue - h) < 1f && abs(rowSat - s) < 0.01f
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(hslColor(cellHue, rowSat, 0.5f))
                                            .then(
                                                if (picked) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                else Modifier
                                            )
                                            .clickable {
                                                h = cellHue
                                                s = rowSat
                                                hex = hexOf(cellHue, rowSat)
                                            }
                                    )
                                }
                                repeat(cols - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.gen_hue), style = MaterialTheme.typography.labelLarge)
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient((0..6).map { hslColor(it * 60f, 1f, 0.5f) }))
                    )
                    Slider(
                        value = h,
                        onValueChange = {
                            h = it
                            hex = hexOf(h, s)
                        },
                        valueRange = 0f..360f,
                        colors = SliderDefaults.colors(
                            thumbColor = preview,
                            activeTrackColor = Color.Transparent,
                            inactiveTrackColor = Color.Transparent
                        )
                    )
                }
                Text(stringResource(R.string.gen_saturation), style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = s,
                    onValueChange = {
                        s = it
                        hex = hexOf(h, s)
                    },
                    valueRange = 0.3f..1f,
                    colors = SliderDefaults.colors(thumbColor = preview, activeTrackColor = preview)
                )
                OutlinedTextField(
                    value = hex,
                    onValueChange = { text ->
                        hex = text.take(7)
                        val clean = text.removePrefix("#")
                        if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                            val argb = android.graphics.Color.parseColor("#" + clean)
                            val hsl = FloatArray(3)
                            ColorUtils.colorToHSL(argb, hsl)
                            h = hsl[0]
                            s = hsl[1].coerceIn(0.3f, 1f)
                        }
                    },
                    label = { Text(stringResource(R.string.color_hex)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(h, s) }) { Text(stringResource(R.string.color_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.color_cancel)) }
        }
    )
}
