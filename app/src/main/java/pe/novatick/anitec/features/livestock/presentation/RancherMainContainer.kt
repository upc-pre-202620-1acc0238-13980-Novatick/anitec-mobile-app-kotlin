package pe.novatick.anitec.features.livestock.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import pe.novatick.anitec.features.auth.domain.Profile
import pe.novatick.anitec.features.linking.domain.LinkingRepository
import pe.novatick.anitec.features.livestock.domain.LivestockRepository

@Composable
fun RancherMainContainer(
    onNavigateToLogin: () -> Unit = {},
    livestock: LivestockRepository,
    profile: Profile,
    linking: LinkingRepository? = null,
) {
    key(profile) {
        val viewModel = remember(livestock) { LivestockViewModel(livestock) }
        DisposableEffect(viewModel) {
            viewModel.start()
            onDispose { viewModel.close() }
        }
        LivestockShell(viewModel, profile, onNavigateToLogin, linking)
    }
}
