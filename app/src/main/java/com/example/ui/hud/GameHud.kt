package com.example.ui.hud

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.GameUiState
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.MechLoadout
import com.example.game.world.DesertWorld
import com.example.ui.components.ArmModuleSchematicIcon
import com.example.ui.components.ArmorModuleSchematicIcon
import com.example.ui.controls.VirtualJoystick
import com.example.ui.minimap.MinimapWidget
import com.example.ui.theme.OasisTeal
import com.example.ui.theme.OasisTealLight
import com.example.ui.theme.SandstoneCream
import com.example.ui.theme.SandstoneGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TerracottaAccent
import kotlin.math.roundToInt

/**
 * Screen-space game HUD overlay containing telemetry chip, pause/settings buttons,
 * live minimap, virtual joystick, and compact context-aware interaction button.
 */
@Composable
fun GameHud(
    world: DesertWorld,
    state: GameUiState,
    onJoystickChange: (Float, Float) -> Unit,
    onInteractClick: () -> Unit,
    onFireClick: () -> Unit,
    onReloadClick: () -> Unit,
    onPauseClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onLoadoutClick: () -> Unit,
    onMinimapClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hudControlsActive = !state.isPaused && !state.isSettingsOpen && !state.isLoadoutOpen && !state.isFullMapOpen && !state.isDiscoveryDialogOpen

    Box(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        // --- TOP-LEFT: Coordinates + Ammo Row + Equipped Mechanical Modules Visual Status Panel ---
        Column(
            modifier = Modifier.align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateObsidian.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, SandstoneGold.copy(alpha = 0.42f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Explore,
                            contentDescription = null,
                            tint = SandstoneGold,
                            modifier = Modifier.size(17.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(
                                    R.string.hud_coordinates_fmt,
                                    state.playerX.roundToInt(),
                                    (-state.playerY).roundToInt(),
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = SandstoneCream,
                            )
                            Text(
                                text = "${state.facing8.label}  •  ${state.settings.cameraAngleDegrees.roundToInt()}°  •  ${state.settings.qualityPreset.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Compact tactical ammo counter & reload bar
                val isLowAmmo = state.currentAmmo <= 3 && !state.isReloading
                val ammoAccent = when {
                    state.isReloading -> OasisTeal
                    state.currentAmmo == 0 -> TerracottaAccent
                    isLowAmmo -> TerracottaAccent
                    else -> SandstoneGold
                }
                Surface(
                    modifier = Modifier.testTag("hud_ammo_counter"),
                    shape = RoundedCornerShape(12.dp),
                    color = SlateObsidian.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, ammoAccent.copy(alpha = 0.62f)),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = when {
                                    state.isReloading -> stringResource(R.string.hud_reloading)
                                    state.currentAmmo == 0 -> stringResource(R.string.hud_ammo_empty)
                                    else -> stringResource(R.string.hud_ammo_label)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = ammoAccent,
                            )
                            Text(
                                text = stringResource(
                                    R.string.hud_ammo_fmt,
                                    state.currentAmmo,
                                    state.magazineCapacity,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.currentAmmo == 0 && !state.isReloading) TerracottaAccent else SandstoneCream,
                            )
                        }
                        if (state.isReloading) {
                            LinearProgressIndicator(
                                progress = { state.reloadProgress },
                                modifier = Modifier
                                    .width(102.dp)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = OasisTeal,
                                trackColor = SlateSurface,
                            )
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                for (i in 0 until state.magazineCapacity) {
                                    val filled = i < state.currentAmmo
                                    Box(
                                        modifier = Modifier
                                            .width(6.dp)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(
                                                when {
                                                    !filled -> SlateSurface.copy(alpha = 0.8f)
                                                    isLowAmmo -> TerracottaAccent
                                                    else -> SandstoneGold
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Visual Status Panel displaying currently equipped mechanical modules
            EquippedModulesStatusPanel(loadout = state.mechLoadout)

            // Discovered badge when Sun-Dial Cairn has been inspected
            AnimatedVisibility(visible = state.hasDiscoveredCairn) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SlateObsidian.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, SandstoneGold.copy(alpha = 0.65f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = SandstoneGold,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "${stringResource(R.string.hud_discovered)} 1/1",
                            style = MaterialTheme.typography.labelSmall,
                            color = SandstoneGold,
                        )
                    }
                }
            }
        }

        // --- TOP-RIGHT: Utility Buttons beside Live Minimap (compact for landscape) ---
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = CircleShape,
                    color = SlateObsidian.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, OasisTeal.copy(alpha = 0.60f)),
                ) {
                    IconButton(
                        onClick = onLoadoutClick,
                        modifier = Modifier.testTag("hud_loadout_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Build,
                            contentDescription = stringResource(R.string.hud_loadout),
                            tint = SandstoneGold,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = SlateObsidian.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, SandstoneGold.copy(alpha = 0.45f)),
                ) {
                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier.testTag("hud_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.hud_settings),
                            tint = SandstoneCream,
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = SlateObsidian.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, SandstoneGold.copy(alpha = 0.45f)),
                ) {
                    IconButton(
                        onClick = onPauseClick,
                        modifier = Modifier.testTag("hud_pause_button"),
                    ) {
                        Icon(
                            imageVector = if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = stringResource(
                                if (state.isPaused) R.string.hud_resume else R.string.hud_pause
                            ),
                            tint = SandstoneGold,
                        )
                    }
                }
            }

            MinimapWidget(
                world = world,
                playerX = state.playerX,
                playerY = state.playerY,
                facingAngleRad = state.facingAngleRad,
                hasDiscoveredCairn = state.hasDiscoveredCairn,
                onClick = onMinimapClick,
            )
        }

        // --- BOTTOM-LEFT: Virtual Joystick ---
        VirtualJoystick(
            onInputChanged = onJoystickChange,
            enabled = hudControlsActive,
            size = 118.dp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(bottom = 4.dp, start = 6.dp),
        )

        // --- BOTTOM-RIGHT: Compact Context-Aware Interaction + Manual FIRE Buttons ---
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(bottom = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedVisibility(
                    visible = state.canInteract && hudControlsActive,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SlateObsidian.copy(alpha = 0.86f),
                        border = BorderStroke(1.dp, if (state.hasDiscoveredCairn) SandstoneGold else OasisTeal),
                    ) {
                        Text(
                            text = stringResource(R.string.discovery_prompt_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.hasDiscoveredCairn) SandstoneGold else OasisTeal,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .size(66.dp)
                        .testTag("hud_interact_button"),
                    shape = CircleShape,
                    color = if (state.canInteract) {
                        if (state.hasDiscoveredCairn) SandstoneGold else OasisTeal
                    } else {
                        SlateObsidian.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        width = if (state.canInteract) 2.5.dp else 1.2.dp,
                        color = if (state.canInteract) SandstoneCream else SandstoneGold.copy(alpha = 0.35f),
                    ),
                    shadowElevation = if (state.canInteract) 8.dp else 2.dp,
                ) {
                    IconButton(
                        onClick = onInteractClick,
                        enabled = state.canInteract && hudControlsActive,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = stringResource(R.string.hud_interact),
                                tint = if (state.canInteract) SlateObsidian else SandstoneCream.copy(alpha = 0.48f),
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(R.string.hud_interact_short),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.canInteract) SlateObsidian else SandstoneCream.copy(alpha = 0.48f),
                            )
                        }
                    }
                }
            }

            // Compact Reload Button with live progress ring
            val canReload = hudControlsActive && !state.isReloading && state.currentAmmo < state.magazineCapacity
            val reloadBorderColor = when {
                state.isReloading -> OasisTeal
                state.currentAmmo == 0 && hudControlsActive -> TerracottaAccent
                canReload -> SandstoneGold
                else -> SandstoneGold.copy(alpha = 0.35f)
            }
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("hud_reload_button"),
                    shape = CircleShape,
                    color = when {
                        state.isReloading -> SlateObsidian.copy(alpha = 0.90f)
                        state.currentAmmo == 0 && hudControlsActive -> TerracottaAccent.copy(alpha = 0.88f)
                        canReload -> SlateObsidian.copy(alpha = 0.86f)
                        else -> SlateObsidian.copy(alpha = 0.56f)
                    },
                    border = BorderStroke(
                        width = if (canReload || state.isReloading) 2.dp else 1.2.dp,
                        color = reloadBorderColor,
                    ),
                    shadowElevation = if (canReload || state.isReloading) 6.dp else 2.dp,
                ) {
                    IconButton(
                        onClick = onReloadClick,
                        enabled = canReload,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.hud_reload),
                                tint = when {
                                    state.isReloading -> OasisTeal
                                    canReload -> SandstoneCream
                                    else -> SandstoneCream.copy(alpha = 0.42f)
                                },
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.hud_reload_short),
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    state.isReloading -> OasisTeal
                                    canReload -> SandstoneCream
                                    else -> SandstoneCream.copy(alpha = 0.42f)
                                },
                            )
                        }
                    }
                }
                if (state.isReloading) {
                    CircularProgressIndicator(
                        progress = { state.reloadProgress },
                        modifier = Modifier.fillMaxSize(),
                        color = OasisTeal,
                        trackColor = Color.Transparent,
                        strokeWidth = 3.dp,
                    )
                }
            }

            val fireReady = hudControlsActive && !state.isReloading
            Surface(
                modifier = Modifier
                    .size(68.dp)
                    .testTag("hud_fire_button"),
                shape = CircleShape,
                color = when {
                    !fireReady -> SlateObsidian.copy(alpha = 0.65f)
                    state.currentAmmo == 0 -> SlateObsidian.copy(alpha = 0.85f)
                    else -> TerracottaAccent
                },
                border = BorderStroke(
                    width = if (fireReady) 2.5.dp else 1.2.dp,
                    color = when {
                        state.isReloading -> OasisTeal.copy(alpha = 0.65f)
                        state.currentAmmo == 0 -> TerracottaAccent
                        fireReady -> SandstoneGold
                        else -> SandstoneGold.copy(alpha = 0.35f)
                    },
                ),
                shadowElevation = if (fireReady && state.currentAmmo > 0) 8.dp else 2.dp,
            ) {
                IconButton(
                    onClick = onFireClick,
                    enabled = fireReady,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.GpsFixed,
                            contentDescription = stringResource(R.string.hud_fire),
                            tint = when {
                                state.isReloading -> OasisTeal.copy(alpha = 0.7f)
                                fireReady -> SandstoneCream
                                else -> SandstoneCream.copy(alpha = 0.48f)
                            },
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = if (state.currentAmmo == 0 && !state.isReloading) {
                                stringResource(R.string.hud_reload_short)
                            } else {
                                stringResource(R.string.hud_fire_short)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                state.isReloading -> OasisTeal.copy(alpha = 0.7f)
                                fireReady -> SandstoneCream
                                else -> SandstoneCream.copy(alpha = 0.48f)
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Top-left visual status panel showing live schematic badges and status readouts for the
 * currently equipped mechanical arm attachment and heavy armor plating.
 */
@Composable
fun EquippedModulesStatusPanel(
    loadout: MechLoadout,
    modifier: Modifier = Modifier,
) {
    val armAccent = when (loadout.armAttachment) {
        ArmAttachment.ROTARY_AUTOCANNON -> SandstoneGold
        ArmAttachment.TWIN_PLASMA_LANCE -> OasisTealLight
        ArmAttachment.HEAVY_SIEGE_GAUNTLET -> TerracottaAccent
    }
    val armorAccent = when (loadout.armorPlating) {
        ArmorPlating.STANDARD_CHASSIS -> SandstoneGold
        ArmorPlating.REINFORCED_BULWARK -> OasisTeal
        ArmorPlating.JUGGERNAUT_SIEGE -> TerracottaAccent
    }
    val panelCd = stringResource(R.string.hud_modules_panel_cd)

    Surface(
        modifier = modifier
            .testTag("hud_modules_status_panel")
            .semantics(mergeDescendants = false) { contentDescription = panelCd },
        shape = RoundedCornerShape(13.dp),
        color = SlateObsidian.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, SlateBorder.copy(alpha = 0.88f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Equipped Arm Attachment module visual indicator
            Row(
                modifier = Modifier
                    .testTag("hud_status_arm_module")
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, armAccent.copy(alpha = 0.65f)),
                ) {
                    ArmModuleSchematicIcon(
                        attachment = loadout.armAttachment,
                        accentColor = armAccent,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(22.dp),
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.hud_module_arm_slot),
                        style = MaterialTheme.typography.labelSmall,
                        color = armAccent,
                    )
                    Text(
                        text = stringResource(loadout.armAttachment.shortLabelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = SandstoneCream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(26.dp)
                    .background(SlateBorder.copy(alpha = 0.7f)),
            )

            // Equipped Armor Plating module visual indicator + Tier bars
            Row(
                modifier = Modifier
                    .testTag("hud_status_armor_module")
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, armorAccent.copy(alpha = 0.65f)),
                ) {
                    ArmorModuleSchematicIcon(
                        plating = loadout.armorPlating,
                        accentColor = armorAccent,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(22.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.hud_module_armor_slot),
                            style = MaterialTheme.typography.labelSmall,
                            color = armorAccent,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (tier in 1..3) {
                                Box(
                                    modifier = Modifier
                                        .width(6.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(1.5.dp))
                                        .background(
                                            if (tier <= loadout.armorPlating.tierLevel) {
                                                armorAccent
                                            } else {
                                                SlateSurface
                                            },
                                        ),
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(loadout.armorPlating.shortLabelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = SandstoneCream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Clean Pause overlay with Resume, Modular Garage (between sessions), Lobby, Settings, and Return to Spawn actions.
 */
@Composable
fun PauseOverlay(
    onResume: () -> Unit,
    onOpenGarage: () -> Unit,
    onReturnToLobby: () -> Unit,
    onOpenSettings: () -> Unit,
    onResetPlayer: () -> Unit,
) {
    BackHandler(onBack = onResume)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .testTag("pause_overlay"),
            shape = RoundedCornerShape(24.dp),
            color = SlateSurface,
            border = BorderStroke(1.5.dp, SandstoneGold.copy(alpha = 0.55f)),
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.hud_paused_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = SandstoneCream,
                )
                Text(
                    text = stringResource(R.string.hud_paused_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth().testTag("pause_resume_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SandstoneGold,
                        contentColor = SlateObsidian,
                    ),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.hud_resume),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                OutlinedButton(
                    onClick = onOpenGarage,
                    modifier = Modifier.fillMaxWidth().testTag("pause_garage_button"),
                    border = BorderStroke(1.2.dp, OasisTeal),
                ) {
                    Icon(Icons.Filled.Build, contentDescription = null, tint = OasisTealLight)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.hud_open_garage),
                        style = MaterialTheme.typography.titleSmall,
                        color = SandstoneCream,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onReturnToLobby,
                        modifier = Modifier.weight(1f).testTag("pause_lobby_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Outlined.Home, contentDescription = null, tint = SandstoneCream)
                        Spacer(modifier = Modifier.size(5.dp))
                        Text(
                            text = stringResource(R.string.hud_return_lobby),
                            style = MaterialTheme.typography.labelLarge,
                            color = SandstoneCream,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f).testTag("pause_settings_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, tint = SandstoneCream)
                        Spacer(modifier = Modifier.size(5.dp))
                        Text(
                            text = stringResource(R.string.hud_settings),
                            style = MaterialTheme.typography.labelLarge,
                            color = SandstoneCream,
                            maxLines = 1,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onResetPlayer,
                    modifier = Modifier.fillMaxWidth().testTag("pause_reset_button"),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = SandstoneCream)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = stringResource(R.string.hud_reset_player),
                        style = MaterialTheme.typography.titleSmall,
                        color = SandstoneCream,
                    )
                }
            }
        }
    }
}

/**
 * Discovery card revealed when inspecting the optional Sun-Dial Survey Cairn.
 */
@Composable
fun DiscoveryDialog(
    onAcknowledge: () -> Unit,
) {
    BackHandler(onBack = onAcknowledge)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(onClick = onAcknowledge)
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 400.dp)
                .clickable(enabled = false, onClick = {})
                .testTag("discovery_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = SlateSurface,
            border = BorderStroke(1.5.dp, SandstoneGold),
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = SandstoneGold.copy(alpha = 0.2f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = SandstoneGold,
                            modifier = Modifier.padding(10.dp).size(24.dp),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.discovery_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = SandstoneCream,
                        )
                        Text(
                            text = stringResource(R.string.discovery_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = OasisTeal,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.discovery_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SlateObsidian,
                    border = BorderStroke(1.dp, SandstoneGold.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = stringResource(R.string.discovery_reward),
                        style = MaterialTheme.typography.labelMedium,
                        color = SandstoneGold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAcknowledge,
                    modifier = Modifier.fillMaxWidth().testTag("discovery_acknowledge_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SandstoneGold,
                        contentColor = SlateObsidian,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.discovery_acknowledge),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        }
    }
}
