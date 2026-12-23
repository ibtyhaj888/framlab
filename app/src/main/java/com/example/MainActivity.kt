package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ml.HorizonSensorMonitor
import com.example.ui.CameraStudioViewModel
import com.example.ui.camera.CameraStudioScreen
import com.example.ui.gallery.ShotDetailScreen
import com.example.ui.gallery.ShotGalleryScreen
import com.example.ui.theme.FrameLabTheme

object Routes {
    const val STUDIO = "studio"
    const val GALLERY = "gallery"
    const val DETAIL = "detail/{shotId}"
    fun detail(shotId: Long) = "detail/$shotId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val app = application as FrameLabApp
        val factory = CameraStudioViewModel.Factory(
            shotRepository = app.shotRepository,
            settingsRepository = app.settingsRepository,
            horizonMonitor = HorizonSensorMonitor(this)
        )

        setContent {
            FrameLabTheme {
                val navController = rememberNavController()
                val viewModel: CameraStudioViewModel = viewModel(factory = factory)

                NavHost(
                    navController = navController,
                    startDestination = Routes.STUDIO
                ) {
                    composable(Routes.STUDIO) {
                        CameraStudioScreen(
                            viewModel = viewModel,
                            onOpenGallery = { navController.navigate(Routes.GALLERY) },
                            onOpenShotDetail = { shotId -> navController.navigate(Routes.detail(shotId)) }
                        )
                    }
                    composable(Routes.GALLERY) {
                        ShotGalleryScreen(
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() },
                            onOpenShot = { shotId -> navController.navigate(Routes.detail(shotId)) }
                        )
                    }
                    composable(
                        route = Routes.DETAIL,
                        arguments = listOf(navArgument("shotId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val shotId = backStackEntry.arguments?.getLong("shotId") ?: 0L
                        ShotDetailScreen(
                            shotId = shotId,
                            viewModel = viewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
