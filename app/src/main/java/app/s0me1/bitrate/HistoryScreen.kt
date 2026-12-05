@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.s0me1.bitrate

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val list by vm.history.collectAsState()
    val s by vm.settings.collectAsState()
    val strings = LocalStrings.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var confirmAll by remember { mutableStateOf(false) }
    var backupMenuOpen by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var showCompareDialog by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val data = vm.exportHistoryJson()
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(data.toByteArray(Charsets.UTF_8))
                    }
                    vm.showMessage(strings.exportSuccessToast)
                } catch (e: Throwable) {
                    vm.showMessage(e.message ?: strings.msgTestError)
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val data = vm.exportHistoryCsv()
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(data.toByteArray(Charsets.UTF_8))
                    }
                    vm.showMessage(strings.exportSuccessToast)
                } catch (e: Throwable) {
                    vm.showMessage(e.message ?: strings.msgTestError)
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }
                    if (!raw.isNullOrBlank()) {
                        val imported = vm.importHistoryJson(raw)
                        vm.showMessage(
                            if (imported > 0) strings.importSuccessToast(imported) else strings.importEmptyToast
                        )
                    }
                } catch (e: Throwable) {
                    vm.showMessage(e.message ?: strings.msgTestError)
                }
            }
        }
    }

    if (list.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Rounded.History,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.outline,
            )
            Text(
                strings.noHistoryTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 12.dp),
            )
            Text(
                strings.noHistoryDesc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                Icon(Icons.Rounded.FileUpload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.importJsonBtn)
            }
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(strings.resultsCount(list.size), style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (list.size >= 2) {
                                IconButton(onClick = {
                                    compareMode = !compareMode
                                    selectedIds = emptyList()
                                }) {
                                    Icon(
                                        Icons.Rounded.CompareArrows,
                                        contentDescription = strings.compareBtn,
                                        tint = if (compareMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Box {
                                IconButton(onClick = { backupMenuOpen = true }) {
                                    Icon(Icons.Rounded.FileDownload, contentDescription = strings.exportJsonBtn)
                                }
                                DropdownMenu(
                                    expanded = backupMenuOpen,
                                    onDismissRequest = { backupMenuOpen = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(strings.exportJsonBtn) },
                                        leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                                        onClick = {
                                            backupMenuOpen = false
                                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            exportJsonLauncher.launch("MaterialDisk_Backup_$stamp.json")
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.exportCsvBtn) },
                                        leadingIcon = { Icon(Icons.Rounded.FileDownload, contentDescription = null) },
                                        onClick = {
                                            backupMenuOpen = false
                                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            exportCsvLauncher.launch("MaterialDisk_Results_$stamp.csv")
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(strings.importJsonBtn) },
                                        leadingIcon = { Icon(Icons.Rounded.FileUpload, contentDescription = null) },
                                        onClick = {
                                            backupMenuOpen = false
                                            importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                    )
                                }
                            }
                            TextButton(onClick = { confirmAll = true }) { Text(strings.clearAll) }
                        }
                    }

                    if (compareMode) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    strings.compareSelectHint(selectedIds.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (selectedIds.size == 2) {
                                        FilledTonalButton(onClick = { showCompareDialog = true }) {
                                            Text(strings.compareBtn)
                                        }
                                    }
                                    TextButton(onClick = {
                                        compareMode = false
                                        selectedIds = emptyList()
                                    }) { Text(strings.cancel) }
                                }
                            }
                        }
                    }
                }
            }

            items(list, key = { it.id }) { r ->
                val selIndex = selectedIds.indexOf(r.id)
                val isSelected = selIndex >= 0
                Card(
                    shape = RoundedCornerShape(28.dp),
                    border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (compareMode) {
                                Modifier.clickable {
                                    selectedIds = when {
                                        r.id in selectedIds -> selectedIds - r.id
                                        selectedIds.size < 2 -> selectedIds + r.id
                                        else -> listOf(selectedIds[1], r.id)
                                    }
                                    if (selectedIds.size == 2) {
                                        showCompareDialog = true
                                    }
                                }
                            } else Modifier
                        ),
                ) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (isSelected) {
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primary,
                                        ) {
                                            Text(
                                                "#${selIndex + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        fmtDate(r.timestamp, strings.langTag),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                val tier = estimateStorageTier(r.stats)
                                val sub = buildString {
                                    append("${r.device} • ${r.volume}")
                                    if (tier != null) append(" • $tier")
                                }
                                Text(
                                    sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!compareMode) {
                                IconButton(onClick = {
                                    copyText(ctx, buildShareText(r.device, r.volume, r.stats, s.unit, strings))
                                    vm.showMessage(strings.copiedToast)
                                }) { Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copyResult) }
                                IconButton(onClick = {
                                    shareText(ctx, buildShareText(r.device, r.volume, r.stats, s.unit, strings), strings.shareResult)
                                }) { Icon(Icons.Rounded.Share, contentDescription = strings.share) }
                                IconButton(onClick = { vm.deleteHistory(r.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = strings.delete)
                                }
                            }
                        }
                        Column(
                            Modifier.padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            displayOrder.forEach { t ->
                                val st = r.stats[t] ?: return@forEach
                                val (v, u) = speedParts(st.bytesPerSec, s.unit)
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(strings.testTitle(t), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        if (t.isRandom) "$v $u • ${fmtIops(st.iops)} IOPS" else "$v $u",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                        val cacheText = if (r.ramCache) strings.ramCacheOnShort else strings.ramCacheOffShort
                        Text(
                            "Seq ${fmtMb(r.seqSizeMb)} • 4K ${fmtMb(r.randFileMb)}, ${r.randSeconds} ${strings.secShort} • " +
                                "${r.threads} ${strings.threadWord} • $cacheText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
    }

    if (showCompareDialog && selectedIds.size == 2) {
        val first = list.firstOrNull { it.id == selectedIds[0] }
        val second = list.firstOrNull { it.id == selectedIds[1] }
        if (first != null && second != null) {
            CompareDialog(
                a = first,
                b = second,
                unit = s.unit,
                strings = strings,
                onDismiss = { showCompareDialog = false },
            )
        }
    }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text(strings.clearDialogTitle) },
            text = { Text(strings.clearDialogBody) },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearHistory()
                    confirmAll = false
                }) { Text(strings.delete) }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text(strings.cancel) } },
        )
    }
}

