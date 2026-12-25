package com.dualwallpaper.app.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.core.content.FileProvider
import android.content.Context
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dualwallpaper.app.Gallery
import com.dualwallpaper.app.Library
import com.dualwallpaper.app.LibraryItem
import com.dualwallpaper.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(onBack: () -> Unit, onEdit: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<LibraryItem?>(null) }
    val haptics = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    // Deleted by long press, still waiting for "Undo" to time out.
    var hidden by remember { mutableStateOf(emptySet<String>()) }
    val prefs = remember { context.getSharedPreferences("tips", Context.MODE_PRIVATE) }
    var showTip by remember { mutableStateOf(!prefs.getBoolean("library_select", false)) }
    val deletedText = stringResource(R.string.fav_removed)
    val undoText = stringResource(R.string.undo)

    // Multi selection, started by a long press.
    var marked by remember { mutableStateOf(emptySet<String>()) }
    val selecting = marked.isNotEmpty()
    BackHandler(enabled = selecting) { marked = emptySet() }
    fun toggle(id: String) {
        marked = if (id in marked) marked - id else marked + id
    }

    fun deleteWithUndo(ids: Set<String>) {
        hidden = hidden + ids
        scope.launch {
            var undone = false
            try {
                undone = snackbar.showSnackbar(
                    deletedText,
                    actionLabel = undoText,
                    duration = SnackbarDuration.Short
                ) == SnackbarResult.ActionPerformed
            } finally {
                // Also runs when the screen is left before the message goes away.
                if (undone) {
                    hidden = hidden - ids
                } else {
                    ids.forEach { Library.delete(context, it) }
                    items = items.filter { it.id !in ids }
                }
            }
        }
    }
    val visible = items.filter { it.id !in hidden }

    LaunchedEffect(refresh) {
        items = withContext(Dispatchers.IO) { Library.list(context) }
        loaded = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (selecting) marked = emptySet() else onBack() }) {
                Icon(
                    imageVector = if (selecting) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(if (selecting) R.string.close else R.string.back)
                )
            }
            Text(
                text = if (selecting) stringResource(R.string.lib_selected, marked.size)
                else stringResource(R.string.library),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (selecting) {
                TextButton(onClick = { marked = visible.map { it.id }.toSet() }) {
                    Text(stringResource(R.string.lib_select_all))
                }
                IconButton(onClick = { share(context, visible.filter { it.id in marked }) }) {
                    Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.lib_share))
                }
                IconButton(onClick = {
                    val ids = marked
                    marked = emptySet()
                    deleteWithUndo(ids)
                }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.lib_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (showTip && visible.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.library_tip),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        showTip = false
                        prefs.edit().putBoolean("library_select", true).apply()
                    }) { Text(stringResource(R.string.tip_got_it)) }
                }
            }
        }

        if (loaded && visible.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.library_empty),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(32.dp)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visible, key = { it.id }) { item ->
                    LibraryCard(
                        item = item,
                        marked = item.id in marked,
                        onClick = { if (selecting) toggle(item.id) else selected = item },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            toggle(item.id)
                        }
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        SnackbarHost(snackbar)
    }

    val current = selected
    if (current != null) {
        AlertDialog(
            onDismissRequest = { selected = null },
            confirmButton = {
                TextButton(onClick = { selected = null }) {
                    Text(stringResource(R.string.close))
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            selected = null
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { Library.use(context, current) }
                                Toast.makeText(
                                    context,
                                    if (ok) R.string.gen_applied else R.string.gen_failed,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    ) { Text(stringResource(R.string.lib_use)) }
                    if (remember(current.id) { Library.recipe(context, current.id) } != null) {
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                selected = null
                                onEdit(current.id)
                            }
                        ) { Text(stringResource(R.string.lib_edit)) }
                    } else {
                        Text(
                            text = stringResource(R.string.lib_no_edit),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            selected = null
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) {
                                    val a = Gallery.saveFile(context, current.light, "DayNight_${current.id}_light")
                                    val b = Gallery.saveFile(context, current.dark, "DayNight_${current.id}_dark")
                                    a && b
                                }
                                Toast.makeText(
                                    context,
                                    if (ok) R.string.gen_saved_device else R.string.gen_save_failed,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    ) { Text(stringResource(R.string.lib_save)) }
                    TextButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            selected = null
                            scope.launch {
                                withContext(Dispatchers.IO) { Library.delete(context, current.id) }
                                refresh++
                            }
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.lib_delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryCard(item: LibraryItem, marked: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val lightThumb by produceState<Bitmap?>(null, item.id) {
        value = withContext(Dispatchers.IO) { Library.thumb(item.light, 300) }
    }
    val darkThumb by produceState<Bitmap?>(null, item.id) {
        value = withContext(Dispatchers.IO) { Library.thumb(item.dark, 300) }
    }
    Card(
        shape = RoundedCornerShape(24.dp),
        border = if (marked) BorderStroke(4.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box {
            Row(modifier = Modifier.fillMaxWidth()) {
                Thumb(lightThumb, Modifier.weight(1f))
                Thumb(darkThumb, Modifier.weight(1f))
            }
            if (marked) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun Thumb(bitmap: Bitmap?, modifier: Modifier) {
    Box(modifier = modifier.aspectRatio(0.46f)) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Sends the light and dark picture of every chosen pair to another app. */
private fun share(context: Context, chosen: List<LibraryItem>) {
    if (chosen.isEmpty()) return
    val uris = ArrayList<Uri>()
    for (item in chosen) {
        for (file in listOf(item.light, item.dark)) {
            uris.add(FileProvider.getUriForFile(context, "${context.packageName}.updates", file))
        }
    }
    val clip = ClipData.newRawUri(null, uris[0])
    for (uri in uris.drop(1)) clip.addItem(ClipData.Item(uri))
    val send = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType("image/jpeg")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = clip
    context.startActivity(Intent.createChooser(send, context.getString(R.string.lib_share)))
}
