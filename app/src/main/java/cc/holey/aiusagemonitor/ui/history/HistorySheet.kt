@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package cc.holey.aiusagemonitor.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.holey.aiusagemonitor.R
import cc.holey.aiusagemonitor.data.DisplayMode
import cc.holey.aiusagemonitor.model.Provider
import cc.holey.aiusagemonitor.ui.HistoryRange
import cc.holey.aiusagemonitor.ui.HistorySeriesUi
import cc.holey.aiusagemonitor.ui.UsageHistoryUi
import cc.holey.aiusagemonitor.ui.components.ProviderLogo

/** Bottom sheet with a chart and a list of saved readings for one provider. [state] is null while loading. */
@Composable
fun HistorySheet(
    provider: Provider,
    state: UsageHistoryUi?,
    range: HistoryRange,
    accent: Color,
    onRangeChange: (HistoryRange) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedId by rememberSaveable(provider) { mutableStateOf<String?>(null) }
    val exportLayer = rememberGraphicsLayer()
    val exporter = rememberHistoryImageExporter(exportLayer)
    val canExport = state != null && state.series.isNotEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Header(provider, state?.displayMode, accent) {
                    ExportButton(enabled = canExport) { format ->
                        val series = state?.series?.find { it.id == selectedId } ?: state?.series?.firstOrNull()
                        exporter.export(format, exportFileName(provider, series?.label, range, format))
                    }
                }
            }
            item { RangeSelector(range, onRangeChange) }
            when {
                state == null -> item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                state.series.isEmpty() -> item {
                    Text(
                        stringResource(R.string.history_empty),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    val series = state.series.find { it.id == selectedId } ?: state.series.first()
                    item {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.series.forEach { s ->
                                FilterChip(
                                    selected = s.id == series.id,
                                    onClick = { selectedId = s.id },
                                    label = { Text(s.label) },
                                )
                            }
                        }
                    }
                    item {
                        // Recorded into [exportLayer] so the export button can save exactly what is shown here.
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .drawWithContent {
                                    exportLayer.record { this@drawWithContent.drawContent() }
                                    drawLayer(exportLayer)
                                }
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ExportCaption(provider, state, series)
                            Chart(state, series, accent)
                        }
                    }
                    item {
                        Text(
                            stringResource(R.string.history_records, state.records.size),
                            modifier = Modifier.padding(horizontal = 20.dp).padding(top = 4.dp),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (state.records.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.history_no_new_records),
                                modifier = Modifier.padding(horizontal = 20.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(state.records, key = { it.epochSec }) { record ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                            Text(record.timeText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                record.values.joinToString("  ·  ") { "${it.label} ${it.displayPercent}%" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            HorizontalDivider(Modifier.padding(top = 10.dp))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun Header(provider: Provider, mode: DisplayMode?, accent: Color, action: @Composable () -> Unit) {
    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) { ProviderLogo(provider, size = 28.dp) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                stringResource(R.string.history_title, provider.displayName),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                stringResource(if (mode == DisplayMode.USED) R.string.history_subtitle_used else R.string.history_subtitle_remaining),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        action()
    }
}

@Composable
private fun ExportButton(enabled: Boolean, onExport: (HistoryImageFormat) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }, enabled = enabled) {
            Icon(Icons.Default.SaveAlt, stringResource(R.string.history_export))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            HistoryImageFormat.entries.forEach { format ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.history_export_as, format.label)) },
                    onClick = { menu = false; onExport(format) },
                )
            }
        }
    }
}

