package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.MuscleVolumeReport
import com.example.domain.VolumeZone
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphiteSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberDim
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusCoralDim
import com.example.ui.theme.StatusCyan
import com.example.ui.theme.VoltMint
import com.example.ui.theme.monoMetricStyle
import java.util.Locale

@Composable
fun DashCard(
    modifier: Modifier = Modifier,
    containerColor: Color = GraphiteSurface,
    borderColor: Color = HairlineBorder,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick) else it },
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(100.dp))
            .background(backgroundColor)
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(100.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    subtext: String? = null,
    accent: Color = InkPrimary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(GraphiteElevated)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label.uppercase(Locale.US),
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = monoMetricStyle(20f),
            color = accent,
            maxLines = 1
        )
        if (!subtext.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtext,
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ReadinessRing(
    percent: Int,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp
) {
    val animatedSweep by animateFloatAsState(
        targetValue = (percent.coerceIn(0, 100) / 100f) * 260f,
        animationSpec = tween(durationMillis = 600),
        label = "readinessSweep"
    )
    val ringColor = when {
        percent >= 80 -> EmeraldPrimary
        percent >= 60 -> StatusAmber
        else -> StatusCoral
    }
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = HairlineBorder,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(ringColor, VoltMint)),
                startAngle = 140f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text = "$percent%", style = monoMetricStyle(18f), color = InkPrimary)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
    }
}

