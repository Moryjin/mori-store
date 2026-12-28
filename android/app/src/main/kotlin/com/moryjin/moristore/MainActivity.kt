package com.moryjin.moristore

import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.Coil
import coil.ImageLoader
import com.moryjin.moristore.core.data.MoriTrustedHttp
import com.moryjin.moristore.core.model.MoriThemeMode
import com.moryjin.moristore.core.security.MoriSecurityPolicy
import com.moryjin.moristore.core.ui.components.MoriBottomBar
import com.moryjin.moristore.core.ui.components.MoriTab
import com.moryjin.moristore.core.ui.components.MoriTabletRail
import com.moryjin.moristore.core.ui.theme.MoriStoreTheme
import com.moryjin.moristore.core.ui.theme.MoriTheme
import com.moryjin.moristore.core.ui.theme.moriColorsFor
import com.moryjin.moristore.ui.screens.AppDetailScreen
import com.moryjin.moristore.ui.screens.ExploreScreen
import com.moryjin.moristore.ui.screens.SettingsScreen
import com.moryjin.moristore.ui.screens.SourcesScreen
import com.moryjin.moristore.ui.screens.UpdatesScreen
import kotlinx.coroutines.flow.MutableStateFlow
import java.net.URLDecoder
import java.net.URLEncoder

class MainActivity : ComponentActivity() {
    private val pendingSourceUrl = MutableStateFlow<String?>(null)
    private lateinit var vm: MoriStoreViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // Route all Coil image requests (icons/banners/screenshots) through hardened HTTPS-only OkHttp
        Coil.setImageLoader(
            ImageLoader.Builder(applicationContext)
                .okHttpClient { MoriTrustedHttp.newClient(15L, 30L) }
                .crossfade(true)
                .build(),
        )

        vm = ViewModelProvider(this)[MoriStoreViewModel::class.java]
        handleIncomingIntent(intent)

        setContent {
            val settings by vm.settings.collectAsState()
            val pendingSource by pendingSourceUrl.collectAsState()

            LaunchedEffect(settings.themeMode) {
                applySystemBarChrome(settings.themeMode)
            }

            MoriStoreTheme(themeMode = settings.themeMode) {
                MoriStoreShell(
                    vm = vm,
                    pendingSourceUrl = pendingSource,
                    onConsumePendingSource = { pendingSourceUrl.value = null },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::vm.isInitialized) vm.refreshInstalledApps()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val url = MoriSecurityPolicy.parseAddSourceDeepLink(intent?.dataString)
        if (url != null) pendingSourceUrl.value = url
    }

    private fun applySystemBarChrome(mode: MoriThemeMode) {
        val colors = moriColorsFor(mode)
        window.setBackgroundDrawable(ColorDrawable(colors.background.toArgb()))
        enableEdgeToEdge(
            statusBarStyle = if (colors.isDark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
            navigationBarStyle = if (colors.isDark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
        )
    }
}

@Composable
private fun MoriStoreShell(
    vm: MoriStoreViewModel,
    pendingSourceUrl: String?,
    onConsumePendingSource: () -> Unit,
) {
    val c = MoriTheme.colors
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: MoriTab.EXPLORE.route
    val updates by vm.availableUpdates.collectAsState()
    val bannerMsg by vm.bannerMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val topLevelRoutes = MoriTab.entries.map { it.route }.toSet()

    LaunchedEffect(bannerMsg) {
        val msg = bannerMsg ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearBanner()
    }

    LaunchedEffect(pendingSourceUrl) {
        val target = pendingSourceUrl ?: return@LaunchedEffect
        vm.addSource(target)
        navController.navigate(MoriTab.SOURCES.route) {
            popUpTo(MoriTab.EXPLORE.route) { saveState = true }
            launchSingleTop = true
        }
        onConsumePendingSource()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding(),
    ) {
        val isTablet = maxWidth >= 600.dp
        val showBottomNav = !isTablet && currentRoute in topLevelRoutes

        Row(modifier = Modifier.fillMaxSize()) {
            if (isTablet) {
                MoriTabletRail(
                    currentRoute = currentRoute,
                    updatesCount = updates.size,
                    onSelect = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(MoriTab.EXPLORE.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }

            Scaffold(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                containerColor = c.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showBottomNav) {
                        MoriBottomBar(
                            currentRoute = currentRoute,
                            updatesCount = updates.size,
                            onSelect = { tab ->
                                navController.navigate(tab.route) {
                                    popUpTo(MoriTab.EXPLORE.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                        )
                    }
                },
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    NavHost(
                        navController = navController,
                        startDestination = MoriTab.EXPLORE.route,
                    ) {
                        composable(MoriTab.EXPLORE.route) {
                            ExploreScreen(
                                vm = vm,
                                onOpenApp = { key ->
                                    val encoded = URLEncoder.encode(key, "UTF-8")
                                    navController.navigate("app/$encoded")
                                },
                            )
                        }
                        composable(MoriTab.UPDATES.route) {
                            UpdatesScreen(
                                vm = vm,
                                onOpenApp = { key ->
                                    val encoded = URLEncoder.encode(key, "UTF-8")
                                    navController.navigate("app/$encoded")
                                },
                            )
                        }
                        composable(MoriTab.SOURCES.route) {
                            SourcesScreen(vm = vm)
                        }
                        composable(MoriTab.SETTINGS.route) {
                            SettingsScreen(vm = vm)
                        }
                        composable(
                            route = "app/{encodedKey}",
                            arguments = listOf(navArgument("encodedKey") { type = NavType.StringType }),
                        ) { entry ->
                            val raw = entry.arguments?.getString("encodedKey").orEmpty()
                            val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                            AppDetailScreen(
                                compositeKey = decoded,
                                vm = vm,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
