package com.patronhubdevs.tube.ui.nav

import com.patronhubdevs.tube.ui.screens.OAuthClientScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.patronhubdevs.tube.data.prefs.SettingsRepository
import com.patronhubdevs.tube.ui.LocalAppContainer
import com.patronhubdevs.tube.ui.LocalPip
import com.patronhubdevs.tube.ui.components.OfflineBanner
import com.patronhubdevs.tube.ui.screens.AboutScreen
import com.patronhubdevs.tube.ui.screens.AccountScreen
import com.patronhubdevs.tube.ui.screens.ApiKeyScreen
import com.patronhubdevs.tube.ui.screens.ChannelScreen
import com.patronhubdevs.tube.ui.screens.ConsentScreen
import com.patronhubdevs.tube.ui.screens.DiagnosticsScreen
import com.patronhubdevs.tube.ui.screens.ExploreScreen
import com.patronhubdevs.tube.ui.screens.HomeScreen
import com.patronhubdevs.tube.ui.screens.IndependentPlayerScreen
import com.patronhubdevs.tube.ui.screens.LibraryScreen
import com.patronhubdevs.tube.ui.screens.LicensesScreen
import com.patronhubdevs.tube.ui.screens.LocalPlaylistScreen
import com.patronhubdevs.tube.ui.screens.PlaylistsScreen
import com.patronhubdevs.tube.ui.screens.PrivacyPolicyScreen
import com.patronhubdevs.tube.ui.screens.SearchScreen
import com.patronhubdevs.tube.ui.screens.SettingsScreen
import com.patronhubdevs.tube.ui.screens.SubscriptionsScreen
import com.patronhubdevs.tube.ui.screens.VideoDetailsScreen
import com.patronhubdevs.tube.ui.screens.YouTubePlayerScreen
import com.patronhubdevs.tube.ui.screens.YouTubePlaylistScreen
import com.patronhubdevs.tube.ui.theme.TubeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class NavActions(private val nav: NavHostController) {
    fun open(route: String) = nav.navigate(route) { launchSingleTop = true }
    fun back() { nav.popBackStack() }
    fun tab(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun TubeApp(sharedVideoId: MutableStateFlow<String?>) {
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val s = settings
    TubeTheme(mode = s?.themeMode ?: com.patronhubdevs.tube.data.prefs.ThemeMode.SYSTEM) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                s == null -> Unit // settings loading (a few ms); avoid flashing the consent screen
                s.privacyAcceptedVersion < SettingsRepository.PRIVACY_POLICY_VERSION -> ConsentGate()
                else -> MainScaffold(sharedVideoId)
            }
        }
    }
}

@Composable
private fun ConsentGate() {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val nav = rememberNavController()
    NavHost(nav, startDestination = "consent") {
        composable("consent") {
            ConsentScreen(
                onAccept = { scope.launch { container.settings.acceptPrivacy(SettingsRepository.PRIVACY_POLICY_VERSION) } },
                onReadPolicy = { nav.navigate(Routes.PRIVACY) },
            )
        }
        composable(Routes.PRIVACY) { PrivacyPolicyScreen(onBack = { nav.popBackStack() }) }
    }
}

@Composable
private fun MainScaffold(sharedVideoId: MutableStateFlow<String?>) {
    val container = LocalAppContainer.current
    val pip = LocalPip.current
    val navController = rememberNavController()
    val actions = NavActions(navController)
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val online by container.network.isOnline.collectAsStateWithLifecycle()
    val shared by sharedVideoId.collectAsStateWithLifecycle()
    val inPip = pip.inPip.value

    LaunchedEffect(shared) {
        shared?.let {
            actions.open(Routes.video(it))
            sharedVideoId.value = null
        }
    }

    val showChrome = currentRoute !in Routes.fullscreen && !inPip
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showChrome) {
                NavigationBar {
                    TopTab.entries.forEach { tab ->
                        val selected = backStack?.destination?.hierarchy?.any { it.route == tab.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { actions.tab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Clip, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (showChrome) Box(Modifier.statusBarsPadding()) { OfflineBanner(!online) }
            NavHost(navController, startDestination = Routes.HOME, modifier = Modifier.weight(1f)) {
                composable(Routes.HOME) { HomeScreen(actions) }
                composable(Routes.SEARCH) { SearchScreen(actions) }
                composable(Routes.EXPLORE) { ExploreScreen(actions) }
                composable(Routes.PLAYLISTS) { PlaylistsScreen(actions) }
                composable(Routes.LIBRARY) { LibraryScreen(actions) }
                composable(Routes.ACCOUNT) { AccountScreen(actions) }

                composable(Routes.VIDEO, listOf(navArgument("videoId") { type = NavType.StringType })) {
                    VideoDetailsScreen(it.arguments?.getString("videoId").orEmpty(), actions)
                }
                composable(Routes.PLAYER, listOf(navArgument("videoId") { type = NavType.StringType })) {
                    YouTubePlayerScreen(it.arguments?.getString("videoId").orEmpty(), actions)
                }
                composable(Routes.CHANNEL, listOf(navArgument("channelId") { type = NavType.StringType })) {
                    ChannelScreen(it.arguments?.getString("channelId").orEmpty(), actions)
                }
                composable(
                    Routes.YT_PLAYLIST,
                    listOf(
                        navArgument("playlistId") { type = NavType.StringType },
                        navArgument("mine") { type = NavType.BoolType; defaultValue = false },
                        navArgument("title") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) {
                    YouTubePlaylistScreen(
                        it.arguments?.getString("playlistId").orEmpty(),
                        it.arguments?.getBoolean("mine") == true,
                        it.arguments?.getString("title").orEmpty(),
                        actions,
                    )
                }
                composable(Routes.SUBSCRIPTIONS) { SubscriptionsScreen(actions) }
                composable(Routes.LOCAL_PLAYLIST, listOf(navArgument("id") { type = NavType.LongType })) {
                    LocalPlaylistScreen(it.arguments?.getLong("id") ?: -1L, actions)
                }
                composable(
                    Routes.INDEPENDENT,
                    listOf(
                        navArgument("media") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("playlist") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("index") { type = NavType.IntType; defaultValue = 0 },
                    ),
                ) {
                    IndependentPlayerScreen(
                        mediaId = it.arguments?.getLong("media") ?: -1L,
                        playlistId = it.arguments?.getLong("playlist") ?: -1L,
                        startIndex = it.arguments?.getInt("index") ?: 0,
                        nav = actions,
                    )
                }
                composable(Routes.SETTINGS) { SettingsScreen(actions) }
                composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(actions) }
                composable(Routes.API_KEY) { ApiKeyScreen(actions) }
                composable(Routes.OAUTH_CLIENT) { OAuthClientScreen(actions) }
                composable(Routes.ABOUT) { AboutScreen(actions) }
                composable(Routes.LICENSES) { LicensesScreen(actions) }
                composable(Routes.PRIVACY) { PrivacyPolicyScreen(onBack = actions::back) }
            }
        }
    }
}
