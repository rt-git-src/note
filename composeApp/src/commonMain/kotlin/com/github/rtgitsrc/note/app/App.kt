package com.github.rtgitsrc.note.app

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.github.rtgitsrc.glass.surface.GlassBackdrop
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import com.github.rtgitsrc.note.domain.settings.ThemeColour
import com.github.rtgitsrc.note.ui.editor.EditorScreen
import com.github.rtgitsrc.note.ui.editor.EditorViewModel
import com.github.rtgitsrc.note.ui.list.ListScreen
import com.github.rtgitsrc.note.ui.list.ListViewModel
import com.github.rtgitsrc.note.ui.navigation.EditorRoute
import com.github.rtgitsrc.note.ui.navigation.FolderSetupRoute
import com.github.rtgitsrc.note.ui.navigation.ListRoute
import com.github.rtgitsrc.note.ui.navigation.SettingsRoute
import com.github.rtgitsrc.note.ui.platform.rememberFolderPicker
import com.github.rtgitsrc.note.ui.root.RootState
import com.github.rtgitsrc.note.ui.root.RootViewModel
import com.github.rtgitsrc.note.ui.settings.SettingsScreen
import com.github.rtgitsrc.note.ui.settings.SettingsViewModel
import com.github.rtgitsrc.note.ui.setup.FolderSetupScreen
import com.github.rtgitsrc.note.ui.setup.FolderSetupViewModel
import com.github.rtgitsrc.note.ui.theme.NoteTheme
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun NoteApp() {
    val settings = koinInject<SettingsStore>()
    val theme by settings.themeColour.collectAsStateWithLifecycle(initialValue = ThemeColour.LAVENDER)
    NoteTheme(preset = theme) {
        GlassBackdrop {
            Box(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                val rootViewModel = koinViewModel<RootViewModel>()
                val root by rootViewModel.state.collectAsStateWithLifecycle()
                if (root !is RootState.Loading) NoteNavHost(initial = root, current = root)
            }
        }
    }
}

@Composable
private fun NoteNavHost(initial: RootState, current: RootState) {
    val navController = rememberNavController()
    val start = remember { if (initial is RootState.NeedsFolder) FolderSetupRoute else ListRoute }
    LaunchedEffect(current) {
        val destination = navController.currentDestination
        when (current) {
            is RootState.NeedsFolder ->
                if (destination?.hasRoute<FolderSetupRoute>() != true) {
                    navController.navigate(FolderSetupRoute) { popUpTo(0) }
                }
            RootState.Ready ->
                if (destination?.hasRoute<FolderSetupRoute>() == true) {
                    navController.navigate(ListRoute) { popUpTo(0) }
                }
            RootState.Loading -> Unit
        }
    }
    NavHost(
        navController = navController,
        startDestination = start,
        enterTransition = { fadeIn(tween(180)) },
        exitTransition = { fadeOut(tween(140)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(140)) },
    ) {
        composable<FolderSetupRoute> {
            val vm = koinViewModel<FolderSetupViewModel>()
            val pick = rememberFolderPicker(vm::onFolderPicked)
            FolderSetupScreen(
                accessLost = (current as? RootState.NeedsFolder)?.accessLost == true,
                onChoose = pick,
            )
        }
        composable<ListRoute> {
            val vm = koinViewModel<ListViewModel>()
            val state by vm.state.collectAsStateWithLifecycle()
            ListScreen(
                state = state,
                onCreate = { navController.navigate(EditorRoute()) },
                onOpen = { id -> navController.navigate(EditorRoute(id.value)) },
                onSettings = { navController.navigate(SettingsRoute) },
                onSearchChange = vm::onSearchChange,
                onSortFieldChange = vm::onSortFieldChange,
                onSortDirectionChange = vm::onSortDirectionChange,
                onDateFilterChange = vm::onDateFilterChange,
                onResetFilters = vm::onResetFilters,
                onDelete = vm::delete,
                onDismissError = vm::dismissError,
            )
        }
        composable<EditorRoute> { entry ->
            val route = entry.toRoute<EditorRoute>()
            val vm = koinViewModel<EditorViewModel>(key = "editor-${route.id}") { parametersOf(route.id) }
            val state by vm.state.collectAsStateWithLifecycle()
            LaunchedEffect(state.finished) { if (state.finished) navController.popBackStack() }
            EditorScreen(
                state = state,
                title = vm.title,
                body = vm.body,
                onTitleChange = vm::onTitleChange,
                onBodyChange = vm::onBodyChange,
                onBack = { navController.popBackStack() },
                onSave = vm::save,
                onDelete = vm::delete,
                onOverwrite = vm::overwrite,
                onReload = vm::reload,
                onKeepMine = vm::keepMine,
                onDismissSaveFailed = vm::dismissSaveFailed,
                onDismissDeleteFailed = vm::dismissDeleteFailed,
                findOpen = vm.findOpen,
                findQuery = vm.findQuery,
                findMatchCount = vm.findMatches.size,
                currentFindIndex = vm.currentFindIndex,
                onOpenFind = vm::openFind,
                onCloseFind = vm::closeFind,
                onFindQueryChange = vm::onFindQueryChange,
                onFindNext = vm::findNext,
                onFindPrevious = vm::findPrevious,
                findMatches = vm.findMatches,
            )
        }
        composable<SettingsRoute> {
            val vm = koinViewModel<SettingsViewModel>()
            val state by vm.state.collectAsStateWithLifecycle()
            val pick = rememberFolderPicker(vm::onFolderPicked)
            SettingsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onThemeSelected = vm::onThemeSelected,
                onChangeFolder = pick,
            )
        }
    }
}
