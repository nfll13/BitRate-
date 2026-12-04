@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package app.s0me1.bitrate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun TestScreen(vm: MainViewModel, onOpenSettings: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val s by vm.settings.collectAsState()
    val vols by vm.volumes.collectAsState()
    val strings = LocalStrings.current
    val ctx = LocalContext.current
    val currentVol = vm.currentVolume(vols, s.volumePath)
    val volLabel = currentVol.label(strings)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HeroCard(vm, ui, s.unit, volLabel, strings)

        Button(
            onClick = { if (ui.running) vm.stop() else vm.start() },
            enabled = !ui.stopping,
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = RoundedCornerShape(32.dp),
            colors = if (ui.running) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
        ) {
            Icon(if (ui.running) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                if (ui.running) strings.stopTest else strings.startTest,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        SectionCard(strings.testTypes) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                displayOrder.forEach { t ->
                    val sel = t in ui.selected
                    FilterChip(
                        selected = sel,
                        onClick = { vm.toggleTest(t) },
                        enabled = !ui.running,
                        label = { Text(strings.testShort(t)) },
                        leadingIcon = if (sel) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                        } else null,
                    )
                }
            }

            FieldLabel(strings.presetsLabel)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BenchPreset.entries.forEach { preset ->
                    val isSelected = s.seqSizeMb == preset.seqMb &&
                        s.randFileMb == preset.randMb &&
                        s.randSeconds == preset.randSec &&
                        s.sustainedSeconds == preset.sustainedSec &&
                        s.threads == preset.threads &&
                        s.ramCache == preset.ramCache
                    FilterChip(
                        selected = isSelected,
                        onClick = { vm.applyPreset(preset) },
                        enabled = !ui.running,
                        label = { Text(strings.presetLabel(preset)) },
                    )
                }
                FilterChip(
                    selected = s.ramCache,
                    onClick = { vm.updateSettings { it.copy(ramCache = !it.ramCache) } },
                    enabled = !ui.running,
                    label = { Text(if (s.ramCache) strings.ramCacheOnShort else strings.ramCacheOffShort) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
                    },
                )
            }

            val cacheMode = if (s.ramCache) strings.ramCacheOnShort else strings.ramCacheOffShort
            Text(
                "$volLabel • seq ${fmtMb(s.seqSizeMb)} • 4K ${fmtMb(s.randFileMb)}, ${s.randSeconds}${strings.secShort} • " +
                    "stress ${s.sustainedSeconds}${strings.secShort} • ${s.threads} ${strings.threadWord} • $cacheMode",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpenSettings, enabled = !ui.running) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.changeInSettings)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ResultCard(TestType.SEQ_READ, ui.results[TestType.SEQ_READ], ui.running && ui.currentTest == TestType.SEQ_READ, s.unit, strings, Modifier.weight(1f))
            ResultCard(TestType.SEQ_WRITE, ui.results[TestType.SEQ_WRITE], ui.running && ui.currentTest == TestType.SEQ_WRITE, s.unit, strings, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ResultCard(TestType.RAND_READ, ui.results[TestType.RAND_READ], ui.running && ui.currentTest == TestType.RAND_READ, s.unit, strings, Modifier.weight(1f))
            ResultCard(TestType.RAND_WRITE, ui.results[TestType.RAND_WRITE], ui.running && ui.currentTest == TestType.RAND_WRITE, s.unit, strings, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ResultCard(TestType.SUSTAINED_WRITE, ui.results[TestType.SUSTAINED_WRITE], ui.running && ui.currentTest == TestType.SUSTAINED_WRITE, s.unit, strings, Modifier.weight(1f))
            ResultCard(TestType.RAM_TEST, ui.results[TestType.RAM_TEST], ui.running && ui.currentTest == TestType.RAM_TEST, s.unit, strings, Modifier.weight(1f))
        }

        if (!ui.running && ui.results.isNotEmpty()) {
            val lastVolName = ui.lastVolumeLabel.ifEmpty { Vol(ui.lastVolumeKind, currentVol.dir).label(strings) }
            val shareBody = buildShareText(vm.deviceName, lastVolName, ui.results, s.unit, strings)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FilledTonalButton(
                    onClick = { shareText(ctx, shareBody, strings.shareResult) },
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.shareResult)
                }
                OutlinedButton(
                    onClick = {
                        copyText(ctx, shareBody)
                        vm.showMessage(strings.copiedToast)
                    },
                    modifier = Modifier.height(52.dp),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.copyResult)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun HeroCard(
    vm: MainViewModel,
    ui: UiState,
    unit: SpeedUnit,
    volLabel: String,
    strings: AppStrings,
) {
    val live by vm.live.collectAsState()
    val fg = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        shape = RoundedCornerShape(36.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = fg,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ui.running) {
                val test = ui.currentTest
                Text(
                    test?.let { strings.testTitle(it) } ?: strings.starting,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val (v, u) = speedParts(live.liveBytesPerSec, unit)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        v,
                        style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        u,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
                if (test?.isRandom == true) {
                    Text("${fmtIops(live.liveIops)} IOPS", style = MaterialTheme.typography.titleMedium)
                }
                if (live.chart.size >= 2) {
                    SpeedChart(live.chart, fg, Modifier.fillMaxWidth().height(96.dp))
                }
                if (live.phase == Phase.PREPARING || live.phase == Phase.SYNCING) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = fg,
                        trackColor = fg.copy(alpha = 0.2f),
                        strokeCap = StrokeCap.Round,
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { live.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        color = fg,
                        trackColor = fg.copy(alpha = 0.2f),
                        strokeCap = StrokeCap.Round,
                    )
                }
                Text(
                    when (live.phase) {
                        Phase.PREPARING -> strings.preparingFile
                        Phase.SYNCING -> strings.syncingData
                        else -> strings.measuringPct((live.progress * 100).toInt())
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(fg.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(32.dp))
                    }
                    if (ui.results.isNotEmpty()) {
                        estimateStorageTier(ui.results)?.let { tier ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = fg.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    "${strings.estClassLabel}: $tier",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    if (ui.results.isEmpty()) strings.readyToTest else strings.testDone,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (ui.results.isEmpty()) {
                        strings.readyDesc(volLabel)
                    } else {
                        strings.doneDesc
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ResultCard(
    test: TestType,
    stat: Stat?,
    active: Boolean,
    unit: SpeedUnit,
    strings: AppStrings,
    modifier: Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.tertiaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                strings.testTitle(test),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (stat == null) {
                Text(
                    if (active) "…" else "—",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (active) strings.testingStatus else strings.notTestedStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val (v, u) = speedParts(stat.bytesPerSec, unit)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(v, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        u,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Text(
                    when {
                        test.isRandom -> "${fmtIops(stat.iops)} IOPS\n${strings.latencyLabel(fmtLatency(stat.latencyUs))}"
                        test == TestType.SUSTAINED_WRITE -> "${strings.peakLabel(speedInline(stat.peakBytesPerSec, unit))}\n${strings.stabilityLabel(speedInline(stat.minBytesPerSec, unit))}"
                        test == TestType.RAM_TEST -> "${strings.ramBufferInfo}\n${strings.peakLabel(speedInline(stat.peakBytesPerSec, unit))}"
                        else -> "${strings.blockRandomInfo}\n${strings.peakLabel(speedInline(stat.peakBytesPerSec, unit))}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        rate(test, stat, strings),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SpeedChart(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val max = (values.maxOrNull() ?: 1f).coerceAtLeast(1f) * 1.1f
        val stepX = size.width / (values.size - 1)
        val line = Path()
        val fill = Path()
        fill.moveTo(0f, size.height)

        var prevX = 0f
        var prevY = size.height - (values[0] / max) * size.height
        line.moveTo(prevX, prevY)
        fill.lineTo(prevX, prevY)

        for (i in 1 until values.size) {
            val x = i * stepX
            val y = size.height - (values[i] / max) * size.height
            val midX = (prevX + x) * 0.5f
            line.cubicTo(midX, prevY, midX, y, x, y)
            fill.cubicTo(midX, prevY, midX, y, x, y)
            prevX = x
            prevY = y
        }

        fill.lineTo((values.size - 1) * stepX, size.height)
        fill.close()
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)),
        )
        drawPath(
            path = line,
            color = color,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}