@Composable
fun VolumeLandmarkBar(
    report: MuscleVolumeReport,
    modifier: Modifier = Modifier
) {
    val zoneColor = when (report.zone) {
        VolumeZone.MAINTENANCE -> InkSecondary
        VolumeZone.OPTIMAL -> EmeraldPrimary
        VolumeZone.HIGH -> StatusAmber
        VolumeZone.OVERREACHING -> StatusCoral
    }
    val zoneBg = when (report.zone) {
        VolumeZone.MAINTENANCE -> GraphiteElevated
        VolumeZone.OPTIMAL -> EmeraldContainer
        VolumeZone.HIGH -> StatusAmberDim
        VolumeZone.OVERREACHING -> StatusCoralDim
    }
    val maxScale = (report.mrv * 1.15).coerceAtLeast(report.totalEffectiveSets + 1.0).coerceAtLeast(10.0)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = report.muscle.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = InkPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                if (report.muscle.isVTaperKey) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(VoltMint)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${fmtOne(report.directSets)}d + ${fmtOne(report.indirectSets)}i = ${fmtOne(report.totalEffectiveSets)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
                StatusPill(text = report.zone.label, color = zoneColor, backgroundColor = zoneBg)
            }
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
        ) {
            val h = 8.dp.toPx()
            val y = (size.height - h) / 2f
            val w = size.width
            // Track
            drawRoundRect(
                color = GraphiteElevated,
                topLeft = Offset(0f, y),
                size = Size(w, h),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            // Direct sets fill
            val directW = ((report.directSets / maxScale) * w).toFloat().coerceIn(0f, w)
            if (directW > 0f) {
                drawRoundRect(
                    color = zoneColor,
                    topLeft = Offset(0f, y),
                    size = Size(directW, h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
            // Indirect sets fill stacked after direct
            val indirectW = ((report.indirectSets / maxScale) * w).toFloat().coerceIn(0f, w - directW)
            if (indirectW > 0f) {
                drawRoundRect(
                    color = StatusCyan.copy(alpha = 0.85f),
                    topLeft = Offset(directW, y),
                    size = Size(indirectW, h),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
            // MEV / MAV / MRV tick marks
            val mevX = ((report.mev / maxScale) * w).toFloat().coerceIn(0f, w)
            val mavX = ((report.mav / maxScale) * w).toFloat().coerceIn(0f, w)
            val mrvX = ((report.mrv / maxScale) * w).toFloat().coerceIn(0f, w)
            drawLine(InkSecondary, Offset(mevX, 0f), Offset(mevX, size.height), strokeWidth = 1.5.dp.toPx())
            drawLine(VoltMint, Offset(mavX, 0f), Offset(mavX, size.height), strokeWidth = 1.5.dp.toPx())
            drawLine(StatusCoral, Offset(mrvX, 0f), Offset(mrvX, size.height), strokeWidth = 1.5.dp.toPx())
        }
        Spacer(Modifier.height(2.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("MEV ${fmtOne(report.mev)}", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text("MAV ${fmtOne(report.mav)}", style = MaterialTheme.typography.labelSmall, color = VoltMint.copy(alpha = 0.8f))
            Text("MRV ${fmtOne(report.mrv)}", style = MaterialTheme.typography.labelSmall, color = StatusCoral.copy(alpha = 0.8f))
        }
    }
}

@Composable
fun LineTrendChart(
    points: List<Pair<String, Double>>,
    lineColor: Color = EmeraldPrimary,
    valueFormatter: (Double) -> String = { String.format(Locale.US, "%.1f", it) },
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
    targetReferenceLine: Double? = null
) {
    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(12.dp))
                .background(GraphiteElevated),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Log at least 2 data points to render trend curve",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted
            )
        }
        return
    }
    val allVals = points.map { it.second } + listOfNotNull(targetReferenceLine)
    val rawMin = allVals.minOrNull() ?: 0.0
    val rawMax = allVals.maxOrNull() ?: 1.0
    val pad = ((rawMax - rawMin) * 0.18).coerceAtLeast(0.5)
    val minV = rawMin - pad
    val maxV = rawMax + pad
    val span = (maxV - minV).coerceAtLeast(0.1)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(valueFormatter(rawMax), style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            Text(valueFormatter(points.last().second) + " latest", style = MaterialTheme.typography.labelSmall, color = lineColor)
        }
        Spacer(Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val w = size.width
            val h = size.height
            val stepX = w / (points.size - 1).coerceAtLeast(1)

            // Grid lines
            for (i in 0..3) {
                val gy = (h / 3f) * i
                drawLine(HairlineBorder, Offset(0f, gy), Offset(w, gy), strokeWidth = 1.dp.toPx())
            }

            // Target line if provided
            if (targetReferenceLine != null) {
                val ty = (h - ((targetReferenceLine - minV) / span) * h).toFloat().coerceIn(0f, h)
                drawLine(
                    color = StatusAmber.copy(alpha = 0.7f),
                    start = Offset(0f, ty),
                    end = Offset(w, ty),
                    strokeWidth = 1.5.dp.toPx()
                )
            }

            val linePath = Path()
            val fillPath = Path()
            val coords = points.mapIndexed { idx, (_, v) ->
                val x = idx * stepX
                val y = (h - ((v - minV) / span) * h).toFloat().coerceIn(0f, h)
                Offset(x, y)
            }

            coords.forEachIndexed { idx, pt ->
                if (idx == 0) {
                    linePath.moveTo(pt.x, pt.y)
                    fillPath.moveTo(pt.x, h)
                    fillPath.lineTo(pt.x, pt.y)
                } else {
                    linePath.lineTo(pt.x, pt.y)
                    fillPath.lineTo(pt.x, pt.y)
                }
            }
            fillPath.lineTo(coords.last().x, h)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                    startY = 0f,
                    endY = h
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
            coords.forEach { pt ->
                drawCircle(color = GraphiteSurface, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(color = lineColor, radius = 3.dp.toPx(), center = pt)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(points.first().first, style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text(valueFormatter(rawMin) + " min", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text(points.last().first, style = MaterialTheme.typography.labelSmall, color = InkMuted)
        }
    }
}

@Composable
fun BarTrendChart(
    bars: List<Pair<String, Double>>,
    barColor: Color = EmeraldPrimary,
    modifier: Modifier = Modifier,
    height: Dp = 136.dp
) {
    val maxVal = (bars.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            if (bars.isEmpty()) return@Canvas
            val count = bars.size
            val slotW = size.width / count
            val barW = (slotW * 0.58f).coerceAtMost(36.dp.toPx())
            val h = size.height

            drawLine(HairlineBorder, Offset(0f, h), Offset(size.width, h), strokeWidth = 1.dp.toPx())
            bars.forEachIndexed { idx, (_, value) ->
                val ratio = (value / maxVal).toFloat().coerceIn(0f, 1f)
                val barH = (ratio * (h - 8.dp.toPx())).coerceAtLeast(if (value > 0) 6.dp.toPx() else 2.dp.toPx())
                val x = idx * slotW + (slotW - barW) / 2f
                val y = h - barH
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (idx == count - 1) listOf(VoltMint, barColor) else listOf(barColor.copy(alpha = 0.7f), barColor.copy(alpha = 0.3f))
                    ),
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            bars.forEach { (label, _) ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted, maxLines = 1)
            }
        }
    }
}

@Composable
fun VTaperSilhouetteCanvas(
    currentRatio: Double?,
    targetRatio: Double,
    modifier: Modifier = Modifier
) {
    val normCurrent = ((currentRatio ?: 1.45) - 1.25).coerceIn(0.0, 0.55) / 0.55
    val normTarget = (targetRatio - 1.25).coerceIn(0.0, 0.55) / 0.55
    Canvas(modifier = modifier.size(width = 112.dp, height = 104.dp)) {
        val cx = size.width / 2f
        val topY = 12.dp.toPx()
        val botY = size.height - 10.dp.toPx()
        val waistHalf = 16.dp.toPx()

        // Target outline (subtle dashed-look contour)
        val tHalf = (22.dp.toPx() + (normTarget * 32.dp.toPx())).toFloat()
        val targetPath = Path().apply {
            moveTo(cx - tHalf, topY)
            lineTo(cx + tHalf, topY)
            lineTo(cx + waistHalf, botY)
            lineTo(cx - waistHalf, botY)
            close()
        }
        drawPath(
            path = targetPath,
            color = StatusAmber.copy(alpha = 0.45f),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Current V-Taper fill
        val cHalf = (22.dp.toPx() + (normCurrent * 32.dp.toPx())).toFloat()
        val currPath = Path().apply {
            moveTo(cx - cHalf, topY)
            lineTo(cx + cHalf, topY)
            lineTo(cx + waistHalf, botY)
            lineTo(cx - waistHalf, botY)
            close()
        }
        drawPath(
            path = currPath,
            brush = Brush.verticalGradient(
                listOf(EmeraldPrimary.copy(alpha = 0.38f), EmeraldPrimary.copy(alpha = 0.08f))
            )
        )
        drawPath(
            path = currPath,
            color = VoltMint,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
        // Shoulder measurement guide
        drawLine(VoltMint, Offset(cx - cHalf, topY), Offset(cx + cHalf, topY), strokeWidth = 2.5.dp.toPx())
        // Waist guide
        drawLine(StatusCyan, Offset(cx - waistHalf, botY), Offset(cx + waistHalf, botY), strokeWidth = 2.5.dp.toPx())
    }
}

@Composable
fun CompactStepperRow(
    label: String,
    valueText: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(GraphiteElevated)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onDecrement) {
            Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", tint = InkSecondary, modifier = Modifier.size(18.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text(valueText, style = monoMetricStyle(15f), color = InkPrimary)
        }
        IconButton(onClick = onIncrement) {
            Icon(Icons.Rounded.Add, contentDescription = "Increase $label", tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun ProjectionBandChart(
    points: List<com.example.domain.ForecastPoint>,
    medianColor: Color = VoltMint,
    bandColor: Color = StatusCyan,
    valueFormatter: (Double) -> String = { String.format(Locale.US, "%.1f", it) },
    modifier: Modifier = Modifier,
    height: Dp = 176.dp
) {
    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(12.dp))
                .background(GraphiteElevated),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Log at least 2 sessions to compute uncertainty envelope",
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted
            )
        }
        return
    }
    val rawMin = points.minOf { it.p15 }
    val rawMax = points.maxOf { it.p85 }
    val pad = ((rawMax - rawMin) * 0.14).coerceAtLeast(1.0)
    val minV = rawMin - pad
    val maxV = rawMax + pad
    val span = (maxV - minV).coerceAtLeast(0.1)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("P85 ${valueFormatter(points.last().p85)}", style = MaterialTheme.typography.labelSmall, color = bandColor)
            Text("P50 ${valueFormatter(points.last().p50)}", style = MaterialTheme.typography.labelSmall, color = medianColor)
            Text("P15 ${valueFormatter(points.last().p15)}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val w = size.width
            val h = size.height
            val stepX = w / (points.size - 1).coerceAtLeast(1)

            for (i in 0..3) {
                val gy = (h / 3f) * i
                drawLine(HairlineBorder, Offset(0f, gy), Offset(w, gy), strokeWidth = 1.dp.toPx())
            }

            fun yFor(v: Double): Float = (h - ((v - minV) / span) * h).toFloat().coerceIn(0f, h)

            val upperPts = points.mapIndexed { idx, p -> Offset(idx * stepX, yFor(p.p85)) }
            val medianPts = points.mapIndexed { idx, p -> Offset(idx * stepX, yFor(p.p50)) }
            val lowerPts = points.mapIndexed { idx, p -> Offset(idx * stepX, yFor(p.p15)) }

            val bandPath = Path().apply {
                moveTo(upperPts.first().x, upperPts.first().y)
                upperPts.drop(1).forEach { lineTo(it.x, it.y) }
                lowerPts.reversed().forEach { lineTo(it.x, it.y) }
                close()
            }
            drawPath(
                path = bandPath,
                brush = Brush.verticalGradient(
                    listOf(bandColor.copy(alpha = 0.28f), bandColor.copy(alpha = 0.08f))
                )
            )

            val upperPath = Path().apply {
                moveTo(upperPts.first().x, upperPts.first().y)
                upperPts.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val lowerPath = Path().apply {
                moveTo(lowerPts.first().x, lowerPts.first().y)
                lowerPts.drop(1).forEach { lineTo(it.x, it.y) }
            }
            val medianPath = Path().apply {
                moveTo(medianPts.first().x, medianPts.first().y)
                medianPts.drop(1).forEach { lineTo(it.x, it.y) }
            }

            drawPath(upperPath, color = bandColor.copy(alpha = 0.65f), style = Stroke(width = 1.5.dp.toPx()))
            drawPath(lowerPath, color = InkSecondary.copy(alpha = 0.55f), style = Stroke(width = 1.5.dp.toPx()))
            drawPath(medianPath, color = medianColor, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))

            medianPts.forEach { pt ->
                drawCircle(color = GraphiteSurface, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(color = medianColor, radius = 2.8.dp.toPx(), center = pt)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            points.forEach { p ->
                Text(p.label, style = MaterialTheme.typography.labelSmall, color = InkMuted, maxLines = 1)
            }
        }
    }
}

fun fmtOne(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)
