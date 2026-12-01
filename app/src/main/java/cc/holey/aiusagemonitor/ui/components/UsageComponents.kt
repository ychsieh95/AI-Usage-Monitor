package cc.holey.aiusagemonitor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.ui.Severity
import cc.holey.aiusagemonitor.ui.WindowUi

@Composable
fun UsageMeter(
    window: WindowUi,
    displayMode: DisplayMode,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = window.label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    if (displayMode == DisplayMode.REMAINING) {
                        R.string.percent_left
                    } else {
                        R.string.percent_used
                    },
                    window.displayPercent,
                ),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
        }
        Spacer(Modifier.height(8.dp))
        MeterTrack(
            fraction = window.displayFraction,
            markerFraction = window.paceMarkerFraction,
            elapsedPercent = window.elapsedPercent,
            displayMode = displayMode,
            color = accent,
        )
        Spacer(Modifier.height(7.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = window.resetText,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (window.onPaceToRunOut) {
                Text(
                    text = stringResource(R.string.watch_usage),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                )
            } else {
                SeverityLabel(window.severity)
            }
        }
    }
}

@Composable
fun SecondaryMeter(
    window: WindowUi,
    displayMode: DisplayMode,
    accent: Color,
) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(
                text = window.label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = stringResource(
                    if (displayMode == DisplayMode.REMAINING) {
                        R.string.percent_left
                    } else {
                        R.string.percent_used
                    },
                    window.displayPercent,
                ),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
            )
        }
        MeterTrack(window.displayFraction, window.paceMarkerFraction, window.elapsedPercent, displayMode, accent)
        Text(
            text = window.resetText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MeterTrack(
    fraction: Float,
    markerFraction: Float?,
    elapsedPercent: Int?,
    displayMode: DisplayMode,
    color: Color,
) {
    var explainMarker by remember { mutableStateOf(false) }
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    val markerColor = MaterialTheme.colorScheme.surface
    val markerOutline = MaterialTheme.colorScheme.onSurface
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(12.dp),
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .padding(vertical = 3.dp),
        ) {
            drawMeter(fraction, markerFraction, color, trackColor, markerColor, markerOutline)
        }
        if (markerFraction != null) {
            val description = elapsedPercent?.let { stringResource(R.string.pace_marker_description, it) }
            val clickLabel = stringResource(R.string.pace_marker_open)
            // A 40dp touch target centred on the 10dp dot; it overflows the 12dp track vertically.
            Box(
                Modifier
                    .offset(x = maxWidth * markerFraction.coerceIn(0f, 1f) - MarkerTouchTarget / 2)
                    .requiredSize(MarkerTouchTarget)
                    .clip(CircleShape)
                    .clickable(onClickLabel = clickLabel, role = Role.Button) { explainMarker = true }
                    .semantics { if (description != null) contentDescription = description },
            )
        }
    }
    if (explainMarker) {
        PaceMarkerDialog(displayMode, elapsedPercent, onDismiss = { explainMarker = false })
    }
}

private val MarkerTouchTarget = 40.dp

private fun DrawScope.drawMeter(
    fraction: Float,
    markerFraction: Float?,
    color: Color,
    trackColor: Color,
    markerColor: Color,
    markerOutline: Color,
) {
    drawLine(
        color = trackColor,
        start = Offset(0f, center.y),
        end = Offset(size.width, center.y),
        strokeWidth = 8.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(0f, center.y),
        end = Offset(size.width * fraction.coerceIn(0f, 1f), center.y),
        strokeWidth = 8.dp.toPx(),
        cap = StrokeCap.Round,
    )
    markerFraction?.let {
        val marker = Offset(size.width * it.coerceIn(0f, 1f), center.y)
        drawCircle(markerColor, 5.dp.toPx(), marker)
        drawCircle(
            color = markerOutline,
            radius = 5.dp.toPx(),
            center = marker,
            style = Stroke(1.dp.toPx()),
        )
    }
}

/** One illustrative bar for the dot dialog: the window is half over, so the dot sits in the middle. */
@Composable
private fun PaceExample(title: String, detail: String, fraction: Float, color: Color) {
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    val markerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val markerOutline = MaterialTheme.colorScheme.onSurface
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = color)
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(12.dp)
                .padding(vertical = 3.dp)
                .clearAndSetSemantics { },
        ) {
            drawMeter(fraction, 0.5f, color, trackColor, markerColor, markerOutline)
        }
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PaceMarkerDialog(displayMode: DisplayMode, elapsedPercent: Int?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pace_marker_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(
                        if (displayMode == DisplayMode.REMAINING) {
                            R.string.pace_marker_legend_remaining
                        } else {
                            R.string.pace_marker_legend_used
                        },
                    ),
                )
                if (elapsedPercent != null) {
                    Text(
                        text = stringResource(R.string.pace_marker_elapsed, elapsedPercent),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(stringResource(R.string.pace_examples), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val remaining = displayMode == DisplayMode.REMAINING
                // Same window in both examples: half the time has passed. Fast = 70% used, slow = 25% used.
                PaceExample(
                    title = stringResource(R.string.pace_example_fast),
                    detail = if (remaining) {
                        stringResource(R.string.pace_example_fast_remaining, 30)
                    } else {
                        stringResource(R.string.pace_example_fast_used, 70)
                    },
                    fraction = if (remaining) 0.3f else 0.7f,
                    color = MaterialTheme.colorScheme.error,
                )
                PaceExample(
                    title = stringResource(R.string.pace_example_slow),
                    detail = if (remaining) {
                        stringResource(R.string.pace_example_slow_remaining, 75)
                    } else {
                        stringResource(R.string.pace_example_slow_used, 25)
                    },
                    fraction = if (remaining) 0.75f else 0.25f,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
        },
    )
}

@Composable
private fun SeverityLabel(severity: Severity) {
    val color = severityColor(severity)
    val label = when (severity) {
        Severity.NORMAL -> stringResource(R.string.on_track)
        Severity.WARNING -> stringResource(R.string.watch_usage)
        Severity.CRITICAL -> stringResource(R.string.low)
        Severity.EXHAUSTED -> stringResource(R.string.exhausted)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (severity == Severity.NORMAL) {
                Icons.Default.CheckCircle
            } else {
                Icons.Default.Warning
            },
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = color,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun severityColor(severity: Severity): Color = when (severity) {
    Severity.NORMAL -> MaterialTheme.colorScheme.primary
    Severity.WARNING -> Color(0xFF9A6200)
    Severity.CRITICAL, Severity.EXHAUSTED -> MaterialTheme.colorScheme.error
}

