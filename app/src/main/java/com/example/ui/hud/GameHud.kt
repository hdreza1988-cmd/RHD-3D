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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.GameUiState
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.MechLoadout
import com.example.game.world.DesertWorld
import com.example.ui.components.ArmModuleSchematicIcon
import com.example.ui.components.ArmorModuleSchematicIcon
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.tacticalElevatedBrush
import com.example.ui.components.tacticalPanelBrush
import com.example.ui.components.topSpecularSheen
import com.example.ui.controls.VirtualJoystick
import com.example.ui.minimap.MinimapWidget
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.OasisTeal
import com.example.ui.theme.OasisTealDeep
import com.example.ui.theme.OasisTealLight
import com.example.ui.theme.SandstoneCream
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TerracottaAccent
import com.example.ui.theme.TerracottaDeep
import com.example.ui.theme.TerracottaLight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

/**
 * Clean, icon-first sandbox HUD overlay responsive across small and large landscape screens.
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
    val hudControlsActive = !state.isPaused &&
        !state.isSettingsOpen &&
        !state.isLoadoutOpen &&
        !state.isFullMapOpen &&
        !state.isDiscoveryDialogOpen

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        val compact = maxHeight < 380.dp || maxWidth < 700.dp
        val edgePadH = if (compact) 10.dp else 14.dp
        val edgePadV = if (compact) 8.dp else 12.dp
        val mapSize = if (compact) 82.dp else 98.dp
        val joystickSize = if (compact) 100.dp else 116.dp

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = edgePadH, vertical = edgePadV),
        ) {
            // --- TOP-LEFT: Compact Glass Telemetry + Ammo + Equipped Modules Icon Strip ---
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Compact Coordinates + Heading Chip
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        shadowElevation = 4.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .background(tacticalPanelBrush(0.88f))
                                .topSpecularSheen()
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Explore,
                                contentDescription = null,
                                tint = IndustrialYellowBright,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "${state.playerX.roundToInt()},${(-state.playerY).roundToInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                maxLines = 1,
                            )
                            Text(
                                text = state.facing8.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = IndustrialYellowBright,
                                maxLines = 1,
                            )
                        }
                    }

                    // Compact Numeric Ammo Counter + Micro Pip Bar
                    val isLowAmmo = state.currentAmmo <= 3 && !state.isReloading
                    val ammoAccent = when {
                        state.isReloading -> IndustrialCyan
                        state.currentAmmo == 0 || isLowAmmo -> TerracottaAccent
                        else -> IndustrialYellowBright
                    }
                    Surface(
                        modifier = Modifier.testTag("hud_ammo_counter"),
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, ammoAccent.copy(alpha = 0.72f)),
                        shadowElevation = 4.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .background(tacticalPanelBrush(0.90f))
                                .topSpecularSheen(color = ammoAccent.copy(alpha = 0.35f))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "${state.currentAmmo}/${state.magazineCapacity}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = ammoAccent,
                                maxLines = 1,
                            )
                            if (state.isReloading) {
                                LinearProgressIndicator(
                                    progress = { state.reloadProgress },
                                    modifier = Modifier
                                        .width(58.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = IndustrialCyan,
                                    trackColor = CharcoalElevated,
                                )
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    for (i in 0 until state.magazineCapacity) {
                                        val filled = i < state.currentAmmo
                                        Box(
                                            modifier = Modifier
                                                .size(width = 4.dp, height = 4.dp)
                                                .clip(RoundedCornerShape(1.dp))
                                                .background(
                                                    when {
                                                        !filled -> CharcoalElevated
                                                        isLowAmmo -> TerracottaAccent
                                                        else -> IndustrialYellow
                                                    },
                                                ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EquippedModulesStatusPanel(loadout = state.mechLoadout)

                    AnimatedVisibility(visible = state.hasDiscoveredCairn) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, IndustrialYellow.copy(alpha = 0.78f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(tacticalPanelBrush(0.88f))
                                    .padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = stringResource(R.string.hud_discovered),
                                    tint = IndustrialYellowBright,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "1/1",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = IndustrialYellowBright,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // --- TOP-RIGHT: Icon Utility Buttons + Compact Minimap ---
            Row(
                modifier = Modifier.align(Alignment.TopEnd),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    IndustrialIconButton(
                        onClick = onLoadoutClick,
                        label = stringResource(R.string.hud_loadout),
                        icon = Icons.Filled.Build,
                        containerColor = CharcoalPanel.copy(alpha = 0.88f),
                        contentColor = IndustrialYellowBright,
                        borderColor = IndustrialCyan.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(24.dp),
                        tag = "hud_loadout_button",
                    )
                    IndustrialIconButton(
                        onClick = onSettingsClick,
                        label = stringResource(R.string.hud_settings),
                        icon = Icons.Filled.Settings,
                        containerColor = CharcoalPanel.copy(alpha = 0.88f),
                        contentColor = TextPrimary,
                        borderColor = CharcoalBorder,
                        shape = RoundedCornerShape(24.dp),
                        tag = "hud_settings_button",
                    )
                    IndustrialIconButton(
                        onClick = onPauseClick,
                        label = stringResource(if (state.isPaused) R.string.hud_resume else R.string.hud_pause),
                        icon = if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                        containerColor = CharcoalPanel.copy(alpha = 0.88f),
                        contentColor = IndustrialYellowBright,
                        borderColor = IndustrialYellow.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(24.dp),
                        tag = "hud_pause_button",
                    )
                }

                MinimapWidget(
                    world = world,
                    playerX = state.playerX,
                    playerY = state.playerY,
                    facingAngleRad = state.facingAngleRad,
                    hasDiscoveredCairn = state.hasDiscoveredCairn,
                    onClick = onMinimapClick,
                    size = mapSize,
                )
            }

            // --- BOTTOM-LEFT: Responsive Virtual Joystick ---
            VirtualJoystick(
                onInputChanged = onJoystickChange,
                enabled = hudControlsActive,
                size = joystickSize,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(bottom = 2.dp, start = 4.dp),
            )

            // --- BOTTOM-RIGHT: Icon-First Circular Combat/Interact Buttons ---
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(bottom = if (compact) 6.dp else 12.dp, end = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
            ) {
                // Interact Button (icon-only, glows brightly when in range)
                val interactBtnSize = if (compact) 52.dp else 58.dp
                val interactBrush = if (state.canInteract) {
                    if (state.hasDiscoveredCairn) {
                        Brush.radialGradient(listOf(IndustrialYellowBright, IndustrialYellow))
                    } else {
                        Brush.radialGradient(listOf(OasisTealLight, OasisTeal, OasisTealDeep))
                    }
                } else {
                    Brush.verticalGradient(listOf(CharcoalElevated.copy(alpha = 0.64f), CharcoalPanel.copy(alpha = 0.58f)))
                }
                Surface(
                    modifier = Modifier
                        .size(interactBtnSize)
                        .testTag("hud_interact_button"),
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(
                        width = if (state.canInteract) 2.2.dp else 1.dp,
                        color = if (state.canInteract) SandstoneCream else CharcoalBorder,
                    ),
                    shadowElevation = if (state.canInteract) 10.dp else 2.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(interactBrush),
                    ) {
                        IconButton(
                            onClick = onInteractClick,
                            enabled = state.canInteract && hudControlsActive,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = stringResource(R.string.hud_interact),
                                tint = if (state.canInteract) SlateObsidian else TextSecondary.copy(alpha = 0.45f),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }

                // Reload Button with circular progress ring
                val reloadBtnSize = if (compact) 48.dp else 54.dp
                val canReload = hudControlsActive && !state.isReloading && state.currentAmmo < state.magazineCapacity
                val reloadBorderColor = when {
                    state.isReloading -> IndustrialCyan
                    state.currentAmmo == 0 && hudControlsActive -> TerracottaAccent
                    canReload -> IndustrialYellow
                    else -> CharcoalBorder
                }
                val reloadBrush = when {
                    state.currentAmmo == 0 && hudControlsActive -> Brush.radialGradient(listOf(TerracottaLight, TerracottaDeep))
                    canReload || state.isReloading -> tacticalElevatedBrush(0.92f)
                    else -> tacticalPanelBrush(0.58f)
                }
                Box(
                    modifier = Modifier.size(reloadBtnSize),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("hud_reload_button"),
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(
                            width = if (canReload || state.isReloading) 2.dp else 1.dp,
                            color = reloadBorderColor,
                        ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(reloadBrush),
                        ) {
                            IconButton(
                                onClick = onReloadClick,
                                enabled = canReload,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.hud_reload),
                                    tint = when {
                                        state.isReloading -> IndustrialCyan
                                        canReload -> TextPrimary
                                        else -> TextSecondary.copy(alpha = 0.42f)
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                    if (state.isReloading) {
                        CircularProgressIndicator(
                            progress = { state.reloadProgress },
                            modifier = Modifier.fillMaxSize(),
                            color = IndustrialCyan,
                            trackColor = Color.Transparent,
                            strokeWidth = 3.dp,
                        )
                    }
                }

                // Fire Button (radiant terracotta-amber circle when live)
                val fireBtnSize = if (compact) 60.dp else 68.dp
                val fireReady = hudControlsActive && !state.isReloading
                val fireBrush = when {
                    !fireReady -> tacticalPanelBrush(0.60f)
                    state.currentAmmo == 0 -> tacticalElevatedBrush(0.90f)
                    else -> Brush.radialGradient(listOf(TerracottaLight, TerracottaAccent, TerracottaDeep))
                }
                Surface(
                    modifier = Modifier
                        .size(fireBtnSize)
                        .testTag("hud_fire_button"),
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(
                        width = if (fireReady) 2.4.dp else 1.2.dp,
                        color = when {
                            state.isReloading -> IndustrialCyan.copy(alpha = 0.65f)
                            state.currentAmmo == 0 -> TerracottaAccent
                            fireReady -> IndustrialYellowBright
                            else -> CharcoalBorder
                        },
                    ),
                    shadowElevation = if (fireReady && state.currentAmmo > 0) 10.dp else 2.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(fireBrush),
                    ) {
                        IconButton(
                            onClick = onFireClick,
                            enabled = fireReady,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Icon(
                                imageVector = if (state.currentAmmo == 0 && !state.isReloading) Icons.Filled.Refresh else Icons.Filled.GpsFixed,
                                contentDescription = stringResource(R.string.hud_fire),
                                tint = when {
                                    state.isReloading -> IndustrialCyan.copy(alpha = 0.7f)
                                    fireReady -> SandstoneCream
                                    else -> TextSecondary.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact icon-only module status strip showing active Arm & Armor schematics + armor tier pips.
 * Full module names remain exposed through accessibility semantics for TalkBack and tests.
 */
