@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.s0me1.bitrate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val list by vm.history.collectAsState()
    val s by vm.settings.collectAsState()
    val strings = LocalStrings.current
    val ctx = LocalContext.current
    var confirmAll by remember { mutableStateOf(false) }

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
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(strings.resultsCount(list.size), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = { confirmAll = true }) { Text(strings.clearAll) }
                }
            }
            items(list, key = { it.id }) { r ->
                Card(
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    fmtDate(r.timestamp, strings.langTag),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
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
                        val syncText = if (r.syncWrites) strings.syncWriteShort else strings.bufferWriteShort
                        Text(
                            "Seq ${fmtMb(r.seqSizeMb)} • 4K ${fmtMb(r.randFileMb)}, ${r.randSeconds} ${strings.secShort} • " +
                                "${r.threads} ${strings.threadWord} • $syncText",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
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
