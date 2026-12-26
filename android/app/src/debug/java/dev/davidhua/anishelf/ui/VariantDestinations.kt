package dev.davidhua.anishelf.ui

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable

private const val galleryRoute = "debug/component-gallery"

internal fun NavGraphBuilder.installVariantDestinations(nav: NavHostController) {
    composable(galleryRoute) {
        ComponentGallery(
            onBack = { nav.popBackStack() },
            onOpenLibrary = {
                nav.navigate("library") {
                    popUpTo("library")
                    launchSingleTop = true
                }
            },
        )
    }
}

@Composable
internal fun VariantAboutTools(nav: NavHostController) {
    TextButton(onClick = { nav.navigate(galleryRoute) { launchSingleTop = true } }) {
        Text("Debug 组件展示台")
    }
}
