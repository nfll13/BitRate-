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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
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

            // 0f = layar sekunder penuh, 1f = selesai kembali ke layar utama
            val backProgress = remember { Animatable(0f) }
            var swipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

            fun navigateToOverlay(target: Screen) {
                scope.launch {
                    swipeEdge = BackEventCompat.EDGE_LEFT
                    backProgress.snapTo(1f)
                    screen = target
                    backProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
            }

            fun dismissOverlayAnimated() {
                scope.launch {
                    if (screen != Screen.MAIN) {
                        backProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        )
                        screen = Screen.MAIN
                        backProgress.snapTo(0f)
                    } else if (tab != MainTab.TEST) {
                        backProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
                        )
                        tab = MainTab.TEST
                        backProgress.snapTo(0f)
                    }
                }
            }

            val canPredictiveBack = screen != Screen.MAIN || tab != MainTab.TEST

            PredictiveBackHandler(enabled = canPredictiveBack) { progress ->
                try {
                    progress.collect { event ->
                        swipeEdge = event.swipeEdge
                        backProgress.snapTo(event.progress.coerceIn(0f, 1f))
                    }
                    // Gestur back dilepas -> lanjutkan animasi keluar lalu tutup layar
                    backProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    )
                    if (screen != Screen.MAIN) {
                        screen = Screen.MAIN
                    } else if (tab != MainTab.TEST) {
                        tab = MainTab.TEST
                    }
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
                    throw e
                }
            }

            val p = backProgress.value
            val dir = if (swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
            val bgShiftPx = with(density) { 28.dp.toPx() }
            val fgShiftPx = with(density) { 64.dp.toPx() }

            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (screen == Screen.MAIN) {
                    // Saat di tab HISTORY/STORAGE dan menggeser balik, tampilkan preview tab TEST di belakang
                    if (tab != MainTab.TEST && p > 0.001f) {
                        val bgScale = 0.94f + (p * 0.06f)
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = bgScale
                                    scaleY = bgScale
                                    translationX = -dir * (1f - p) * bgShiftPx
                                    alpha = 0.6f + (p * 0.4f)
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
                                .background(Color.Black.copy(alpha = 0.28f * (1f - p)))
                        )
                    }

                    val activeTabScale = if (tab != MainTab.TEST && p > 0.001f) 1f - (p * 0.12f) else 1f
                    val activeTabRadius = if (tab != MainTab.TEST && p > 0.001f) (p * 28f).dp else 0.dp
                    val activeTabShape = RoundedCornerShape(activeTabRadius)

                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (tab != MainTab.TEST && p > 0.001f) {
                                    scaleX = activeTabScale
                                    scaleY = activeTabScale
                                    translationX = dir * p * fgShiftPx
                                    shape = activeTabShape
                                    clip = true
                                }
                            }
                            .then(
                                if (tab != MainTab.TEST && p > 0.001f) {
                                    Modifier.shadow(16.dp, activeTabShape).clip(activeTabShape)
                                } else {
                                    Modifier
                                }
                            )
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
                    // Layar utama tetap terpasang di lapisan bawah sehingga tidak ada frame drop saat swipe back dimulai
                    val bgScale = 0.93f + (p * 0.07f)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = bgScale
                                scaleY = bgScale
                                translationX = -dir * (1f - p) * bgShiftPx
                                alpha = 0.6f + (p * 0.4f)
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
                            .background(Color.Black.copy(alpha = 0.32f * (1f - p)))
                    )

                    // Satu instance layar aktif (Settings / About) yang tidak pernah di-remount selama gestur
                    val fgScale = 1f - (p * 0.14f)
                    val cornerRadius = (p * 32f).dp
                    val cardShape = RoundedCornerShape(cornerRadius)

                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = fgScale
                                scaleY = fgScale
                                translationX = dir * p * fgShiftPx
                                alpha = (1f - (p * 0.35f)).coerceIn(0f, 1f)
                                if (p > 0.001f) {
                                    shape = cardShape
                                    clip = true
                                }
                            }
                            .then(
                                if (p > 0.001f) {
                                    Modifier.shadow(20.dp, cardShape).clip(cardShape)
                                } else {
                                    Modifier
                                }
                            )
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        when (screen) {
                            Screen.SETTINGS -> SettingsScreen(
                                vm = vm,
                                onBack = { dismissOverlayAnimated() },
                            )
                            Screen.ABOUT -> AboutScreen(
                                onBack = { dismissOverlayAnimated() },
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
