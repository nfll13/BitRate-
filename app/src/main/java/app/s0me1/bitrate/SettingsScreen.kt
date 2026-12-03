@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package app.s0me1.bitrate

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val strings = LocalStrings.current
    var confirmClear by remember { mutableStateOf(false) }
    val vols = remember { vm.volumes() }
    val currentPath = vm.currentVolume().dir.absolutePath

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.titleSettings, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard(strings.seqTestSection, Icons.Rounded.Speed) {
                FieldLabel(strings.testFileSize)
                ChipRow(listOf(128, 256, 512, 1024, 2048, 4096), s.seqSizeMb, { fmtMb(it) }, !ui.running) { v ->
                    vm.updateSettings { it.copy(seqSizeMb = v) }
                }
                Text(
                    strings.seqSizeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard(strings.randTestSection, Icons.Rounded.Memory) {
                FieldLabel(strings.testFileSize)
                ChipRow(listOf(64, 128, 256, 512, 1024, 2048), s.randFileMb, { fmtMb(it) }, !ui.running) { v ->
                    vm.updateSettings { it.copy(randFileMb = v) }
                }
                FieldLabel(strings.durationPerTest)
                ChipRow(listOf(3, 5, 10, 15), s.randSeconds, { strings.secondsUnit(it) }, !ui.running) { v ->
                    vm.updateSettings { it.copy(randSeconds = v) }
                }
                FieldLabel(strings.threadCountLabel)
                ChipRow(listOf(1, 2, 4, 8), s.threads, { "$it" }, !ui.running) { v ->
                    vm.updateSettings { it.copy(threads = v) }
                }
                SwitchRow(
                    title = strings.syncWriteTitle,
                    subtitle = strings.syncWriteSub,
                    checked = s.syncWrites,
                    enabled = !ui.running,
                ) { v -> vm.updateSettings { it.copy(syncWrites = v) } }
            }

            SectionCard(strings.testLocationSection, Icons.Rounded.Settings) {
                ChipRow(
                    options = vols,
                    selected = vols.firstOrNull { it.dir.absolutePath == currentPath } ?: vols.first(),
                    label = { it.label(strings) },
                    enabled = !ui.running,
                ) { v -> vm.updateSettings { it.copy(volumePath = v.dir.absolutePath) } }
                Text(
                    strings.locationHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard(strings.appearanceSection, Icons.Rounded.Language) {
                FieldLabel(strings.languageLabel)
                ChipRow(
                    options = AppLanguage.entries.toList(),
                    selected = s.language,
                    label = { strings.languageOptionLabel(it) },
                ) { v -> vm.updateSettings { it.copy(language = v) } }

                FieldLabel(strings.themeLabel)
                SegmentedRow(ThemeMode.entries.toList(), s.theme, { strings.themeLabel(it) }) { v ->
                    vm.updateSettings { it.copy(theme = v) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(
                        title = strings.dynamicColorTitle,
                        subtitle = strings.dynamicColorSub,
                        checked = s.dynamicColor,
                    ) { v -> vm.updateSettings { it.copy(dynamicColor = v) } }
                }
                FieldLabel(strings.speedUnitLabel)
                SegmentedRow(SpeedUnit.entries.toList(), s.unit, { strings.unitLabel(it) }) { v ->
                    vm.updateSettings { it.copy(unit = v) }
                }
                SwitchRow(
                    title = strings.keepScreenTitle,
                    subtitle = strings.keepScreenSub,
                    checked = s.keepScreenOn,
                ) { v -> vm.updateSettings { it.copy(keepScreenOn = v) } }
            }

            SectionCard(strings.dataSection, Icons.Rounded.Delete) {
                Text(
                    strings.dataHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = { confirmClear = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(strings.clearAllHistoryBtn) }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(strings.clearDialogTitle) },
            text = { Text(strings.clearDialogBody) },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearHistory()
                    confirmClear = false
                }) { Text(strings.delete) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(strings.cancel) } },
        )
    }
}
