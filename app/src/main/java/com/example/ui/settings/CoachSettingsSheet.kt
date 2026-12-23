package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CoachSettings
import com.example.domain.GridMode
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.GraphiteCard
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MutedSilver
import com.example.ui.theme.Obsidian
import com.example.ui.theme.OpticalIvory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachSettingsSheet(
    settings: CoachSettings,
    gridMode: GridMode,
    onSelectGridMode: (GridMode) -> Unit,
    onUpdateSettings: ((CoachSettings) -> CoachSettings) -> Unit,
    onPickPhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CharcoalSurface,
        contentColor = OpticalIvory
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = OpticalIvory
            )
            Spacer(Modifier.height(14.dp))

            // Grid Mode Picker
            Text(
                text = "COMPOSITION GRID",
                style = MaterialTheme.typography.labelSmall,
                color = AmberGold
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GridMode.entries.forEach { mode ->
                    FilterChip(
                        selected = gridMode == mode,
                        onClick = { onSelectGridMode(mode) },
                        label = {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberGoldContainer,
                            selectedLabelColor = AmberGold
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = gridMode == mode,
                            borderColor = HairlineBorder,
                            selectedBorderColor = AmberGold
                        ),
                        modifier = Modifier.testTag("settings_grid_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = HairlineBorder)
            Spacer(Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.settings_section_overlays).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = AmberGold
            )
            Spacer(Modifier.height(6.dp))
            SettingToggleRow(
                title = stringResource(R.string.settings_show_vectors),
                subtitle = stringResource(R.string.settings_show_vectors_desc),
                checked = settings.showVectors,
                tag = "toggle_vectors",
                onCheckedChange = { checked -> onUpdateSettings { it.copy(showVectors = checked) } }
            )
            SettingToggleRow(
                title = stringResource(R.string.settings_show_histogram),
                subtitle = stringResource(R.string.settings_show_histogram_desc),
                checked = settings.showHistogram,
                tag = "toggle_histogram",
                onCheckedChange = { checked -> onUpdateSettings { it.copy(showHistogram = checked) } }
            )
            SettingToggleRow(
                title = stringResource(R.string.settings_show_horizon),
                subtitle = stringResource(R.string.settings_show_horizon_desc),
                checked = settings.showHorizon,
                tag = "toggle_horizon",
                onCheckedChange = { checked -> onUpdateSettings { it.copy(showHorizon = checked) } }
            )

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = HairlineBorder)
            Spacer(Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.settings_section_assist).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = AmberGold
            )
            Spacer(Modifier.height(6.dp))
            SettingToggleRow(
                title = stringResource(R.string.settings_haptics),
                subtitle = stringResource(R.string.settings_haptics_desc),
                checked = settings.enableHaptics,
                tag = "toggle_haptics",
                onCheckedChange = { checked -> onUpdateSettings { it.copy(enableHaptics = checked) } }
            )
            SettingToggleRow(
                title = stringResource(R.string.settings_auto_capture),
                subtitle = stringResource(R.string.settings_auto_capture_desc),
                checked = settings.autoCaptureEnabled,
                tag = "toggle_auto_capture",
                onCheckedChange = { checked -> onUpdateSettings { it.copy(autoCaptureEnabled = checked) } }
            )

            if (settings.autoCaptureEnabled) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.settings_threshold_label, settings.autoCaptureThreshold),
                    style = MaterialTheme.typography.labelLarge,
                    color = OpticalIvory
                )
                Slider(
                    value = settings.autoCaptureThreshold.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(autoCaptureThreshold = v.toInt()) } },
                    valueRange = 75f..95f,
                    steps = 19,
                    colors = SliderDefaults.colors(
                        thumbColor = AmberGold,
                        activeTrackColor = AmberGold,
                        inactiveTrackColor = HairlineBorder
                    ),
                    modifier = Modifier.testTag("threshold_slider")
                )
            }

            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onPickPhoto,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_pick_photo_button")
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = AmberGold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.permission_cta_pick_photo),
                    color = OpticalIvory,
                    style = MaterialTheme.typography.titleSmall
                )
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = HairlineBorder)
            Spacer(Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.settings_section_guides).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = AmberGold
            )
            Spacer(Modifier.height(10.dp))
            GuideCard(
                icon = Icons.Rounded.GridOn,
                title = stringResource(R.string.guide_thirds_title),
                body = stringResource(R.string.guide_thirds_body)
            )
            Spacer(Modifier.height(8.dp))
            GuideCard(
                icon = Icons.Rounded.LightMode,
                title = stringResource(R.string.guide_shadows_title),
                body = stringResource(R.string.guide_shadows_body)
            )
            Spacer(Modifier.height(8.dp))
            GuideCard(
                icon = Icons.Rounded.WbSunny,
                title = stringResource(R.string.guide_backlit_title),
                body = stringResource(R.string.guide_backlit_body)
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = OpticalIvory)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MutedSilver)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Obsidian,
                checkedTrackColor = AmberGold,
                uncheckedThumbColor = MutedSilver,
                uncheckedTrackColor = GraphiteCard
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun GuideCard(icon: ImageVector, title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = GraphiteCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AmberGold,
                modifier = Modifier.size(18.dp).padding(top = 2.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = OpticalIvory)
                Spacer(Modifier.height(2.dp))
                Text(body, style = MaterialTheme.typography.bodySmall, color = MutedSilver)
            }
        }
    }
}
