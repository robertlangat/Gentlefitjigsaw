package com.gentlefit.jigsaw.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stars
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.gentlefit.jigsaw.AppContainer
import com.gentlefit.jigsaw.GentleFitApp
import com.gentlefit.jigsaw.ui.collections.CollectionDetailScreen
import com.gentlefit.jigsaw.ui.collections.CollectionsScreen
import com.gentlefit.jigsaw.ui.detail.PuzzleDetailScreen
import com.gentlefit.jigsaw.ui.gallery.GalleryScreen
import com.gentlefit.jigsaw.ui.game.GameScreen
import com.gentlefit.jigsaw.ui.library.MyPuzzlesScreen
import com.gentlefit.jigsaw.ui.settings.DocumentScreen
import com.gentlefit.jigsaw.ui.settings.SettingsScreen

object Routes {
    const val GALLERY = "gallery"
    const val MY_PUZZLES = "mypuzzles"
    const val COLLECTIONS = "collections"
    const val SETTINGS = "settings"
    fun detail(id: String) = "puzzle/${android.net.Uri.encode(id)}"
    fun play(id: String, pieces: Int, mystery: Boolean) = "play/${android.net.Uri.encode(id)}/$pieces/$mystery"
    fun collection(id: String) = "collection/${android.net.Uri.encode(id)}"
    fun document(doc: String) = "doc/$doc"
}

/** Creates a ViewModel with access to the app's dependencies. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = (LocalContext.current.applicationContext as GentleFitApp).container
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.GALLERY, "Gallery", Icons.Outlined.Collections),
    Tab(Routes.MY_PUZZLES, "My Puzzles", Icons.Outlined.Extension),
    Tab(Routes.COLLECTIONS, "Coins", Icons.Outlined.Stars),
    Tab(Routes.SETTINGS, "Settings", Icons.Outlined.Settings),
)

@Composable
fun GentleFitNavHost(nav: NavHostController = rememberNavController()) {
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = tabs.any { it.route == route }

    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.GALLERY,
            modifier = if (showBar) Modifier.padding(padding) else Modifier,
        ) {
            composable(Routes.GALLERY) {
                GalleryScreen(
                    onOpenPuzzle = { nav.navigate(Routes.detail(it)) },
                    onOpenCollection = { nav.navigate(Routes.collection(it)) },
                )
            }
            composable(Routes.MY_PUZZLES) {
                MyPuzzlesScreen(
                    onOpenPuzzle = { nav.navigate(Routes.detail(it)) },
                    onResume = { id, pieces, mystery -> nav.navigate(Routes.play(id, pieces, mystery)) },
                )
            }
            composable(Routes.COLLECTIONS) {
                CollectionsScreen(onOpenCollection = { nav.navigate(Routes.collection(it)) })
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onOpenDocument = { nav.navigate(Routes.document(it)) })
            }
            composable(
                "puzzle/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                PuzzleDetailScreen(
                    puzzleId = id,
                    onBack = { nav.popBackStack() },
                    onPlay = { pieces, mystery -> nav.navigate(Routes.play(id, pieces, mystery)) },
                    onOpenCollection = { nav.navigate(Routes.collection(it)) },
                )
            }
            composable(
                "play/{id}/{pieces}/{mystery}",
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    navArgument("pieces") { type = NavType.IntType },
                    navArgument("mystery") { type = NavType.BoolType },
                ),
            ) { entry ->
                val args = entry.arguments
                GameScreen(
                    puzzleId = args?.getString("id").orEmpty(),
                    pieceCount = args?.getInt("pieces") ?: 36,
                    mystery = args?.getBoolean("mystery") ?: false,
                    onExit = {
                        if (!nav.popBackStack()) nav.navigate(Routes.GALLERY)
                    },
                    onPlayAgain = { id, pieces, mystery ->
                        nav.popBackStack()
                        nav.navigate(Routes.play(id, pieces, mystery))
                    },
                )
            }
            composable(
                "collection/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                CollectionDetailScreen(
                    collectionId = entry.arguments?.getString("id").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onOpenPuzzle = { nav.navigate(Routes.detail(it)) },
                )
            }
            composable(
                "doc/{doc}",
                arguments = listOf(navArgument("doc") { type = NavType.StringType }),
            ) { entry ->
                DocumentScreen(doc = entry.arguments?.getString("doc").orEmpty(), onBack = { nav.popBackStack() })
            }
        }
    }
}
