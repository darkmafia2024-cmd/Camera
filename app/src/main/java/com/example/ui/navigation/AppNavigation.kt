package com.example.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.camera.CameraScreen
import com.example.ui.camera.CameraViewModel
import com.example.ui.editor.PhotoEditorScreen
import com.example.ui.editor.PhotoEditorViewModel
import com.example.ui.gallery.GalleryScreen
import com.example.ui.gallery.GalleryViewModel
import com.example.ui.settings.SettingsScreen

object CameraRoutes {
    const val CAMERA = "camera"
    const val GALLERY = "gallery"
    const val SETTINGS = "settings"
    const val EDITOR = "editor/{encodedUri}"

    fun editorRoute(uri: Uri): String = "editor/${Uri.encode(uri.toString())}"
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val cameraViewModel: CameraViewModel = viewModel()

    NavHost(
        navController = navController,
        startDestination = CameraRoutes.CAMERA
    ) {
        composable(CameraRoutes.CAMERA) {
            CameraScreen(
                viewModel = cameraViewModel,
                onOpenGallery = { navController.navigate(CameraRoutes.GALLERY) },
                onOpenSettings = { navController.navigate(CameraRoutes.SETTINGS) }
            )
        }

        composable(CameraRoutes.GALLERY) {
            val galleryViewModel: GalleryViewModel = viewModel()
            GalleryScreen(
                viewModel = galleryViewModel,
                onBack = { navController.popBackStack() },
                onEditPhoto = { uri ->
                    navController.navigate(CameraRoutes.editorRoute(uri))
                }
            )
        }

        composable(
            route = CameraRoutes.EDITOR,
            arguments = listOf(navArgument("encodedUri") { type = NavType.StringType })
        ) { backStackEntry ->
            val rawUri = backStackEntry.arguments?.getString("encodedUri").orEmpty()
            val decodedUri = Uri.parse(Uri.decode(rawUri))
            val editorViewModel: PhotoEditorViewModel = viewModel()
            PhotoEditorScreen(
                imageUri = decodedUri,
                viewModel = editorViewModel,
                onBack = { navController.popBackStack() },
                onSaved = {
                    cameraViewModel.refreshLatestThumbnail()
                    navController.popBackStack()
                }
            )
        }

        composable(CameraRoutes.SETTINGS) {
            SettingsScreen(
                viewModel = cameraViewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
