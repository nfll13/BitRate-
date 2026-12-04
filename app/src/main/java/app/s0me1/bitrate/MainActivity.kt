@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.s0me1.bitrate

import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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

            val canPredictiveBack = screen != Screen.MAIN || tab != MainTab.TEST

            var rawBackProgress by remember { mutableFloatStateOf(0f) }
            var swipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }
            var isGesturing by remember { mutableStateOf(false) }

            val smoothProgress by animateFloatAsState(
                targetValue = rawBackProgress,
                animationSpec = spring(stiffness = 650f, dampingRatio = 0.85f),
                label = "predictiveBackProgress",
            )

            PredictiveBackHandler(enabled = canPredictiveBack) { progress ->
                isGesturing = true
                try {
                    progress.collect { event ->
                        rawBackProgress = event.progress
                        swipeEdge = event.swipeEdge
                    }
                    rawBackProgress = 0f
                    isGesturing = false
                    if (screen != Screen.MAIN) {
                        screen = Screen.MAIN
                    } else if (tab != MainTab.TEST) {
                        tab = MainTab.TEST
                    }
                } catch (e: CancellationException) {
                    rawBackProgress = 0f
                    isGesturing = false
                    throw e
                }
            }

            val density = LocalDensity.current
            val activeProgress = if (isGesturing) rawBackProgress else smoothProgress

            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                if (activeProgress > 0.001f && canPredictiveBack) {
                    val targetTab = if (screen != Screen.MAIN) tab else MainTab.TEST
                    val bgScale = 0.92f + (activeProgress * 0.08f)
                    val dir = if (swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                    val bgShiftPx = with(density) { 24.dp.toPx() }

                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = bgScale
                                scaleY = bgScale
                                translationX = -dir * (1f - activeProgress) * bgShiftPx
                                alpha = 0.55f + (activeProgress * 0.45f)
                            }
                    ) {
                        MainScreen(
                            vm = vm,
                            tab = targetTab,
                            onTabChange = { tab = it },
                            onSettings = { screen = Screen.SETTINGS },
                            onAbout = { screen = Screen.ABOUT },
                        )
                    }

                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f * (1f - activeProgress)))
                    )

                    val fgScale = 1f - (activeProgress * 0.14f)
                    val maxShiftPx = with(density) { 56.dp.toPx() }
                    val cornerRadius = (activeProgress * 32f).dp
                    val cardShape = RoundedCornerShape(cornerRadius)

                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = fgScale
                                scaleY = fgScale
                                translationX = dir * activeProgress * maxShiftPx
                                shape = cardShape
                                clip = true
                            }
                            .shadow(20.dp, cardShape)
                            .clip(cardShape)
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        when (screen) {
                            Screen.SETTINGS -> SettingsScreen(vm = vm, onBack = { screen = Screen.MAIN })
                            Screen.ABOUT -> AboutScreen(onBack = { screen = Screen.MAIN })
                            Screen.MAIN -> MainScreen(
                                vm = vm,
                                tab = tab,
                                onTabChange = { tab = it },
                                onSettings = { screen = Screen.SETTINGS },
                                onAbout = { screen = Screen.ABOUT },
                            )
                        }
                    }
                } else {
                    AnimatedContent(
                        targetState = screen,
                        label = "screen",
                        transitionSpec = {
                            if (targetState != Screen.MAIN) {
                                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut()
                            } else {
                                fadeIn() togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                            }
                        },
                    ) { s ->
                        when (s) {
                            Screen.MAIN -> MainScreen(
                                vm = vm,
                                tab = tab,
                                onTabChange = { tab = it },
                                onSettings = { screen = Screen.SETTINGS },
                                onAbout = { screen = Screen.ABOUT },
                            )
                            Screen.SETTINGS -> SettingsScreen(vm = vm, onBack = { screen = Screen.MAIN })
                            Screen.ABOUT -> AboutScreen(onBack = { screen = Screen.MAIN })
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
