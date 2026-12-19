package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.local.ProgressPhotoEntity
import com.example.ui.components.DashCard
import com.example.ui.components.StatusPill
import com.example.ui.components.fmtOne
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.OnEmeraldDark
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.StatusCyanDim
import com.example.ui.theme.VoltMint
import com.example.ui.theme.monoMetricStyle
import com.example.ui.viewmodel.MainUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val PHOTO_ANGLES = listOf("FRONT", "BACK", "SIDE")

@Composable
fun ProgressPhotosTab(
    state: MainUiState,
    onSavePhoto: (Uri, String, String) -> Unit,
    onUpdatePhoto: (ProgressPhotoEntity) -> Unit,
    onDeletePhoto: (ProgressPhotoEntity) -> Unit
) {
    val unit = state.prefs.weightUnit
    val dateFmt = remember { SimpleDateFormat("MMM d, yy", Locale.US) }
    var angleFilter by remember { mutableStateOf<String?>(null) }
    var pendingAngle by remember { mutableStateOf("FRONT") }
    var showImportMeta by remember { mutableStateOf<Uri?>(null) }
    var measuringPhoto by remember { mutableStateOf<ProgressPhotoEntity?>(null) }

    val filtered = remember(state.progressPhotos, angleFilter) {
        if (angleFilter == null) state.progressPhotos
        else state.progressPhotos.filter { it.angleTag == angleFilter }
    }

    var beforeId by remember(filtered) { mutableStateOf(filtered.lastOrNull()?.id) }
    var afterId by remember(filtered) { mutableStateOf(filtered.firstOrNull()?.id) }

    val beforePhoto = filtered.find { it.id == beforeId } ?: filtered.lastOrNull()
    val afterPhoto = filtered.find { it.id == afterId } ?: filtered.firstOrNull()

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) showImportMeta = uri
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DashCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        StatusPill("100% LOCAL · OFFLINE", VoltMint, EmeraldContainer)
                        Spacer(Modifier.height(6.dp))
                        Text("Before / After Comparator", style = MaterialTheme.typography.titleLarge, color = InkPrimary)
                        Text(
                            "Photos stay strictly inside your device's private app storage — zero cloud uploads, zero AI APIs, zero storage permissions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSecondary
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_progress_photo_button")
                ) {
                    Icon(Icons.Rounded.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add Local Progress Photo", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Angle filter chips
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AngleChip("All (${state.progressPhotos.size})", angleFilter == null) { angleFilter = null }
                PHOTO_ANGLES.forEach { a ->
                    AngleChip(a, angleFilter == a) { angleFilter = a }
                }
            }
        }

        // Interactive Split Slider Comparator when at least 2 photos exist
        if (beforePhoto != null && afterPhoto != null && filtered.size >= 2) {
            item {
                DashCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Compare, contentDescription = null, tint = VoltMint, modifier = Modifier.size(18.dp))
                            Text("Split Comparison Slider", style = MaterialTheme.typography.titleMedium, color = InkPrimary)
                        }
                        Text("Drag line", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    }
                    Spacer(Modifier.height(8.dp))
                    SplitBeforeAfterView(
                        beforePath = beforePhoto.filePath,
                        afterPath = afterPhoto.filePath,
                        beforeLabel = dateFmt.format(Date(beforePhoto.recordedAtMillis)),
                        afterLabel = dateFmt.format(Date(afterPhoto.recordedAtMillis))
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val bSwr = beforePhoto.visualShoulderToWaistRatio()
                        val aSwr = afterPhoto.visualShoulderToWaistRatio()
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GraphiteElevated)
                                .padding(8.dp)
                        ) {
                            Text("BEFORE", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            Text(dateFmt.format(Date(beforePhoto.recordedAtMillis)), style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                            Text(
                                bSwr?.let { "Visual S:W ${String.format(Locale.US, "%.2f", it)}" } ?: "Tap ruler to measure",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusCyan
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(GraphiteElevated)
                                .padding(8.dp)
                        ) {
                            Text("AFTER", style = MaterialTheme.typography.labelSmall, color = VoltMint)
                            Text(dateFmt.format(Date(afterPhoto.recordedAtMillis)), style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                            Text(
                                aSwr?.let { "Visual S:W ${String.format(Locale.US, "%.2f", it)}" } ?: "Tap ruler to measure",
                                style = MaterialTheme.typography.labelSmall,
                                color = VoltMint
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Pick Before:", style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.align(Alignment.CenterVertically))
                        filtered.forEach { p ->
                            AngleChip(dateFmt.format(Date(p.recordedAtMillis)), beforePhoto.id == p.id) { beforeId = p.id }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Pick After:", style = MaterialTheme.typography.labelSmall, color = InkMuted, modifier = Modifier.align(Alignment.CenterVertically))
                        filtered.forEach { p ->
                            AngleChip(dateFmt.format(Date(p.recordedAtMillis)), afterPhoto.id == p.id) { afterId = p.id }
                        }
                    }
                }
            }
        } else if (filtered.size == 1) {
            item {
                DashCard {
                    Text("Add one more photo to unlock the interactive Before/After split slider.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                }
            }
        } else {
            item {
                DashCard {
                    Text(
                        "No local progress photos saved yet. Import front, back, or side check-in photos to compare changes offline and measure shoulder-to-waist proportions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            }
        }

        // Photo Gallery List
        if (filtered.isNotEmpty()) {
            item {
                Text("SAVED CHECK-IN PHOTOS", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            }
            items(filtered, key = { it.id }) { photo ->
                val bmp by rememberLocalBitmap(photo.filePath, maxDim = 256)
                DashCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(GraphiteElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            val localBmp = bmp
                            if (localBmp != null) {
                                Image(
                                    bitmap = localBmp.asImageBitmap(),
                                    contentDescription = "Progress photo ${photo.angleTag}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(photo.angleTag.take(1), style = MaterialTheme.typography.titleMedium, color = InkMuted)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(dateFmt.format(Date(photo.recordedAtMillis)), style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                StatusPill(photo.angleTag, StatusCyan, StatusCyanDim)
                            }
                            val meta = buildList {
                                photo.bodyWeightKgSnapshot?.let { add("${fmtOne(unit.fromKg(it))} ${unit.symbol}") }
                                photo.visualShoulderToWaistRatio()?.let { add("Visual S:W ${String.format(Locale.US, "%.2f", it)}") }
                            }.joinToString(" · ")
                            Text(meta.ifBlank { "Tap ruler to mark shoulders & waist" }, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            if (photo.notes.isNotBlank()) {
                                Text(photo.notes, style = MaterialTheme.typography.labelSmall, color = InkMuted, maxLines = 1)
                            }
                        }
                        IconButton(onClick = { measuringPhoto = photo }) {
                            Icon(Icons.Rounded.Straighten, contentDescription = "Measure proportions", tint = EmeraldPrimary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { onDeletePhoto(photo) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete photo", tint = StatusCoral, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    // Import metadata dialog
    showImportMeta?.let { uri ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportMeta = null },
            containerColor = GraphiteSurface,
            title = { Text("Save Progress Photo", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Pose / angle tag", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PHOTO_ANGLES.forEach { a ->
                            AngleChip(a, pendingAngle == a) { pendingAngle = a }
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Notes (lighting, pump, week...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = { TextButton(onClick = { showImportMeta = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePhoto(uri, pendingAngle, note)
                        showImportMeta = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
                ) { Text("Save Locally") }
            }
        )
    }

    // Offline Proportion Guide Calibrator Dialog
    measuringPhoto?.let { photo ->
        ProportionGuideDialog(
            photo = photo,
            onDismiss = { measuringPhoto = null },
            onSave = { updated ->
                onUpdatePhoto(updated)
                measuringPhoto = null
            }
        )
    }
}

@Composable
private fun SplitBeforeAfterView(
    beforePath: String,
    afterPath: String,
    beforeLabel: String,
    afterLabel: String
) {
    val beforeBmp by rememberLocalBitmap(beforePath, maxDim = 900)
    val afterBmp by rememberLocalBitmap(afterPath, maxDim = 900)
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.82f)
            .clip(RoundedCornerShape(12.dp))
            .background(GraphiteElevated)
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    if (boxSize.width > 0) {
                        splitFraction = (splitFraction + dragAmount / boxSize.width).coerceIn(0.06f, 0.94f)
                    }
                }
            }
    ) {
        val after = afterBmp?.asImageBitmap()
        val before = beforeBmp?.asImageBitmap()
        Canvas(modifier = Modifier.fillMaxSize()) {
            val splitX = size.width * splitFraction
            // Right / full base: AFTER
            if (after != null) {
                drawImage(image = after, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
            }
            // Left clipped overlay: BEFORE
            if (before != null) {
                clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                    drawImage(image = before, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                }
            }
            // Split divider line
            drawLine(
                color = VoltMint,
                start = Offset(splitX, 0f),
                end = Offset(splitX, size.height),
                strokeWidth = 4f
            )
        }

        // Labels
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text("BEFORE · $beforeLabel", style = MaterialTheme.typography.labelSmall, color = InkPrimary)
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text("AFTER · $afterLabel", style = MaterialTheme.typography.labelSmall, color = VoltMint)
        }

        // Drag handle pill centered on divider
        if (boxSize.width > 0) {
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (boxSize.width * splitFraction).roundToInt() - 18.dp.roundToPx(),
                            y = boxSize.height / 2 - 18.dp.roundToPx()
                        )
                    }
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(EmeraldPrimary)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("↔", color = OnEmeraldDark, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProportionGuideDialog(
    photo: ProgressPhotoEntity,
    onDismiss: () -> Unit,
    onSave: (ProgressPhotoEntity) -> Unit
) {
    val bmp by rememberLocalBitmap(photo.filePath, maxDim = 900)
    var shoulderWidth by remember { mutableFloatStateOf((photo.shoulderSpanNormalized ?: 0.56).toFloat()) }
    var waistWidth by remember { mutableFloatStateOf((photo.waistSpanNormalized ?: 0.36).toFloat()) }
    val visualRatio = if (waistWidth > 0.01f) shoulderWidth / waistWidth else 0f

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Visual S:W Guides", color = InkPrimary)
                StatusPill(String.format(Locale.US, "%.2f", visualRatio), VoltMint, EmeraldContainer)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(GraphiteElevated)
                ) {
                    val localBmp = bmp
                    if (localBmp != null) {
                        Image(
                            bitmap = localBmp.asImageBitmap(),
                            contentDescription = "Proportion guide preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val shHalf = (size.width * shoulderWidth) / 2f
                        val shY = size.height * 0.30f
                        drawLine(VoltMint, Offset(cx - shHalf, shY), Offset(cx + shHalf, shY), strokeWidth = 5f)
                        drawCircle(VoltMint, radius = 8f, center = Offset(cx - shHalf, shY))
                        drawCircle(VoltMint, radius = 8f, center = Offset(cx + shHalf, shY))

                        val waHalf = (size.width * waistWidth) / 2f
                        val waY = size.height * 0.56f
                        drawLine(StatusCyan, Offset(cx - waHalf, waY), Offset(cx + waHalf, waY), strokeWidth = 5f)
                        drawCircle(StatusCyan, radius = 8f, center = Offset(cx - waHalf, waY))
                        drawCircle(StatusCyan, radius = 8f, center = Offset(cx + waHalf, waY))
                    }
                }
                Text(
                    "Shoulders span: ${(shoulderWidth * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = VoltMint
                )
                Slider(
                    value = shoulderWidth,
                    onValueChange = { shoulderWidth = it },
                    valueRange = 0.2f..0.95f,
                    colors = SliderDefaults.colors(thumbColor = VoltMint, activeTrackColor = EmeraldPrimary)
                )
                Text(
                    "Waist span: ${(waistWidth * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusCyan
                )
                Slider(
                    value = waistWidth,
                    onValueChange = { waistWidth = it },
                    valueRange = 0.15f..0.85f,
                    colors = SliderDefaults.colors(thumbColor = StatusCyan, activeTrackColor = StatusCyan)
                )
                Text(
                    "Computed locally from horizontal line ratio (shoulders ÷ waist). Not an AI scan or clinical measurement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        photo.copy(
                            shoulderSpanNormalized = shoulderWidth.toDouble(),
                            waistSpanNormalized = waistWidth.toDouble()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary, contentColor = OnEmeraldDark)
            ) { Text("Save Ratio") }
        }
    )
}

@Composable
private fun AngleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(100.dp))
            .background(if (selected) EmeraldContainer else GraphiteSurface)
            .border(1.dp, if (selected) EmeraldPrimary else HairlineBorder, RoundedCornerShape(100.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) VoltMint else InkSecondary)
    }
}

@Composable
private fun rememberLocalBitmap(filePath: String, maxDim: Int): androidx.compose.runtime.State<Bitmap?> {
    val state = remember(filePath, maxDim) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(filePath, maxDim) {
        state.value = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                if (!file.exists()) return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(filePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(filePath, opts)
            }.getOrNull()
        }
    }
    return state
}
