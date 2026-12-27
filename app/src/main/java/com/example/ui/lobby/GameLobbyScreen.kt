package com.example.ui.lobby

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Speed
import com.example.game.GarageTab
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.InventoryCategory
import com.example.game.equipment.InventoryFilter
import com.example.game.equipment.InventorySortOption
import com.example.ui.components.EquipmentSlotIcon
import com.example.ui.components.PulsingStatusBeacon
import com.example.ui.components.pulsingBorderGlow
import com.example.ui.garage.GarageEquipmentTab
import com.example.ui.garage.GarageInventoryTab
import com.example.ui.garage.GarageForgeTab
import com.example.ui.garage.rarityColor
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameSessionStage
import com.example.game.GameUiState
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.MechLoadout
import com.example.game.render.DayPhase
import com.example.ui.components.ArmModuleSchematicIcon
import com.example.ui.components.ArmorModuleSchematicIcon
import com.example.ui.theme.OasisTeal
import com.example.ui.theme.OasisTealLight
import com.example.ui.theme.OutpostBorder
import com.example.ui.theme.OutpostCardBg
import com.example.ui.theme.OutpostCyanBg
import com.example.ui.theme.OutpostPanelBg
import com.example.ui.theme.OutpostSegmentBg
import com.example.ui.theme.SandstoneCream
import com.example.ui.theme.SandstoneGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalAmberBright
import com.example.ui.theme.TacticalAmberDim
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TerracottaAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI

/**
 * Integrated Desert Outpost Command Lobby & Modular Garage host.
 * Matches the full-bleed tactical desert base layout with floating dark translucent HUD
 * corner panels in Lobby mode and transitions smoothly into the Modular Garage rigging bay.
 */
