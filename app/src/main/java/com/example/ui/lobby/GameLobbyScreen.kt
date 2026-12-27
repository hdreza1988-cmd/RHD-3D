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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameSessionStage
import com.example.game.GameUiState
import com.example.game.GarageTab
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.InventoryCategory
import com.example.game.equipment.InventoryFilter
import com.example.game.equipment.InventorySortOption
import com.example.ui.components.ArmModuleSchematicIcon
import com.example.ui.components.ArmorModuleSchematicIcon
import com.example.ui.components.DayPhaseIcon
import com.example.ui.components.IndustrialIconButton
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TerracottaAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import kotlin.math.PI

/**
 * Integrated Desert Outpost Command Lobby & Clean Icon-First Hangar host.
 * Keeps the mech preview dominant with minimal floating icon clusters.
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
    onPreviewEquipmentCandidate: (EquipmentInstance) -> Unit,
    onClearEquipmentPreview: () -> Unit = {},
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
    onPreviewCosmetic: (String) -> Unit = {},
    onClearCosmeticPreview: () -> Unit = {},
    onConfirmCosmeticSelection: () -> Unit = {},
    onPreviewWeapon: (String) -> Unit = {},
    onClearWeaponPreview: () -> Unit = {},
    onConfirmWeaponSelection: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isGarage = uiState.sessionStage == GameSessionStage.GARAGE
    if (isGarage) {
        BackHandler(onBack = onBackToLobby)
    }

    var turntableAngleRad by remember { mutableFloatStateOf(2.15f) }
    val zoomTarget = when {
        !isGarage -> 1.00f
        uiState.garageTab == GarageTab.COSMETICS -> 1.12f
        uiState.garageTab == GarageTab.GUNS -> 1.10f
        else -> 1.05f
    }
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
                onClearEquipmentPreview = onClearEquipmentPreview,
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
                onPreviewCosmetic = onPreviewCosmetic,
                onClearCosmeticPreview = onClearCosmeticPreview,
                onConfirmCosmeticSelection = onConfirmCosmeticSelection,
                onPreviewWeapon = onPreviewWeapon,
                onClearWeaponPreview = onClearWeaponPreview,
                onConfirmWeaponSelection = onConfirmWeaponSelection,
            )
        }
    }
}

/**
 * Clean, icon-first Lobby overlay anchored neatly to screen corners so the full-bleed
 * desert outpost and 3D mech remain dominant across all landscape screen sizes.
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
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("game_lobby_screen"),
    ) {
        val compact = maxHeight < 380.dp || maxWidth < 700.dp
        val edgePadH = if (compact) 10.dp else 16.dp
        val edgePadV = if (compact) 8.dp else 12.dp

        // Full-bleed aerial 2.5D Desert Military Outpost + Live Mech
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = edgePadH, vertical = edgePadV),
        ) {
            // --- TOP-LEFT: Compact Brand Mark + Version + Day Phase Icon ---
            Surface(
                modifier = Modifier.align(Alignment.TopStart),
                shape = RoundedCornerShape(10.dp),
                color = CharcoalPanel.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, CharcoalBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 3.dp, height = 18.dp)
                            .background(IndustrialYellow, RoundedCornerShape(2.dp)),
                    )
                    Text(
                        text = stringResource(R.string.lobby_brand_short),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                    )
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = CharcoalElevated,
                        border = BorderStroke(1.dp, CharcoalBorder),
                    ) {
                        Text(
                            text = "v${uiState.gameVersionName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = IndustrialYellowBright,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            maxLines = 1,
                        )
                    }
                    DayPhaseIcon(phase = uiState.dayPhase, size = 16.dp)
                }
            }

            // --- TOP-RIGHT: Compact Icon Status Capsule (Cairn count, Arm schematic, Armor schematic) ---
            val summaryCd = stringResource(R.string.lobby_dock_garage)
            Surface(
                onClick = onOpenGarage,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .height(48.dp)
                    .testTag("lobby_equipped_summary")
                    .semantics { contentDescription = summaryCd },
                shape = RoundedCornerShape(10.dp),
                color = CharcoalPanel.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, CharcoalBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = if (uiState.hasDiscoveredCairn) IndustrialYellowBright else IndustrialCyan,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (uiState.hasDiscoveredCairn) "1/1" else "0/1",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                            maxLines = 1,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(CharcoalBorder),
                    )

                    ArmModuleSchematicIcon(
                        attachment = uiState.mechLoadout.armAttachment,
                        accentColor = armAccentColor(uiState.mechLoadout.armAttachment),
                        modifier = Modifier.size(22.dp),
                    )

                    ArmorModuleSchematicIcon(
                        plating = uiState.mechLoadout.armorPlating,
                        accentColor = armorAccentColor(uiState.mechLoadout.armorPlating),
                        modifier = Modifier.size(22.dp),
                    )

                    // Equipped slots dot indicator (out of 5)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val eqCount = uiState.mechLoadout.equipment.equippedCount
                        for (i in 1..5) {
                            Box(
                                modifier = Modifier
                                    .size(width = 3.dp, height = 10.dp)
                                    .background(
                                        if (i <= eqCount) StatusSuccess else CharcoalBorder,
                                        RoundedCornerShape(1.dp),
                                    ),
                            )
                        }
                    }
                }
            }

            // --- BOTTOM-LEFT: Minimal 5-Icon Dock ---
            Surface(
                modifier = Modifier.align(Alignment.BottomStart),
                shape = RoundedCornerShape(12.dp),
                color = CharcoalPanel.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, CharcoalBorder),
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IndustrialIconButton(
                        onClick = {},
                        label = stringResource(R.string.lobby_dock_command),
                        icon = Icons.Filled.MilitaryTech,
                        selected = true,
                        tag = "lobby_dock_command",
                    )
                    IndustrialIconButton(
                        onClick = onOpenGarage,
                        label = stringResource(R.string.lobby_dock_garage),
                        icon = Icons.Filled.Build,
                        tag = "lobby_dock_garage",
                    )
                    IndustrialIconButton(
                        onClick = onOpenMap,
                        label = stringResource(R.string.lobby_dock_map),
                        icon = Icons.Filled.Map,
                        contentColor = IndustrialCyan,
                        tag = "lobby_map_button",
                    )
                    IndustrialIconButton(
                        onClick = onOpenSettings,
                        label = stringResource(R.string.lobby_dock_settings),
                        icon = Icons.Filled.Settings,
                        tag = "lobby_settings_button",
                    )
                    IndustrialIconButton(
                        onClick = onStepRotateRight,
                        label = stringResource(R.string.lobby_dock_rotate),
                        icon = Icons.AutoMirrored.Filled.RotateRight,
                        contentColor = IndustrialYellowBright,
                        tag = "hangar_rotate_right_button",
                    )
                }
            }

            // --- BOTTOM-RIGHT: Compact Arm Icon Switcher + Play / Garage Icon Controls ---
            Column(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // 3-Icon Quick Arm Attachment Switcher
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = CharcoalPanel.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, CharcoalBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArmAttachment.entries.forEach { arm ->
                            val selected = uiState.mechLoadout.armAttachment == arm
                            val accent = armAccentColor(arm)
                            val label = stringResource(arm.titleRes)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) accent.copy(alpha = 0.18f) else CharcoalElevated.copy(alpha = 0.55f))
                                    .clickable(onClick = { onSelectArmAttachment(arm) })
                                    .testTag("lobby_quick_arm_${arm.name.lowercase()}")
                                    .semantics { contentDescription = label },
                                contentAlignment = Alignment.Center,
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(
                                        width = if (selected) 1.6.dp else 1.dp,
                                        color = if (selected) accent else CharcoalBorder,
                                    ),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        ArmModuleSchematicIcon(
                                            attachment = arm,
                                            accentColor = if (selected) accent else TextMuted,
                                            modifier = Modifier.size(28.dp),
                                        )
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .align(Alignment.TopEnd)
                                                    .padding(1.dp)
                                                    .background(accent, CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = SlateObsidian,
                                                    modifier = Modifier.size(8.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Action Row: [Restart?] [Garage] [PLAY]
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uiState.hasActiveSandboxSession) {
                        IndustrialIconButton(
                            onClick = onDeployRestart,
                            label = stringResource(R.string.lobby_deploy_fresh),
                            icon = Icons.Filled.Refresh,
                            containerColor = CharcoalPanel.copy(alpha = 0.90f),
                            tag = "lobby_restart_patrol_button",
                        )
                    }

                    IndustrialIconButton(
                        onClick = onOpenGarage,
                        label = stringResource(R.string.lobby_dock_garage),
                        icon = Icons.Filled.Build,
                        containerColor = CharcoalPanel.copy(alpha = 0.90f),
                        contentColor = IndustrialYellowBright,
                        borderColor = IndustrialYellow.copy(alpha = 0.7f),
                        touchSize = 52.dp,
                        iconSize = 22.dp,
                        tag = "lobby_garage_button",
                    )

                    val playLabel = stringResource(
                        if (uiState.hasActiveSandboxSession) R.string.lobby_deploy_resume else R.string.lobby_deploy_new,
                    )
                    Surface(
                        onClick = onDeployResume,
                        shape = RoundedCornerShape(12.dp),
                        color = IndustrialYellow,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("lobby_deploy_button")
                            .semantics { contentDescription = playLabel },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = if (compact) 16.dp else 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = SlateObsidian,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = if (uiState.hasActiveSandboxSession) "RESUME" else "PLAY",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                ),
                                color = SlateObsidian,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun armAccentColor(arm: ArmAttachment): Color = when (arm) {
    ArmAttachment.ROTARY_AUTOCANNON -> IndustrialYellowBright
    ArmAttachment.TWIN_PLASMA_LANCE -> IndustrialCyan
    ArmAttachment.HEAVY_SIEGE_GAUNTLET -> TerracottaAccent
}

internal fun armorAccentColor(armor: ArmorPlating): Color = when (armor) {
    ArmorPlating.STANDARD_CHASSIS -> IndustrialYellow
    ArmorPlating.REINFORCED_BULWARK -> IndustrialCyan
    ArmorPlating.JUGGERNAUT_SIEGE -> TerracottaAccent
}

private fun wrapAngle(angleRad: Float): Float {
    val twoPi = (2.0 * PI).toFloat()
    val r = angleRad % twoPi
    return if (r < 0f) r + twoPi else r
}
