package org.hack4impact.risedc.recipes.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import org.hack4impact.risedc.core.ui.resources.ic_settings
import org.hack4impact.risedc.recipes.navigation.RecipesRoute
import org.hack4impact.risedc.recipes.navigation.backFrom
import org.hack4impact.risedc.recipes.navigation.navBarFor
import org.hack4impact.risedc.recipes.resources.Res
import org.hack4impact.risedc.recipes.resources.settings_read_aloud
import org.hack4impact.risedc.recipes.resources.settings_read_aloud_about
import org.hack4impact.risedc.recipes.resources.settings_snap
import org.hack4impact.risedc.recipes.resources.settings_snap_about
import org.hack4impact.risedc.recipes.resources.settings_snap_unavailable
import org.hack4impact.risedc.recipes.resources.settings_title
import org.hack4impact.risedc.recipes.ui.PageMargin
import org.hack4impact.risedc.recipes.ui.PageScaffold
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.hack4impact.risedc.core.ui.resources.Res as CoreRes

/** Settings, opened from Home. Open to everyone: there is no staff gate. */
fun NavGraphBuilder.settingsScreen(navController: NavController) {
    val navBar = navController.navBarFor(null)
    composable<RecipesRoute.Settings> { entry ->
        val viewModel = koinViewModel<SettingsViewModel>()
        val state by viewModel.state.collectAsStateWithLifecycle()
        SettingsScreen(
            state = state,
            onReadStepsAloud = viewModel::setReadStepsAloud,
            onSnapAndCook = viewModel::setSnapAndCook,
            onBack = navController.backFrom(entry),
            navBar = navBar,
        )
    }
}

/**
 * One row per setting. Figma has no Recipes Settings frame, so this is the shared page with plain rows. Where Snap &
 * Cook isn't ready its row says so and has no switch; where there is no camera it has no row.
 */
@Composable
fun SettingsScreen(
    state: SettingsState?,
    onReadStepsAloud: (Boolean) -> Unit,
    onSnapAndCook: (Boolean) -> Unit,
    onBack: () -> Unit,
    navBar: @Composable () -> Unit,
) {
    PageScaffold(
        title = stringResource(Res.string.settings_title),
        titleIcon = painterResource(CoreRes.drawable.ic_settings),
        sectionIcon = null,
        sectionTitle = null,
        onBack = onBack,
        primaryButton = null,
        navBar = navBar,
    ) {
        if (state != null) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = PageMargin, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SettingRow(
                    label = stringResource(Res.string.settings_read_aloud),
                    about = stringResource(Res.string.settings_read_aloud_about),
                    checked = state.readStepsAloud,
                    onChange = onReadStepsAloud,
                )
                when (val snap = state.snapAndCook) {
                    is SnapSetting.Switch -> SettingRow(
                        label = stringResource(Res.string.settings_snap),
                        about = stringResource(Res.string.settings_snap_about),
                        checked = snap.on,
                        onChange = onSnapAndCook,
                    )
                    SnapSetting.NotReady -> SettingRow(
                        label = stringResource(Res.string.settings_snap),
                        about = stringResource(Res.string.settings_snap_unavailable),
                        checked = null,
                        onChange = {},
                    )
                    SnapSetting.Hidden -> Unit
                }
            }
        }
    }
}

/** The whole row is the switch, so it's a big target read as one control. [checked] null: plain text, no switch. */
@Composable
private fun SettingRow(label: String, about: String, checked: Boolean?, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val row = if (checked == null) {
        Modifier.semantics(mergeDescendants = true) {}
    } else {
        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp), color = colors.surfaceContainerLow) {
        Row(
            row.heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                )
                Text(about, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
            }
            // The row handles the tap.
            if (checked != null) Switch(checked = checked, onCheckedChange = null)
        }
    }
}
