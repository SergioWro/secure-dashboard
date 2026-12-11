package com.thread.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

private object Routes {
    const val TIMELINE = "timeline"
    const val EVENT = "event/{id}"
    const val EDIT = "edit?id={id}"
    const val SEARCH = "search"
    const val ANCHORS = "anchors"
    const val ANCHOR = "anchor/{id}"
    const val SETTINGS = "settings"
    const val TRASH = "trash"

    fun event(id: String) = "event/$id"
    fun edit(id: String?) = if (id == null) "edit" else "edit?id=$id"
    fun anchor(id: String) = "anchor/$id"
}

@Composable
fun ThreadNavHost() {
    val nav = rememberNavController()
    val open: (String) -> Unit = { nav.navigate(Routes.event(it)) }

    NavHost(navController = nav, startDestination = Routes.TIMELINE) {
        composable(Routes.TIMELINE) {
            TimelineScreen(
                onOpen = open,
                onAdd = { nav.navigate(Routes.edit(null)) },
                onSearch = { nav.navigate(Routes.SEARCH) },
                onAnchors = { nav.navigate(Routes.ANCHORS) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.EVENT, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            val id = entry.arguments!!.getString("id")!!
            EventDetailScreen(id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate(Routes.edit(it)) }, onOpen = open)
        }
        composable(
            Routes.EDIT,
            arguments = listOf(navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entry ->
            val id = entry.arguments?.getString("id")
            EditEventScreen(
                eventId = id,
                onBack = { nav.popBackStack() },
                onSaved = { savedId ->
                    if (id == null) {
                        // New event: replace the editor with the saved event's page.
                        nav.navigate(Routes.event(savedId)) { popUpTo(Routes.EDIT) { inclusive = true } }
                    } else {
                        nav.popBackStack()
                    }
                },
            )
        }
        composable(Routes.SEARCH) { SearchScreen(onBack = { nav.popBackStack() }, onOpen = open) }
        composable(Routes.ANCHORS) { AnchorsScreen(onBack = { nav.popBackStack() }, onOpen = { nav.navigate(Routes.anchor(it)) }) }
        composable(Routes.ANCHOR, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            AnchorDetailScreen(entry.arguments!!.getString("id")!!, onBack = { nav.popBackStack() }, onOpen = open)
        }
        composable(Routes.SETTINGS) { SettingsScreen(onBack = { nav.popBackStack() }, onTrash = { nav.navigate(Routes.TRASH) }) }
        composable(Routes.TRASH) { TrashScreen(onBack = { nav.popBackStack() }) }
    }
}
