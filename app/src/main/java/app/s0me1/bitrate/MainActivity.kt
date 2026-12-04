@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.s0me1.bitrate

import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appCtx = applicationContext
        Thread { cleanupOrphanTempFiles(appCtx) }.apply {
            isDaemon = true
            start()
        }
        setContent { BitRateApp() }
    }
}

enum class Screen { MAIN, SETTINGS, ABOUT }

enum class MainTab(val icon: ImageVector) {
    TEST(Icons.Rounded.Speed),
    HISTORY(Icons.Rounded.History),
    STORAGE(Icons.Rounded.Storage);

    fun label(strings: AppStrings): String = when (this) {
        TEST -> strings.tabTest
        HISTORY -> strings.tabHistory
        STORAGE -> strings.tabStorage
    }
}

@Composable
fun BitRateApp() {
    val vm: MainViewModel = viewModel()
    val settings by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val strings = remember(settings.language) { resolveStrings(settings.language) }

    val view = LocalView.current
    val keepOn = ui.running && settings.keepScreenOn
    SideEffect { view.keepScreenOn = keepOn }

    CompositionLocalProvider(LocalStrings provides strings) {
        BitRateTheme(mode = settings.theme, dynamic = settings.dynamicColor) {
            var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
            var tab by rememberSaveable { mutableStateOf(MainTab.TEST) }
            val scope = rememberCoroutineScope()
            val density = LocalDensity.current

            // Animasi buka/tutup menu biasa (slide horizontal standar)
            val enterProgress = remember { Animatable(0f) }

            // Animasi predictive back (0f = layar penuh, 1f = selesai kembali)
            // Dibaca HANYA di dalam graphicsLayer / drawBehind agar 0 recomposition saat swipe!
            val backProgress = remember { Animatable(0f) }
            var swipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
            var touchDy by remember { mutableFloatStateOf(0f) }

            fun navigateToOverlay(target: Screen) {
                scope.launch {
                    backProgress.snapTo(0f)
                    touchDy = 0f
                    enterProgress.snapTo(1f)
                    screen = target
                    enterProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing),
                    )
                }
            }

            fun dismissOverlayNormal() {
                scope.launch {
                    if (screen != Screen.MAIN) {
                        enterProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 185, easing = FastOutSlowInEasing),
                        )
                        screen = Screen.MAIN
                        enterProgress.snapTo(0f)
                        backProgress.snapTo(0f)
                    } else if (tab != MainTab.TEST) {
                        tab = MainTab.TEST
                    }
                }
            }

            val canPredictiveBack = screen != Screen.MAIN || tab != MainTab.TEST

            PredictiveBackHandler(enabled = canPredictiveBack) { progress ->
                var initialY = Float.NaN
                val screenHeightPx = view.height.coerceAtLeast(1).toFloat()
                try {
                    enterProgress.snapTo(0f)
                    progress.collect { event ->
                        if (initialY.isNaN()) {
                            initialY = event.touchY
                        }
                        swipeEdge = event.swipeEdge
                        touchDy = ((event.touchY - initialY) / screenHeightPx).coerceIn(-1f, 1f)
                        backProgress.snapTo(event.progress.coerceIn(0f, 1f))
                    }
                    // Gestur back dilepas -> lanjutkan animasi keluar lalu tutup layar
                    backProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                    )
                    if (screen != Screen.MAIN) {
                        screen = Screen.MAIN
                    } else if (tab != MainTab.TEST) {
                        tab = MainTab.TEST
                    }
                    touchDy = 0f
                    backProgress.snapTo(0f)
                } catch (e: CancellationException) {
                    // Gestur back dibatalkan -> kembalikan kartu layar dengan pegas
                    backProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.85f,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                    touchDy = 0f
                    throw e
                }
            }

            val bgShiftPx = with(density) { 24.dp.toPx() }
            val fgShiftPx = with(density) { 52.dp.toPx() }
            val vertShiftPx = with(density) { 28.dp.toPx() }
            val cardCornerPx = with(density) { 28.dp.toPx() }
            val borderStrokePx = with(density) { 1.dp.toPx() }
            val cardShape = remember { RoundedCornerShape(28.dp) }
            val cardBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (screen == Screen.MAIN) {
                    if (tab != MainTab.TEST) {
                        // Lapisan preview tab Test selalu siap di belakang tanpa mount lag saat mulai swipe
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val p = backProgress.value
                                    if (p > 0.001f) {
                                        val dir = if (swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                                        val bgScale = 0.94f + (p * 0.06f)
                                        scaleX = bgScale
                                        scaleY = bgScale
                                        translationX = -dir * (1f - p) * bgShiftPx
                                    }
                                }
                        ) {
                            MainScreen(
                                vm = vm,
                                tab = MainTab.TEST,
                                onTabChange = { tab = it },
                                onSettings = { navigateToOverlay(Screen.SETTINGS) },
                                onAbout = { navigateToOverlay(Screen.ABOUT) },
                            )
                        }

                        Box(
                            Modifier
                                .fillMaxSize()
                                .drawBehind {
                                    val p = backProgress.value
                                    if (p > 0.001f) {
                                        drawRect(Color.Black.copy(alpha = 0.34f * (1f - p)))
                                    }
                                }
                        )
                    }

                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = backProgress.value
                                if (tab != MainTab.TEST && p > 0.001f) {
                                    val dir = if (swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                                    val fgScale = 1f - (p * 0.11f)
                                    scaleX = fgScale
                                    scaleY = fgScale
                                    translationX = dir * p * fgShiftPx
                                    translationY = touchDy * p * vertShiftPx
                                    alpha = 1f
                                    shape = cardShape
                                    clip = true
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    translationX = 0f
                                    translationY = 0f
                                    alpha = 1f
                                    clip = false
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                val p = backProgress.value
                                if (tab != MainTab.TEST && p > 0.001f) {
                                    drawRoundRect(
                                        color = cardBorderColor,
                                        cornerRadius = CornerRadius(cardCornerPx, cardCornerPx),
                                        style = Stroke(width = borderStrokePx),
                                    )
                                }
                            }
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        MainScreen(
                            vm = vm,
                            tab = tab,
                            onTabChange = { tab = it },
                            onSettings = { navigateToOverlay(Screen.SETTINGS) },
                            onAbout = { navigateToOverlay(Screen.ABOUT) },
                        )
                    }
                } else {
                    // Layar utama di lapisan bawah: 0 recomposition saat gestur tarik berjalan
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = backProgress.value
                                val enter = enterProgress.value
                                if (enter > 0.001f) {
                                    translationX = -(1f - enter) * bgShiftPx
                                    scaleX = 1f
                                    scaleY = 1f
                                } else if (p > 0.001f) {
                                    val dir = if (swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                                    val bgScale = 0.94f + (p * 0.06f)
                                    scaleX = bgScale
                                    scaleY = bgScale
                                    translationX = -dir * (1f - p) * bgShiftPx
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    translationX = 0f
                                }
                            }
                    ) {
                        MainScreen(
                            vm = vm,
                            tab = tab,
                            onTabChange = { tab = it },
                            onSettings = {},
                            onAbout = {},
                        )
                    }

                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBehind {
                                val p = backProgress.value
                                val enter = enterProgress.value
                                if (enter > 0.001f) {
                                    drawRect(Color.Black.copy(alpha = 0.24f * (1f - enter)))
                                } else if (p > 0.001f) {
                                    drawRect(Color.Black.copy(alpha = 0.36f * (1f - p)))
                                }
                            }
                    )

                    // Layar menu aktif (Settings / About):
                    // - Saat dibuka: animasi slide horizontal standar (tanpa shrink/rounded card)
                    // - Saat predictive back ditarik: preview kartu rounded 100% opaque seperti Telegram
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val p = backProgress.value
                                val enter = enterProgress.value
                                if (enter > 0.001f) {
                                    translationX = enter * size.width
                                    translationY = 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                    alpha = 1f
                                    clip = false
                                } else if (p > 0.001f) {
                                    val dir = if (swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                                    val fgScale = 1f - (p * 0.11f)
                                    scaleX = fgScale
                                    scaleY = fgScale
                                    translationX = dir * p * fgShiftPx
                                    translationY = touchDy * p * vertShiftPx
                                    alpha = 1f
                                    shape = cardShape
                                    clip = true
                                } else {
                                    translationX = 0f
                                    translationY = 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                    alpha = 1f
                                    clip = false
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                val p = backProgress.value
                                val enter = enterProgress.value
                                if (enter <= 0.001f && p > 0.001f) {
                                    drawRoundRect(
                                        color = cardBorderColor,
                                        cornerRadius = CornerRadius(cardCornerPx, cardCornerPx),
                                        style = Stroke(width = borderStrokePx),
                                    )
                                }
                            }
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        when (screen) {
                            Screen.SETTINGS -> SettingsScreen(
                                vm = vm,
                                onBack = { dismissOverlayNormal() },
                            )
                            Screen.ABOUT -> AboutScreen(
                                onBack = { dismissOverlayNormal() },
                            )
                            Screen.MAIN -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MainScreen(
    vm: MainViewModel,
    tab: MainTab,
    onTabChange: (MainTab) -> Unit,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val strings = LocalStrings.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(ui.message) {
        val m = ui.message
        if (m != null) {
            vm.clearMessage()
            snackbar.showSnackbar(m)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("BitRate", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onAbout) {
                        Icon(Icons.Rounded.Info, contentDescription = strings.titleInfo)
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = strings.titleSettings)
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { t ->
                    val lbl = t.label(strings)
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { onTabChange(t) },
                        icon = { Icon(t.icon, contentDescription = lbl) },
                        label = { Text(lbl) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (tab) {
                MainTab.TEST -> TestScreen(vm = vm, onOpenSettings = onSettings)
                MainTab.HISTORY -> HistoryScreen(vm = vm)
                MainTab.STORAGE -> StorageScreen(vm = vm)
            }
        }
    }
}
