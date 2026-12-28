package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.settings.GameSettings
import com.example.game.settings.QualityPreset
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.tacticalPanelBrush
import com.example.ui.components.topSpecularSheen
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.TextPrimary

/**
 * Minimal icon-first Graphics Settings overlay preserving ONLY the 3 locked graphics presets
 * (LOW, MEDIUM, HIGH) with zero extra sliders or clutter.
 */
@Composable
fun SettingsOverlay(
    settings: GameSettings,
    onQualityChange: (QualityPreset) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.68f))
            .clickable(onClick = onClose)
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .clickable(enabled = false, onClick = {})
                .testTag("settings_modal"),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, IndustrialYellow.copy(alpha = 0.68f)),
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier
                    .background(tacticalPanelBrush())
                    .topSpecularSheen(color = IndustrialYellow.copy(alpha = 0.42f))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.settings_title),
                            tint = IndustrialYellowBright,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.settings_quality),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                    }
                    IndustrialIconButton(
                        onClick = onClose,
                        label = stringResource(R.string.hud_close),
                        icon = Icons.Filled.Close,
                        tag = "close_settings_button",
                    )
                }

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val presets = QualityPreset.entries
                    presets.forEachIndexed { index, preset ->
                        val selected = settings.qualityPreset == preset
                        val labelRes = when (preset) {
                            QualityPreset.LOW -> R.string.settings_quality_low
                            QualityPreset.MEDIUM -> R.string.settings_quality_medium
                            QualityPreset.HIGH -> R.string.settings_quality_high
                        }
                        val icon = when (preset) {
                            QualityPreset.LOW -> Icons.Filled.Speed
                            QualityPreset.MEDIUM -> Icons.Filled.Tune
                            QualityPreset.HIGH -> Icons.Filled.AutoAwesome
                        }
                        SegmentedButton(
                            selected = selected,
                            onClick = { onQualityChange(preset) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = presets.size),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("quality_preset_${preset.name.lowercase()}"),
                            icon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = IndustrialYellow,
                                activeContentColor = SlateObsidian,
                                inactiveContainerColor = CharcoalElevated,
                                inactiveContentColor = TextPrimary,
                                activeBorderColor = IndustrialYellowBright,
                                inactiveBorderColor = CharcoalBorder,
                            ),
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = onClose,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_done_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IndustrialYellow,
                        contentColor = SlateObsidian,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.settings_done),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