@Composable
fun HangarLobbyAndGarageScreen(
    uiState: GameUiState,
    onDeploySandbox: (Boolean) -> Unit,
    onOpenGarage: () -> Unit,
    onBackToLobby: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectArmAttachment: (ArmAttachment) -> Unit,
    onSelectArmorPlating: (ArmorPlating) -> Unit,
    onSelectGarageTab: (GarageTab) -> Unit,
    onSelectEquipmentSlot: (EquipmentSlot) -> Unit,
    onPreviewEquipmentCandidate: (com.example.game.equipment.EquipmentInstance) -> Unit,
    onConfirmPreviewEquip: () -> Unit,
    onUnequipEquipmentSlot: (EquipmentSlot) -> Unit,
    onCraftFreeVariant: (EquipmentSlot, EquipmentSet, EquipmentRarity, String) -> Unit,
    onApplySetPreset: (EquipmentSet, EquipmentRarity) -> Unit,
    onUpgradeEquipmentFree: (String) -> Unit,
    onToggleEquipmentLock: (String) -> Unit,
    onSalvageEquipmentItem: (String) -> Unit,
    onSelectForgeUpgradeTarget: (String?) -> Unit,
    onToggleForgeCombineSelection: (String) -> Unit,
    onClearForgeCombineSelection: () -> Unit,
    onExecuteForgeCombine: () -> Unit,
    onSelectInventoryCategory: (InventoryCategory) -> Unit,
    onUpdateInventoryFilter: (InventoryFilter) -> Unit,
    onUpdateInventorySort: (InventorySortOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isGarage = uiState.sessionStage == GameSessionStage.GARAGE
    if (isGarage) {
        BackHandler(onBack = onBackToLobby)
    }

    var turntableAngleRad by remember { mutableFloatStateOf(2.15f) }
    val zoomTarget = if (isGarage) 1.06f else 1.00f
    val animatedZoom by animateFloatAsState(targetValue = zoomTarget, label = "outpost_zoom")

    AnimatedContent(
        targetState = isGarage,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        modifier = modifier.fillMaxSize(),
        label = "outpost_lobby_garage_switch",
    ) { garageActive ->
        if (!garageActive) {
            DesertOutpostLobbyView(
                uiState = uiState,
                turntableAngleRad = turntableAngleRad,
                zoomMultiplier = animatedZoom,
                onRotateDelta = { delta -> turntableAngleRad = wrapAngle(turntableAngleRad + delta) },
                onStepRotateRight = { turntableAngleRad = wrapAngle(turntableAngleRad + (PI.toFloat() / 4f)) },
                onDeployResume = { onDeploySandbox(false) },
                onDeployRestart = { onDeploySandbox(true) },
                onOpenGarage = onOpenGarage,
                onOpenMap = onOpenMap,
                onOpenSettings = onOpenSettings,
                onSelectArmAttachment = onSelectArmAttachment,
            )
        } else {
            ModularGarageView(
                uiState = uiState,
                turntableAngleRad = turntableAngleRad,
                zoomMultiplier = animatedZoom,
                onRotateDelta = { delta -> turntableAngleRad = wrapAngle(turntableAngleRad + delta) },
                onStepRotateLeft = { turntableAngleRad = wrapAngle(turntableAngleRad - (PI.toFloat() / 4f)) },
                onStepRotateRight = { turntableAngleRad = wrapAngle(turntableAngleRad + (PI.toFloat() / 4f)) },
                onBackToLobby = onBackToLobby,
                onOpenMap = onOpenMap,
                onOpenSettings = onOpenSettings,
                onSelectArmAttachment = onSelectArmAttachment,
                onSelectArmorPlating = onSelectArmorPlating,
                onDeploySandbox = { onDeploySandbox(false) },
                onSelectGarageTab = onSelectGarageTab,
                onSelectEquipmentSlot = onSelectEquipmentSlot,
                onPreviewEquipmentCandidate = onPreviewEquipmentCandidate,
                onConfirmPreviewEquip = onConfirmPreviewEquip,
                onUnequipEquipmentSlot = onUnequipEquipmentSlot,
                onCraftFreeVariant = onCraftFreeVariant,
                onApplySetPreset = onApplySetPreset,
                onUpgradeEquipmentFree = onUpgradeEquipmentFree,
                onToggleEquipmentLock = onToggleEquipmentLock,
                onSalvageEquipmentItem = onSalvageEquipmentItem,
                onSelectForgeUpgradeTarget = onSelectForgeUpgradeTarget,
                onToggleForgeCombineSelection = onToggleForgeCombineSelection,
                onClearForgeCombineSelection = onClearForgeCombineSelection,
                onExecuteForgeCombine = onExecuteForgeCombine,
                onSelectInventoryCategory = onSelectInventoryCategory,
                onUpdateInventoryFilter = onUpdateInventoryFilter,
                onUpdateInventorySort = onUpdateInventorySort,
            )
        }
    }
}

/**
 * Full-bleed Desert Outpost Command Lobby styled with corner-anchored dark obsidian & amber
 * tactical panels over the sweeping aerial desert compound and live 3D mech diorama.
 */
@Composable
private fun DesertOutpostLobbyView(
    uiState: GameUiState,
    turntableAngleRad: Float,
    zoomMultiplier: Float,
    onRotateDelta: (Float) -> Unit,
    onStepRotateRight: () -> Unit,
    onDeployResume: () -> Unit,
    onDeployRestart: () -> Unit,
    onOpenGarage: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectArmAttachment: (ArmAttachment) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("game_lobby_screen"),
    ) {
        // Full-bleed aerial 2.5D Desert Military Outpost + Live Mech inside fortified pit
        MechHangarCanvas(
            loadout = uiState.mechLoadout,
            facingAngleRad = turntableAngleRad,
            onRotateDelta = onRotateDelta,
            zoomMultiplier = zoomMultiplier,
            fullOutpostView = true,
            modifier = Modifier
                .fillMaxSize()
                .testTag("mech_hangar_canvas"),
        )

        // Screen-space tactical overlay matching the 4-corner floating hierarchy
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            // --- TOP-LEFT: Tactical Brand Header ("TACTICAL ACTION WARFARE / RHD / DESERT OUTPOST") ---
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(2.5.dp)
                            .background(TacticalAmber),
                    )
                    Text(
                        text = stringResource(R.string.lobby_eyebrow),
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = TacticalAmberBright,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.lobby_brand_short),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 34.sp,
                            lineHeight = 36.sp,
                            letterSpacing = 1.2.sp,
                        ),
                        color = TextPrimary,
                    )

                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = OutpostPanelBg.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, TacticalAmber.copy(alpha = 0.65f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(TacticalAmber),
                            )
                            Text(
                                text = stringResource(R.string.lobby_outpost_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = TacticalAmberBright,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = OutpostCyanBg.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.70f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Science,
                                contentDescription = null,
                                tint = TacticalCyan,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.lobby_lab_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = TacticalCyan,
                            )
                        }
                    }
                }

                Text(
                    text = "v${uiState.gameVersionName}  •  ${formatDayPhase(uiState.dayPhase)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary.copy(alpha = 0.85f),
                )
            }

            // --- TOP-RIGHT: Floating Status Capsule (Live Rig, Cairn Progress & Module Readout) ---
            Surface(
                onClick = onOpenGarage,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .heightIn(min = 48.dp)
                    .testTag("lobby_equipped_summary"),
                shape = RoundedCornerShape(12.dp),
                color = OutpostPanelBg.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, OutpostBorder),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Science,
                            contentDescription = null,
                            tint = TacticalCyan,
                            modifier = Modifier.size(15.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.lobby_status_mode),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = TacticalCyan,
                            )
                            Text(
                                text = stringResource(
                                    if (uiState.hasDiscoveredCairn) {
                                        R.string.lobby_cairn_done
                                    } else {
                                        R.string.lobby_cairn_pending
                                    },
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(OutpostBorder),
                    )

                    // Active Arm Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ArmModuleSchematicIcon(
                            attachment = uiState.mechLoadout.armAttachment,
                            accentColor = TacticalAmberBright,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(uiState.mechLoadout.armAttachment.shortLabelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = TacticalAmberBright,
                            maxLines = 1,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(OutpostBorder),
                    )

                    // Active Armor Class Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ArmorModuleSchematicIcon(
                            plating = uiState.mechLoadout.armorPlating,
                            accentColor = TacticalCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(uiState.mechLoadout.armorPlating.shortLabelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = TacticalCyan,
                            maxLines = 1,
                        )
                    }
                }
            }

            // --- BOTTOM-LEFT: 5-Slot Tactical Dock (Command, Garage, Map, Settings, Rotate Rig) ---
            Surface(
                modifier = Modifier.align(Alignment.BottomStart),
                shape = RoundedCornerShape(14.dp),
                color = OutpostPanelBg.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, OutpostBorder),
                shadowElevation = 8.dp,
            ) {
                Row(
                    modifier = Modifier.padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LobbyDockIconButton(
                        icon = Icons.Filled.MilitaryTech,
                        contentDescription = stringResource(R.string.lobby_dock_command),
                        selected = true,
                        tag = "lobby_dock_command",
                        onClick = {},
                    )
                    LobbyDockIconButton(
                        icon = Icons.Filled.Build,
                        contentDescription = stringResource(R.string.lobby_dock_garage),
                        selected = false,
                        tag = "lobby_dock_garage",
                        onClick = onOpenGarage,
                    )
                    LobbyDockIconButton(
                        icon = Icons.Filled.Map,
                        contentDescription = stringResource(R.string.lobby_dock_map),
                        selected = false,
                        tag = "lobby_map_button",
                        onClick = onOpenMap,
                    )
                    LobbyDockIconButton(
                        icon = Icons.Filled.Tune,
                        contentDescription = stringResource(R.string.lobby_dock_settings),
                        selected = false,
                        tag = "lobby_settings_button",
                        onClick = onOpenSettings,
                    )
                    LobbyDockIconButton(
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        contentDescription = stringResource(R.string.lobby_dock_rotate),
                        selected = false,
                        tag = "hangar_rotate_right_button",
                        onClick = onStepRotateRight,
                    )
                }
            }

            // --- BOTTOM-RIGHT: Combat Operations Card (Header, 3-Slot Arm Quick-Select, DEPLOY + GARAGE) ---
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .widthIn(min = 320.dp, max = 385.dp),
                shape = RoundedCornerShape(16.dp),
                color = OutpostPanelBg.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, OutpostBorder),
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Card Header Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.lobby_operations_title),
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp),
                            color = TextSecondary,
                        )
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = TacticalAmberDim.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, TacticalAmber.copy(alpha = 0.55f)),
                        ) {
                            Text(
                                text = stringResource(
                                    if (uiState.hasActiveSandboxSession) {
                                        R.string.lobby_stage_paused
                                    } else {
                                        R.string.lobby_stage_badge
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = TacticalAmberBright,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }

                    // 3-Segment Quick Arm Module Selector (mirrors reference segmented bar)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = OutpostSegmentBg,
                        border = BorderStroke(1.dp, OutpostBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            ArmAttachment.entries.forEach { arm ->
                                val selected = uiState.mechLoadout.armAttachment == arm
                                val shortSegmentLabel = stringResource(
                                    when (arm) {
                                        ArmAttachment.ROTARY_AUTOCANNON -> R.string.lobby_quick_arm_autocannon
                                        ArmAttachment.TWIN_PLASMA_LANCE -> R.string.lobby_quick_arm_plasma
                                        ArmAttachment.HEAVY_SIEGE_GAUNTLET -> R.string.lobby_quick_arm_siege
                                    },
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (selected) {
                                                TacticalAmberDim.copy(alpha = 0.38f)
                                            } else {
                                                Color.Transparent
                                            },
                                        )
                                        .clickable(onClick = { onSelectArmAttachment(arm) })
                                        .testTag("lobby_quick_arm_${arm.name.lowercase()}"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Surface(
                                        modifier = Modifier.fillMaxSize(),
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Transparent,
                                        border = if (selected) {
                                            BorderStroke(1.4.dp, TacticalAmber)
                                        } else {
                                            null
                                        },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = shortSegmentLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    letterSpacing = 0.7.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                                color = if (selected) TacticalAmberBright else TextMuted,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom Action Buttons: Amber DEPLOY CTA + GARAGE (+ Restart Patrol when paused)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onDeployResume,
                            modifier = Modifier
                                .weight(1.15f)
                                .height(48.dp)
                                .testTag("lobby_deploy_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TacticalAmber,
                                contentColor = SlateObsidian,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(
                                    if (uiState.hasActiveSandboxSession) {
                                        R.string.lobby_deploy_resume
                                    } else {
                                        R.string.lobby_deploy_new
                                    },
                                ),
                                style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 0.8.sp),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }

                        if (uiState.hasActiveSandboxSession) {
                            OutlinedButton(
                                onClick = onDeployRestart,
                                modifier = Modifier
                                    .widthIn(min = 48.dp)
                                    .height(48.dp)
                                    .testTag("lobby_restart_patrol_button"),
                                border = BorderStroke(1.dp, OutpostBorder),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.lobby_deploy_fresh),
                                    tint = TextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenGarage,
                            modifier = Modifier
                                .weight(0.95f)
                                .height(48.dp)
                                .testTag("lobby_garage_button"),
                            border = BorderStroke(1.2.dp, TacticalAmber.copy(alpha = 0.65f)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = null,
                                tint = TacticalAmberBright,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.lobby_open_garage),
                                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.7.sp),
                                color = TextPrimary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LobbyDockIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .testTag(tag),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) TacticalAmberDim.copy(alpha = 0.32f) else OutpostCardBg,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) TacticalAmber else OutpostBorder,
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) TacticalAmberBright else TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Integrated Modular Garage Bay matching the dark tactical obsidian & amber command aesthetic.
 * Allows swapping specialized Arm Attachments and heavy Armor Plating between sandbox sessions
 * with live 3D inspection and performance telemetry bars.
 */
@Composable
private fun ModularGarageView(
    uiState: GameUiState,
    turntableAngleRad: Float,
    zoomMultiplier: Float,
    onRotateDelta: (Float) -> Unit,
    onStepRotateLeft: () -> Unit,
    onStepRotateRight: () -> Unit,
    onBackToLobby: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectArmAttachment: (ArmAttachment) -> Unit,
    onSelectArmorPlating: (ArmorPlating) -> Unit,
    onDeploySandbox: () -> Unit,
    onSelectGarageTab: (GarageTab) -> Unit,
    onSelectEquipmentSlot: (EquipmentSlot) -> Unit,
    onPreviewEquipmentCandidate: (com.example.game.equipment.EquipmentInstance) -> Unit,
    onConfirmPreviewEquip: () -> Unit,
    onUnequipEquipmentSlot: (EquipmentSlot) -> Unit,
    onCraftFreeVariant: (EquipmentSlot, EquipmentSet, EquipmentRarity, String) -> Unit,
    onApplySetPreset: (EquipmentSet, EquipmentRarity) -> Unit,
    onUpgradeEquipmentFree: (String) -> Unit,
    onToggleEquipmentLock: (String) -> Unit,
    onSalvageEquipmentItem: (String) -> Unit,
    onSelectForgeUpgradeTarget: (String?) -> Unit,
    onToggleForgeCombineSelection: (String) -> Unit,
    onClearForgeCombineSelection: () -> Unit,
    onExecuteForgeCombine: () -> Unit,
    onSelectInventoryCategory: (InventoryCategory) -> Unit,
    onUpdateInventoryFilter: (InventoryFilter) -> Unit,
    onUpdateInventorySort: (InventorySortOption) -> Unit,
) {
    val scrollState = rememberScrollState()
    val loadout = uiState.previewLoadout

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(OutpostPanelBg, SlateObsidian, OutpostPanelBg),
                ),
            )
            .safeDrawingPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("modular_garage_screen"),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top Garage Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = OutpostCardBg,
                        border = BorderStroke(1.dp, TacticalAmber.copy(alpha = 0.6f)),
                    ) {
                        IconButton(
                            onClick = onBackToLobby,
                            modifier = Modifier.testTag("garage_top_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.garage_back_lobby),
                                tint = TextPrimary,
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.garage_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.garage_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            maxLines = 1,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = CircleShape,
                        color = OutpostCardBg,
                        border = BorderStroke(1.dp, OutpostBorder),
                    ) {
                        IconButton(
                            onClick = onOpenMap,
                            modifier = Modifier.testTag("lobby_map_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Map,
                                contentDescription = stringResource(R.string.hud_map),
                                tint = TacticalCyan,
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = OutpostCardBg,
                        border = BorderStroke(1.dp, OutpostBorder),
                    ) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("lobby_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.hud_settings),
                                tint = TextPrimary,
                            )
                        }
                    }
                }
            }

            // Split Workspace: Centered Live Mech Turntable + Dual-Column Module Rack
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Left Pane: Live Rotatable Rig Turntable + Performance Telemetry
                Surface(
                    modifier = Modifier
                        .weight(0.40f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(18.dp),
                    color = OutpostPanelBg,
                    border = BorderStroke(1.2.dp, TacticalAmber.copy(alpha = 0.55f)),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MechHangarCanvas(
                            loadout = loadout,
                            facingAngleRad = turntableAngleRad,
                            onRotateDelta = onRotateDelta,
                            zoomMultiplier = zoomMultiplier,
                            fullOutpostView = false,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("mech_hangar_canvas"),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = OutpostPanelBg.copy(alpha = 0.84f),
                                border = BorderStroke(1.dp, OutpostBorder),
                            ) {
                                Text(
                                    text = stringResource(R.string.lobby_turntable_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(
                                    shape = CircleShape,
                                    color = OutpostPanelBg.copy(alpha = 0.86f),
                                    border = BorderStroke(1.dp, TacticalAmber.copy(alpha = 0.5f)),
                                ) {
                                    IconButton(
                                        onClick = onStepRotateLeft,
                                        modifier = Modifier.testTag("hangar_rotate_left_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.RotateLeft,
                                            contentDescription = stringResource(R.string.lobby_rotate_left),
                                            tint = TacticalAmberBright,
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = OutpostPanelBg.copy(alpha = 0.86f),
                                    border = BorderStroke(1.dp, TacticalAmber.copy(alpha = 0.5f)),
                                ) {
                                    IconButton(
                                        onClick = onStepRotateRight,
                                        modifier = Modifier.testTag("hangar_rotate_right_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.RotateRight,
                                            contentDescription = stringResource(R.string.lobby_rotate_right),
                                            tint = TacticalAmberBright,
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(8.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = OutpostPanelBg.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, OutpostBorder),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                RigStatMeter(
                                    label = stringResource(R.string.garage_stat_firepower),
                                    value = loadout.armAttachment.firepowerRating,
                                    color = TerracottaAccent,
                                )
                                RigStatMeter(
                                    label = stringResource(R.string.garage_stat_armor),
                                    value = loadout.armorPlating.protectionRating,
                                    color = TacticalCyan,
                                )
                                RigStatMeter(
                                    label = stringResource(R.string.garage_stat_mobility),
                                    value = loadout.armorPlating.speedMultiplier,
                                    color = TacticalAmberBright,
                                )
                            }
                        }
                    }
                }

                // Right Pane: Garage Tab Switcher + Active Tab View (Loadout / Inventory / Forge) + Deploy Actions
                Column(
                    modifier = Modifier
                        .weight(0.60f)
                        .fillMaxHeight()
                        .testTag("modular_garage_panel"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Garage Tab Selector Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GarageTab.entries.forEach { tab ->
                            val isSelected = uiState.garageTab == tab
                            Surface(
                                color = if (isSelected) TacticalAmber else OutpostCardBg,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, if (isSelected) TacticalAmberBright else OutpostBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clickable { onSelectGarageTab(tab) }
                                    .testTag("garage_tab_${tab.name.lowercase()}"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = tab.label,
                                        color = if (isSelected) SlateObsidian else TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        when (uiState.garageTab) {
                            GarageTab.LOADOUT -> {
                                GarageEquipmentTab(
                                    selectedSlot = uiState.selectedEquipmentSlot,
                                    onSelectSlot = onSelectEquipmentSlot,
                                    equippedBySlot = uiState.equippedBySlot,
                                    allEquipment = uiState.allEquipment,
                                    previewCandidate = uiState.previewCandidate,
                                    previewComparison = uiState.previewComparison,
                                    onPreviewCandidate = onPreviewEquipmentCandidate,
                                    onConfirmEquip = onConfirmPreviewEquip,
                                    onUnequipSlot = onUnequipEquipmentSlot,
                                    onCraftFreeVariant = onCraftFreeVariant,
                                    onApplySetPreset = onApplySetPreset,
                                    activeSetStatuses = uiState.activeSetStatuses,
                                    currentArmAttachment = loadout.armAttachment,
                                    currentArmorPlating = loadout.armorPlating,
                                    onEquipArm = onSelectArmAttachment,
                                    onEquipArmor = onSelectArmorPlating,
                                )
                            }
                            GarageTab.INVENTORY -> {
                                GarageInventoryTab(
                                    selectedCategory = uiState.selectedInventoryCategory,
                                    onSelectCategory = onSelectInventoryCategory,
                                    filteredEquipment = uiState.filteredEquipment,
                                    auxiliaryItems = uiState.auxiliaryInventory,
                                    equippedIdsBySlot = uiState.equippedIdsBySlot,
                                    filter = uiState.inventoryFilter,
                                    sort = uiState.inventorySort,
                                    onUpdateFilter = onUpdateInventoryFilter,
                                    onUpdateSort = onUpdateInventorySort,
                                    onEquipItem = { itemId ->
                                        val item = uiState.allEquipment.firstOrNull { it.id == itemId }
                                        if (item != null) onPreviewEquipmentCandidate(item)
                                    },
                                    onToggleLock = onToggleEquipmentLock,
                                    onSalvageItem = onSalvageEquipmentItem,
                                )
                            }
                            GarageTab.FORGE -> {
                                GarageForgeTab(
                                    allEquipment = uiState.allEquipment,
                                    equippedIdsBySlot = uiState.equippedIdsBySlot,
                                    forgeUpgradeTargetId = uiState.forgeUpgradeTargetId,
                                    forgeUpgradePreview = uiState.forgeUpgradePreview,
                                    onSelectForgeUpgradeTarget = onSelectForgeUpgradeTarget,
                                    onUpgradeItemFree = onUpgradeEquipmentFree,
                                    forgeCombineSelectedIds = uiState.forgeCombineSelectedIds,
                                    forgeCombineValidation = uiState.forgeCombineValidation,
                                    onToggleCombineSelection = onToggleForgeCombineSelection,
                                    onClearCombineSelection = onClearForgeCombineSelection,
                                    onExecuteCombine = onExecuteForgeCombine,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onBackToLobby,
                            modifier = Modifier
                                .weight(0.75f)
                                .height(48.dp)
                                .testTag("garage_back_button"),
                            border = BorderStroke(1.dp, OutpostBorder),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.garage_back_lobby),
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                        }

                        Button(
                            onClick = onDeploySandbox,
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("garage_deploy_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TacticalAmber,
                                contentColor = SlateObsidian,
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.garage_deploy_sandbox),
                                style = MaterialTheme.typography.titleSmall.copy(letterSpacing = 0.8.sp),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RigStatMeter(
    label: String,
    value: Float,
    color: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.width(64.dp),
            maxLines = 1,
        )
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = SlateSurfaceHigh,
        )
    }
}

@Composable
private fun GarageSectionHeader(
    icon: ImageVector,
    title: String,
    tint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary,
        )
    }
}

@Composable
private fun GarageModuleCard(
    title: String,
    description: String,
    statsBadge: String,
    selected: Boolean,
    accentColor: Color,
    tag: String,
    onClick: () -> Unit,
    schematic: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) SlateSurfaceHigh else OutpostCardBg,
        border = BorderStroke(
            width = if (selected) 1.6.dp else 1.dp,
            color = if (selected) accentColor else OutpostBorder,
        ),
        shadowElevation = if (selected) 4.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = OutpostPanelBg,
                border = BorderStroke(1.dp, accentColor.copy(alpha = if (selected) 0.7f else 0.35f)),
            ) {
                Box(modifier = Modifier.padding(4.dp)) {
                    schematic()
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) SandstoneCream else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = stringResource(R.string.upgrade_equipped),
                            tint = accentColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.42f)),
                ) {
                    Text(
                        text = statsBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun armAccentColor(arm: ArmAttachment): Color = when (arm) {
    ArmAttachment.ROTARY_AUTOCANNON -> TacticalAmberBright
    ArmAttachment.TWIN_PLASMA_LANCE -> TacticalCyan
    ArmAttachment.HEAVY_SIEGE_GAUNTLET -> TerracottaAccent
}

private fun armorAccentColor(armor: ArmorPlating): Color = when (armor) {
    ArmorPlating.STANDARD_CHASSIS -> SandstoneGold
    ArmorPlating.REINFORCED_BULWARK -> OasisTeal
    ArmorPlating.JUGGERNAUT_SIEGE -> TerracottaAccent
}

private fun formatDayPhase(phase: DayPhase): String = when (phase) {
    DayPhase.NIGHT -> "NIGHT"
    DayPhase.DAWN -> "DAWN"
    DayPhase.MORNING -> "MORNING"
    DayPhase.DAY -> "DAY"
    DayPhase.GOLDEN_HOUR -> "GOLDEN HR"
    DayPhase.DUSK -> "DUSK"
}

private fun wrapAngle(angleRad: Float): Float {
    val twoPi = (2.0 * PI).toFloat()
    val r = angleRad % twoPi
    return if (r < 0f) r + twoPi else r
}
