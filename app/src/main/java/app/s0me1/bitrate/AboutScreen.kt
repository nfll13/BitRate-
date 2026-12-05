@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.s0me1.bitrate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val GITHUB_URL = "https://github.com/s0meone-dev"
private const val TELEGRAM_URL = "https://t.me/AndroidManifestXML"
private const val GPL_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
private const val APACHE_URL = "https://www.apache.org/licenses/LICENSE-2.0"

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    val strings = LocalStrings.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.titleInfo, fontWeight = FontWeight.Bold) },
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
            Surface(
                shape = RoundedCornerShape(36.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(28.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(88.dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(28.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        DiskRingLogo(
                            arc = MaterialTheme.colorScheme.onPrimary,
                            track = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.3f),
                            modifier = Modifier.size(52.dp),
                        )
                    }
                    Text(
                        "MaterialDisk",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(strings.versionLabel(BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        strings.aboutSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            SectionCard(strings.devSection, Icons.Rounded.Person) {
                InfoLine(strings.devLabel, "s0meone-dev")
                InfoLine(strings.packageLabel, BuildConfig.APPLICATION_ID)
                InfoLine(strings.copyrightLabel, "© 2026 s0meone-dev")
                InfoLine(strings.platformLabel, strings.platformValue)
                InfoLine(strings.builtWithLabel, "Kotlin + Jetpack Compose")
                InfoLine(strings.designLabel, "Material Design 3 Expressive")
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { uri.openUri(GITHUB_URL) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(strings.openGithub, maxLines = 1) }
                    OutlinedButton(
                        onClick = { uri.openUri(TELEGRAM_URL) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(strings.openTelegram, maxLines = 1) }
                }
            }

            SectionCard(strings.featuresSection, Icons.Rounded.Bolt) {
                Bullets(strings.featureList)
            }

            SectionCard(strings.howItWorksSection, Icons.Rounded.Info) {
                Text(
                    strings.howItWorksIntro,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Bullets(strings.howItWorksList)
                Text(
                    strings.howItWorksTip,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard(strings.licenseSection, Icons.Rounded.Description) {
                Text(
                    strings.licenseBody1,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    strings.licenseBody2,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = { uri.openUri(GPL_URL) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(strings.readGplBtn) }
            }

            SectionCard(strings.ossSection, Icons.Rounded.Code) {
                InfoLine("Kotlin", "Apache 2.0")
                InfoLine("Kotlin Coroutines", "Apache 2.0")
                InfoLine("Jetpack Compose", "Apache 2.0")
                InfoLine("Material 3 (Compose)", "Apache 2.0")
                InfoLine("AndroidX", "Apache 2.0")
                FilledTonalButton(
                    onClick = { uri.openUri(APACHE_URL) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(strings.viewApacheBtn) }
            }

            SectionCard(strings.privacySection, Icons.Rounded.Lock) {
                Text(
                    strings.privacyBody,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Text(
                strings.madeByFooter,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun Bullets(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("•", style = MaterialTheme.typography.bodyMedium)
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Logo: lingkaran storage terisi 75%. */
@Composable
private fun DiskRingLogo(arc: Color, track: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.17f
        val d = size.minDimension - stroke
        val topLeft = Offset(stroke / 2f, stroke / 2f)
        val arcSize = Size(d, d)
        drawArc(
            color = track,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke),
        )
        drawArc(
            color = arc,
            startAngle = -90f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}