@Composable
fun EquippedModulesStatusPanel(
    loadout: MechLoadout,
    modifier: Modifier = Modifier,
) {
    val armAccent = when (loadout.armAttachment) {
        ArmAttachment.ROTARY_AUTOCANNON -> IndustrialYellowBright
        ArmAttachment.TWIN_PLASMA_LANCE -> IndustrialCyan
        ArmAttachment.HEAVY_SIEGE_GAUNTLET -> TerracottaAccent
    }
    val armorAccent = when (loadout.armorPlating) {
        ArmorPlating.STANDARD_CHASSIS -> IndustrialYellow
        ArmorPlating.REINFORCED_BULWARK -> IndustrialCyan
        ArmorPlating.JUGGERNAUT_SIEGE -> TerracottaAccent
    }
    val armLabel = stringResource(loadout.armAttachment.shortLabelRes)
    val armorLabel = stringResource(loadout.armorPlating.shortLabelRes)
    val panelCd = stringResource(R.string.hud_modules_panel_cd)

    Surface(
        modifier = modifier
            .testTag("hud_modules_status_panel")
            .semantics(mergeDescendants = false) { contentDescription = panelCd },
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, CharcoalBorder),
    ) {
        Row(
            modifier = Modifier
                .background(tacticalPanelBrush(0.88f))
                .topSpecularSheen()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .testTag("hud_status_arm_module")
                    .semantics(mergeDescendants = true) { contentDescription = armLabel }
                    .background(CharcoalElevated, RoundedCornerShape(6.dp))
                    .padding(4.dp),
            ) {
                ArmModuleSchematicIcon(
                    attachment = loadout.armAttachment,
                    accentColor = armAccent,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(CharcoalBorder),
            )

            Row(
                modifier = Modifier
                    .testTag("hud_status_armor_module")
                    .semantics(mergeDescendants = true) { contentDescription = armorLabel }
                    .background(CharcoalElevated, RoundedCornerShape(6.dp))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ArmorModuleSchematicIcon(
                    plating = loadout.armorPlating,
                    accentColor = armorAccent,
                    modifier = Modifier.size(20.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (tier in 3 downTo 1) {
                        Box(
                            modifier = Modifier
                                .size(width = 5.dp, height = 3.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(
                                    if (tier <= loadout.armorPlating.tierLevel) armorAccent else CharcoalBorder,
                                ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact, icon-first Pause overlay.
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
            .background(Color.Black.copy(alpha = 0.65f))
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .testTag("pause_overlay"),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, IndustrialYellow.copy(alpha = 0.72f)),
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier
                    .background(tacticalPanelBrush())
                    .topSpecularSheen(color = IndustrialYellow.copy(alpha = 0.42f))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Pause,
                    contentDescription = stringResource(R.string.hud_paused_title),
                    tint = IndustrialYellowBright,
                    modifier = Modifier.size(28.dp),
                )

                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pause_resume_button"),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IndustrialYellow,
                        contentColor = SlateObsidian,
                    ),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    IndustrialIconButton(
                        onClick = onOpenGarage,
                        label = stringResource(R.string.hud_open_garage),
                        icon = Icons.Filled.Build,
                        borderColor = IndustrialCyan.copy(alpha = 0.7f),
                        contentColor = IndustrialCyan,
                        touchSize = 52.dp,
                        iconSize = 22.dp,
                        tag = "pause_garage_button",
                        modifier = Modifier.weight(1f),
                    )
                    IndustrialIconButton(
                        onClick = onReturnToLobby,
                        label = stringResource(R.string.hud_return_lobby),
                        icon = Icons.Outlined.Home,
                        contentColor = TextPrimary,
                        touchSize = 52.dp,
                        iconSize = 22.dp,
                        tag = "pause_lobby_button",
                        modifier = Modifier.weight(1f),
                    )
                    IndustrialIconButton(
                        onClick = onOpenSettings,
                        label = stringResource(R.string.hud_settings),
                        icon = Icons.Filled.Settings,
                        contentColor = TextPrimary,
                        touchSize = 52.dp,
                        iconSize = 22.dp,
                        tag = "pause_settings_button",
                        modifier = Modifier.weight(1f),
                    )
                    IndustrialIconButton(
                        onClick = onResetPlayer,
                        label = stringResource(R.string.hud_reset_player),
                        icon = Icons.Filled.Refresh,
                        contentColor = IndustrialYellowBright,
                        touchSize = 52.dp,
                        iconSize = 22.dp,
                        tag = "pause_reset_button",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * Clean, scrollable Discovery dialog revealed when inspecting the Sun-Dial Survey Cairn.
 */
@Composable
fun DiscoveryDialog(
    onAcknowledge: () -> Unit,
) {
    BackHandler(onBack = onAcknowledge)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(onClick = onAcknowledge)
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .clickable(enabled = false, onClick = {})
                .testTag("discovery_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, IndustrialYellow),
            shadowElevation = 14.dp,
        ) {
            Column(
                modifier = Modifier
                    .background(tacticalPanelBrush())
                    .topSpecularSheen(color = IndustrialYellow.copy(alpha = 0.45f))
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = IndustrialYellow.copy(alpha = 0.18f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = IndustrialYellowBright,
                        modifier = Modifier.padding(10.dp).size(26.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.discovery_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SlateSurface,
                    border = BorderStroke(1.dp, IndustrialYellow.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = stringResource(R.string.discovery_reward),
                        style = MaterialTheme.typography.labelSmall,
                        color = IndustrialYellowBright,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Button(
                    onClick = onAcknowledge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("discovery_acknowledge_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IndustrialYellow,
                        contentColor = SlateObsidian,
                    ),
                ) {
                    Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.discovery_acknowledge), modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}
