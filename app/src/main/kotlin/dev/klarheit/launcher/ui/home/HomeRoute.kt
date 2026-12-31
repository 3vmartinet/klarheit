package dev.klarheit.launcher.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.klarheit.launcher.icons.IconLoader
import dev.klarheit.launcher.platform.RoleRequester
import dev.klarheit.launcher.ui.role.RoleScreen
import dev.klarheit.launcher.ui.theme.rememberReducedMotion

/** Chooses between the role explanation screen and the live home grid. */
@Composable
fun HomeRoute(
    state: HomeUiState,
    viewModel: HomeViewModel,
    roleRequester: RoleRequester,
    iconLoader: IconLoader,
) {
    val context = LocalContext.current
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.onRoleChecked(roleRequester.isHomeRoleHeld())
    }

    if (!state.isDefaultLauncher) {
        RoleScreen(
            onRequestRole = {
                val intent = roleRequester.requestIntent()
                if (intent != null) {
                    runCatching { roleLauncher.launch(intent) }
                        .onFailure { context.startActivity(roleRequester.homeSettingsIntent()) }
                } else {
                    runCatching { context.startActivity(roleRequester.homeSettingsIntent()) }
                }
            },
            onOpenHomeSettings = {
                runCatching { context.startActivity(roleRequester.homeSettingsIntent()) }
            },
        )
    } else {
        HomeScreen(
            state = state,
            viewModel = viewModel,
            iconLoader = iconLoader,
            reducedMotion = rememberReducedMotion(),
        )
    }
}