@Composable
private fun CompareDialog(
    a: TestResult,
    b: TestResult,
    unit: SpeedUnit,
    strings: AppStrings,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.compareTitle, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(strings.baselineLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text(fmtDate(a.timestamp, strings.langTag), style = MaterialTheme.typography.bodySmall)
                        Text(a.volume, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(strings.targetLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold)
                        Text(fmtDate(b.timestamp, strings.langTag), style = MaterialTheme.typography.bodySmall)
                        Text(b.volume, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                HorizontalDivider()

                displayOrder.forEach { t ->
                    val sa = a.stats[t]
                    val sb = b.stats[t]
                    if (sa != null || sb != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(strings.testTitle(t), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                if (sa != null && sb != null && sa.bytesPerSec > 0.0) {
                                    val pct = ((sb.bytesPerSec - sa.bytesPerSec) / sa.bytesPerSec) * 100.0
                                    val sign = if (pct >= 0) "+" else ""
                                    val badgeColor = if (pct >= 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                                    val badgeTextColor = if (pct >= 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                    Surface(shape = RoundedCornerShape(50), color = badgeColor) {
                                        Text(
                                            String.format(Locale.US, "%s%.1f%%", sign, pct),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeTextColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    sa?.let {
                                        if (t.isRandom) "${speedInline(it.bytesPerSec, unit)} (${fmtIops(it.iops)} IOPS)"
                                        else speedInline(it.bytesPerSec, unit)
                                    } ?: "—",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    sb?.let {
                                        if (t.isRandom) "${speedInline(it.bytesPerSec, unit)} (${fmtIops(it.iops)} IOPS)"
                                        else speedInline(it.bytesPerSec, unit)
                                    } ?: "—",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.closeBtn) }
        },
    )
}