/** Title lines inside the exported image, so a saved picture says what it shows. */
@Composable
private fun ExportCaption(provider: Provider, state: UsageHistoryUi, series: HistorySeriesUi) {
    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        ProviderLogo(provider, size = 22.dp)
        Column(Modifier.padding(start = 10.dp)) {
            Text(
                "${provider.displayName} · ${series.label}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            val what = stringResource(
                R.string.history_caption,
                stringResource(if (state.displayMode == DisplayMode.USED) R.string.used else R.string.remaining),
                stringResource(rangeText(state.range).description),
            )
            val until = stringResource(R.string.history_caption_until, state.toTimeText)
            // Shrinks a little to stay on one line, and only breaks before "up to" when even the smallest size would
            // overflow (e.g. a very large system font).
            val style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
            var twoLines by remember(what, until) { mutableStateOf(false) }
            BasicText(
                text = if (twoLines) "$what\n$until" else "$what · $until",
                style = style,
                maxLines = if (twoLines) 2 else 1,
                softWrap = twoLines,
                autoSize = if (twoLines) null else TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize),
                onTextLayout = { if (!twoLines && it.hasVisualOverflow) twoLines = true },
            )
        }
    }
}

@Composable
private fun RangeSelector(range: HistoryRange, onRangeChange: (HistoryRange) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        HistoryRange.entries.forEachIndexed { index, r ->
            val text = rangeText(r)
            val description = stringResource(text.description)
            SegmentedButton(
                selected = r == range,
                onClick = { onRangeChange(r) },
                shape = SegmentedButtonDefaults.itemShape(index, HistoryRange.entries.size),
                // Six options share one row, so drop the check mark and keep the short label.
                icon = {},
                modifier = Modifier.semantics { contentDescription = description },
            ) { Text(stringResource(text.label), maxLines = 1, softWrap = false) }
        }
    }
}

/** Short segment label, spoken description, and the chart's left-axis label for each range. */
private class RangeText(val label: Int, val description: Int, val axis: Int)

private fun rangeText(r: HistoryRange) = when (r) {
    HistoryRange.HALF_HOUR -> RangeText(R.string.history_range_half_hour, R.string.history_range_half_hour_long, R.string.history_axis_half_hour)
    HistoryRange.HOUR -> RangeText(R.string.history_range_hour, R.string.history_range_hour_long, R.string.history_axis_hour)
    HistoryRange.HALF_DAY -> RangeText(R.string.history_range_half_day, R.string.history_range_half_day_long, R.string.history_axis_half_day)
    HistoryRange.DAY -> RangeText(R.string.history_range_day, R.string.history_range_day_long, R.string.history_axis_day)
    HistoryRange.WEEK -> RangeText(R.string.history_range_week, R.string.history_range_week_long, R.string.history_axis_week)
    HistoryRange.MONTH -> RangeText(R.string.history_range_month, R.string.history_range_month_long, R.string.history_axis_month)
}

@Composable
private fun Chart(state: UsageHistoryUi, series: HistorySeriesUi, accent: Color) {
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val latest = state.records.firstOrNull()?.values?.find { it.label == series.label }?.displayPercent
    val description = stringResource(R.string.history_chart_description, series.label, series.points.size, latest ?: 0)
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row {
                Column(Modifier.height(160.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    listOf("100%", "50%", "0%").forEach {
                        Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Canvas(Modifier.weight(1f).height(160.dp).semantics { contentDescription = description }) {
                    val inset = 6.dp.toPx()
                    val h = size.height - inset * 2
                    listOf(0f, 0.5f, 1f).forEach { f ->
                        val y = inset + h * (1 - f)
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    }
                    val span = (state.toEpochSec - state.fromEpochSec).coerceAtLeast(1).toFloat()
                    fun pos(t: Long, f: Float) = Offset(
                        size.width * ((t - state.fromEpochSec) / span).coerceIn(0f, 1f),
                        inset + h * (1 - f.coerceIn(0f, 1f)),
                    )
                    val points = series.points.map { pos(it.epochSec, it.fraction) }
                    if (points.size > 1) {
                        val path = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            points.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(path, accent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    points.lastOrNull()?.let { drawCircle(accent, 4.dp.toPx(), it) }
                    if (points.size == 1) drawCircle(accent, 4.dp.toPx(), points.first())
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 40.dp, top = 6.dp)) {
                Text(
                    stringResource(rangeText(state.range).axis),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.history_axis_now),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
