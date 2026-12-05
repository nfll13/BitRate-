@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package app.s0me1.bitrate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.viewmodel.compose.viewModel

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

            BackHandler(enabled = screen != Screen.MAIN || tab != MainTab.TEST) {
                if (screen != Screen.MAIN) {
                    screen = Screen.MAIN
                } else if (tab != MainTab.TEST) {
                    tab = MainTab.TEST
                }
            }

            AnimatedContent(
                targetState = screen,
                label = "screenTransition",
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                transitionSpec = {
                    val slideAnim = tween<IntOffset>(durationMillis = 220, easing = FastOutSlowInEasing)
                    val fadeAnim = tween<Float>(durationMillis = 200, easing = FastOutSlowInEasing)
                    if (targetState != Screen.MAIN) {
                        (slideInHorizontally(slideAnim) { it / 4 } + fadeIn(fadeAnim)) togetherWith
                            fadeOut(tween(160))
                    } else {
                        fadeIn(fadeAnim) togetherWith
                            (slideOutHorizontally(slideAnim) { it / 4 } + fadeOut(tween(180)))
                    }
                },
            ) { currentScreen ->
                when (currentScreen) {
                    Screen.MAIN -> MainScreen(
                        vm = vm,
                        tab = tab,
                        onTabChange = { tab = it },
                        onSettings = { screen = Screen.SETTINGS },
                        onAbout = { screen = Screen.ABOUT },
                    )
                    Screen.SETTINGS -> SettingsScreen(
                        vm = vm,
                        onBack = { screen = Screen.MAIN },
                    )
                    Screen.ABOUT -> AboutScreen(
                        onBack = { screen = Screen.MAIN },
                    )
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
                title = { Text("MaterialDisk", fontWeight = FontWeight.Bold) },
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
        AnimatedContent(
            targetState = tab,
            label = "tabTransition",
            modifier = Modifier
                .fillMaxSize()
                .padding(pad),
            transitionSpec = {
                fadeIn(tween(160)) togetherWith fadeOut(tween(130))
            },
        ) { activeTab ->
            Box(Modifier.fillMaxSize()) {
                when (activeTab) {
                    MainTab.TEST -> TestScreen(vm = vm, onOpenSettings = onSettings)
                    MainTab.HISTORY -> HistoryScreen(vm = vm)
                    MainTab.STORAGE -> StorageScreen(vm = vm)
                }
            }
        }
    }
}
