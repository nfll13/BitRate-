@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.s0me1.bitrate

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun StorageScreen(vm: MainViewModel) {
    val strings = LocalStrings.current
    val ctx = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val items = remember(refreshTick) { vm.volumes().map { it to spaceOf(it.dir) } }
    val mem = remember(refreshTick) { memoryInfo(ctx) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FilledTonalButton(
            onClick = { refreshTick++ },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(strings.refresh)
        }

        items.forEach { (vol, sp) ->
            SectionCard(vol.label(strings), Icons.Rounded.Storage) {
                ProgressBarRow(sp.usedFraction)
                InfoLine(strings.total, fmtBytes(sp.total))
                InfoLine(strings.used, "${fmtBytes(sp.used)} (${(sp.usedFraction * 100).toInt()}%)")
                InfoLine(strings.available, fmtBytes(sp.free))
                Text(
                    vol.dir.absolutePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // RAM & Swap / ZRAM section
        SectionCard(strings.memoryRamSwap, Icons.Rounded.Memory) {
            FieldLabel(strings.physicalRam)
            ProgressBarRow(mem.ramUsedFraction)
            InfoLine(strings.total, fmtBytes(mem.ramTotal))
            InfoLine(strings.used, "${fmtBytes(mem.ramUsed)} (${(mem.ramUsedFraction * 100).toInt()}%)")
            InfoLine(strings.available, fmtBytes(mem.ramAvail))
            if (mem.pageCache > 0L) {
                InfoLine(strings.pageCacheLabel, fmtBytes(mem.pageCache))
            }

            Spacer(Modifier.height(4.dp))
            FieldLabel(strings.swapZram)
            if (mem.swapTotal > 0L) {
                ProgressBarRow(mem.swapUsedFraction)
                InfoLine(strings.total, fmtBytes(mem.swapTotal))
                InfoLine(strings.used, "${fmtBytes(mem.swapUsed)} (${(mem.swapUsedFraction * 100).toInt()}%)")
                InfoLine(strings.available, fmtBytes(mem.swapFree))
            } else {
                InfoLine(strings.swapZram, strings.swapUnavailable)
            }
        }

        SectionCard(strings.deviceTitle, Icons.Rounded.PhoneAndroid) {
            InfoLine(strings.modelLabel, vm.deviceName)
            InfoLine(strings.androidLabel, "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            InfoLine(strings.archLabel, Build.SUPPORTED_ABIS.firstOrNull() ?: "-")
            InfoLine(strings.packageLabel, BuildConfig.APPLICATION_ID)
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ProgressBarRow(fraction: Float) {
    val frac = fraction.coerceIn(0.02f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .fillMaxWidth(frac)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}
