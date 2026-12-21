package com.example

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.BuildStatusScreen
import com.example.ui.screens.FileEditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.KeystoreGeneratorScreen
import com.example.ui.screens.NewBuildScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.viewmodel.BuildStatusViewModel
import com.example.ui.viewmodel.FileEditorViewModel
import com.example.ui.viewmodel.KeystoreGeneratorViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.NewBuildViewModel
import com.example.ui.viewmodel.SettingsViewModel

object Routes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val NEW_BUILD = "new_build?projectId={projectId}"
    const val BUILD_STATUS = "build_status/{projectId}/{buildId}"
    const val RESULT = "result/{projectId}/{buildId}"
    const val FILE_EDITOR = "file_editor/{projectId}"
    const val KEYSTORE_GENERATOR = "keystore_generator"
    const val SETTINGS = "settings"

    fun newBuild(projectId: Long? = null): String =
        if (projectId != null && projectId > 0L) "new_build?projectId=$projectId" else "new_build?projectId=0"

    fun buildStatus(projectId: Long, buildId: Long): String = "build_status/$projectId/$buildId"
    fun result(projectId: Long, buildId: Long): String = "result/$projectId/$buildId"
    fun fileEditor(projectId: Long): String = "file_editor/$projectId"
}

private inline fun <reified VM : ViewModel> simpleFactory(crossinline create: () -> VM): ViewModelProvider.Factory {
    return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = create() as T
    }
}

@Composable
fun MohasinBuilderApp(container: AppContainer) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.SPLASH
    ) {
        composable(Routes.SPLASH) {
            SplashScreen(
                onFinished = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HOME) {
            val vm: MainViewModel = viewModel(factory = remember { simpleFactory { MainViewModel(container) } })
            HomeScreen(
                viewModel = vm,
                onNewBuild = { navController.navigate(Routes.newBuild()) },
                onRepushProject = { projectId -> navController.navigate(Routes.newBuild(projectId)) },
                onOpenProject = { projectId, buildId ->
                    navController.navigate(Routes.buildStatus(projectId, buildId))
                },
                onOpenResult = { projectId, buildId ->
                    navController.navigate(Routes.result(projectId, buildId))
                },
                onOpenKeystoreGenerator = { navController.navigate(Routes.KEYSTORE_GENERATOR) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }

        composable(
            route = Routes.NEW_BUILD,
            arguments = listOf(navArgument("projectId") { type = NavType.LongType; defaultValue = 0L })
        ) { entry ->
            val preselectId = entry.arguments?.getLong("projectId")?.takeIf { it > 0L }
            val vm: NewBuildViewModel = viewModel(
                factory = remember { simpleFactory { NewBuildViewModel(container) } }
            )
            NewBuildScreen(
                viewModel = vm,
                preselectProjectId = preselectId,
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onBuildStarted = { projectId, buildId ->
                    navController.navigate(Routes.buildStatus(projectId, buildId)) {
                        popUpTo(Routes.HOME)
                    }
                }
            )
        }

        composable(
            route = Routes.BUILD_STATUS,
            arguments = listOf(
                navArgument("projectId") { type = NavType.LongType },
                navArgument("buildId") { type = NavType.LongType }
            )
        ) { entry ->
            val projectId = entry.arguments?.getLong("projectId") ?: 0L
            val buildId = entry.arguments?.getLong("buildId") ?: 0L
            val vm: BuildStatusViewModel = viewModel(
                key = "bs_${projectId}_$buildId",
                factory = remember(projectId, buildId) {
                    simpleFactory { BuildStatusViewModel(container, projectId, buildId) }
                }
            )
            BuildStatusScreen(
                viewModel = vm,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(Routes.HOME)
                    }
                },
                onOpenResult = { pId, bId -> navController.navigate(Routes.result(pId, bId)) },
                onOpenFileEditor = { pId -> navController.navigate(Routes.fileEditor(pId)) },
                onRepushZip = { pId -> navController.navigate(Routes.newBuild(pId)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }

        composable(
            route = Routes.RESULT,
            arguments = listOf(
                navArgument("projectId") { type = NavType.LongType },
                navArgument("buildId") { type = NavType.LongType }
            )
        ) { entry ->
            val projectId = entry.arguments?.getLong("projectId") ?: 0L
            val buildId = entry.arguments?.getLong("buildId") ?: 0L
            val vm: BuildStatusViewModel = viewModel(
                key = "res_${projectId}_$buildId",
                factory = remember(projectId, buildId) {
                    simpleFactory { BuildStatusViewModel(container, projectId, buildId) }
                }
            )
            ResultScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onRepushZip = { pId -> navController.navigate(Routes.newBuild(pId)) },
                onRebuild = {
                    vm.enqueueRebuild { newBuildId ->
                        navController.navigate(Routes.buildStatus(projectId, newBuildId)) {
                            popUpTo(Routes.HOME)
                        }
                    }
                }
            )
        }

        composable(
            route = Routes.FILE_EDITOR,
            arguments = listOf(navArgument("projectId") { type = NavType.LongType })
        ) { entry ->
            val projectId = entry.arguments?.getLong("projectId") ?: 0L
            val vm: FileEditorViewModel = viewModel(
                key = "fe_$projectId",
                factory = remember(projectId) {
                    simpleFactory { FileEditorViewModel(container, projectId) }
                }
            )
            FileEditorScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onCommittedAndRebuild = { pId, newBuildId ->
                    navController.navigate(Routes.buildStatus(pId, newBuildId)) {
                        popUpTo(Routes.HOME)
                    }
                }
            )
        }

        composable(Routes.KEYSTORE_GENERATOR) {
            val vm: KeystoreGeneratorViewModel = viewModel(
                factory = remember { simpleFactory { KeystoreGeneratorViewModel(container) } }
            )
            KeystoreGeneratorScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(
                factory = remember { simpleFactory { SettingsViewModel(container) } }
            )
            SettingsScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenKeystoreGenerator = { navController.navigate(Routes.KEYSTORE_GENERATOR) }
            )
        }
    }
}
