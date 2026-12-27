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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.ui.theme.SandstoneGold
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh

/**
 * Minimal Graphics Settings overlay containing only the 3 graphics preset options
 * (LOW, MEDIUM, HIGH) and their short description.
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
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(onClick = onClose)
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clickable(enabled = false, onClick = {})
                .testTag("settings_modal"),
            shape = RoundedCornerShape(22.dp),
            color = SlateSurface,
            border = BorderStroke(1.5.dp, SandstoneGold.copy(alpha = 0.55f)),
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("close_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.hud_close),
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.settings_quality),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(10.dp))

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
                        SegmentedButton(
                            selected = selected,
                            onClick = { onQualityChange(preset) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = presets.size),
                            modifier = Modifier.testTag("quality_preset_${preset.name.lowercase()}"),
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = SandstoneGold,
                                activeContentColor = SlateObsidian,
                                inactiveContainerColor = SlateSurfaceHigh,
                                inactiveContentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val qualityDescRes = when (settings.qualityPreset) {
                    QualityPreset.LOW -> R.string.settings_quality_desc_low
                    QualityPreset.MEDIUM -> R.string.settings_quality_desc_medium
                    QualityPreset.HIGH -> R.string.settings_quality_desc_high
                }
                Text(
                    text = stringResource(qualityDescRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = onClose,
                        modifier = Modifier.testTag("settings_done_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SandstoneGold,
                            contentColor = SlateObsidian,
                        ),
                    ) {
                        Text(
                            text = stringResource(R.string.settings_done),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
    }
}
