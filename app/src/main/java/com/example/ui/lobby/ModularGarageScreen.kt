package com.example.ui.lobby

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameUiState
import com.example.game.GarageTab
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.InventoryCategory
import com.example.game.equipment.InventoryFilter
import com.example.game.equipment.InventorySortOption
import com.example.game.gpu.GlbModelRepository
import com.example.game.weapon.MechWeaponCatalog
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.tacticalAmberActionBrush
import com.example.ui.components.tacticalPanelBrush
import com.example.ui.components.topSpecularSheen
import com.example.ui.garage.GarageCosmeticsTab
import com.example.ui.garage.GarageEquipmentTab
import com.example.ui.garage.GarageForgeTab
import com.example.ui.garage.GarageGunsTab
import com.example.ui.garage.GarageInventoryTab
import com.example.ui.garage.HangarSlotIconButton
import com.example.ui.theme.CharcoalBase
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TerracottaAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Clean, icon-first Hangar / Modular Garage view.
 * Gives the mech preview maximum breathing room, places 5 compact slot icons in a clean
 * side column next to the rig, and moves Loadout/Inventory/Forge tabs & Play/Back into
 * a single compact top toolbar so small landscape screens never clip or overlap.
 */
@Composable
internal fun ModularGarageView(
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
    onPreviewEquipmentCandidate: (EquipmentInstance) -> Unit,
    onClearEquipmentPreview: () -> Unit,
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
    onPreviewCosmetic: (String) -> Unit,
    onClearCosmeticPreview: () -> Unit,
    onConfirmCosmeticSelection: () -> Unit,
    onPreviewWeapon: (String) -> Unit,
    onClearWeaponPreview: () -> Unit,
    onConfirmWeaponSelection: () -> Unit,
) {
    val loadout = uiState.previewLoadout

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A0F15), Color(0xFF131C26), CharcoalBase),
                ),
            )
            .safeDrawingPadding()
            .testTag("modular_garage_screen"),
    ) {
        val compactHeight = maxHeight < 390.dp
        val showPlayLabel = maxWidth >= 740.dp
        val outerPadH = if (maxWidth < 700.dp) 8.dp else 12.dp
        val outerPadV = if (compactHeight) 6.dp else 10.dp
        val slotSize = if (compactHeight) 48.dp else 52.dp
        val leftWeight = if (maxWidth < 700.dp) 0.44f else 0.48f

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = outerPadH, vertical = outerPadV),
            verticalArrangement = Arrangement.spacedBy(if (compactHeight) 6.dp else 8.dp),
        ) {
            // --- SINGLE COMPACT ICON-FIRST TOP BAR ---
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Left: Back button + subtle Free Mode indicator pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IndustrialIconButton(
                        onClick = onBackToLobby,
                        label = "Back to Lobby",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        borderColor = CharcoalBorder,
                        contentColor = TextPrimary,
                        tag = "garage_back_button",
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StatusSuccess.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.55f)),
                        modifier = Modifier.semantics { contentDescription = "Free Development Mode" },
                    ) {
                        Text(
                            text = "FREE",
                            color = StatusSuccess,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            maxLines = 1,
                        )
                    }
                }

                // Center: 5 Icon-First Garage Tabs
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, CharcoalBorder),
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .background(tacticalPanelBrush())
                            .topSpecularSheen()
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GarageTab.entries.forEach { tab ->
                            val isSelected = uiState.garageTab == tab
                            val tabIcon = when (tab) {
                                GarageTab.LOADOUT -> Icons.Filled.Shield
                                GarageTab.INVENTORY -> Icons.Filled.Inventory2
                                GarageTab.FORGE -> Icons.Filled.Construction
                                GarageTab.COSMETICS -> Icons.Filled.Palette
                                GarageTab.GUNS -> Icons.Filled.GpsFixed
                            }
                            IndustrialIconButton(
                                onClick = { onSelectGarageTab(tab) },
                                label = tab.label,
                                icon = tabIcon,
                                selected = isSelected,
                                containerColor = if (isSelected) IndustrialYellow else Color.Transparent,
                                contentColor = if (isSelected) SlateObsidian else TextSecondary,
                                borderColor = if (isSelected) IndustrialYellowBright else Color.Transparent,
                                touchSize = 48.dp,
                                iconSize = 20.dp,
                                tag = "garage_tab_${tab.name.lowercase()}",
                            )
                        }
                    }
                }

                // Right: Map, Settings, and Primary Deploy/Play Icon Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IndustrialIconButton(
                        onClick = onOpenMap,
                        label = "Map",
                        icon = Icons.Filled.Map,
                        contentColor = IndustrialCyan,
                        tag = "lobby_map_button",
                    )
                    IndustrialIconButton(
                        onClick = onOpenSettings,
                        label = "Settings",
                        icon = Icons.Filled.Settings,
                        tag = "lobby_settings_button",
                    )
                    Surface(
                        onClick = onDeploySandbox,
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, IndustrialYellowBright),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("garage_deploy_button")
                            .semantics { contentDescription = "Deploy Mech" },
                    ) {
                        Row(
                            modifier = Modifier
                                .background(tacticalAmberActionBrush())
                                .topSpecularSheen(color = Color.White.copy(alpha = 0.42f))
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = SlateObsidian,
                                modifier = Modifier.size(22.dp),
                            )
                            if (showPlayLabel) {
                                Text(
                                    text = "PLAY",
                                    color = SlateObsidian,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // --- MAIN SPLIT WORKSPACE ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(if (compactHeight) 8.dp else 10.dp),
            ) {
                // LEFT: Dominant Clean Hangar Mech Preview + Side Column of 5 Slot Icons
                Surface(
                    modifier = Modifier
                        .weight(leftWeight)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.2.dp, CharcoalBorder),
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(tacticalPanelBrush()),
                    ) {
                        // Clean vertical column of the 5 equipment slot icons (never overlaps mech!)
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .background(Color(0xFF0A0F14).copy(alpha = 0.78f))
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 5.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            EquipmentSlot.entries.forEach { slot ->
                                HangarSlotIconButton(
                                    slot = slot,
                                    equippedItem = uiState.equippedBySlot[slot],
                                    isSelected = uiState.selectedEquipmentSlot == slot,
                                    onClick = {
                                        onSelectEquipmentSlot(slot)
                                        if (uiState.garageTab != GarageTab.LOADOUT) {
                                            onSelectGarageTab(GarageTab.LOADOUT)
                                        }
                                    },
                                    slotSize = slotSize,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            CharcoalBorder.copy(alpha = 0.85f),
                                            Color.Transparent,
                                        ),
                                    ),
                                ),
                        )

                        // Unobstructed Mech Turntable Canvas
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            MechHangarCanvas(
                                loadout = loadout,
                                facingAngleRad = turntableAngleRad,
                                onRotateDelta = onRotateDelta,
                                zoomMultiplier = zoomMultiplier,
                                fullOutpostView = false,
                                quality = uiState.settings.qualityPreset,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("mech_hangar_canvas"),
                            )

                            // Subtle top-left status badge when browsing Cosmetics
                            if (uiState.garageTab == GarageTab.COSMETICS) {
                                val displayedCosmetic = MechCosmeticCatalog.findOrDefault(
                                    uiState.previewCosmeticId ?: uiState.confirmedCosmeticId,
                                )
                                val isPendingPreview = uiState.previewCosmeticId != null &&
                                    uiState.previewCosmeticId != uiState.confirmedCosmeticId
                                val badgeColor = if (isPendingPreview) IndustrialCyan else StatusSuccess
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CharcoalBase.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.85f)),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .testTag("cosmetic_preview_badge")
                                        .semantics {
                                            contentDescription = if (isPendingPreview) {
                                                "Previewing ${displayedCosmetic.code} ${displayedCosmetic.name}"
                                            } else {
                                                "Active cosmetic ${displayedCosmetic.code} ${displayedCosmetic.name}"
                                            }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isPendingPreview) Icons.Filled.Visibility else Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = badgeColor,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = displayedCosmetic.code,
                                            color = badgeColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            } else if (uiState.garageTab == GarageTab.GUNS) {
                                val displayedWeapon = MechWeaponCatalog.findOrDefault(
                                    uiState.previewWeaponId ?: uiState.confirmedWeaponId,
                                )
                                val isPendingPreview = uiState.previewWeaponId != null &&
                                    uiState.previewWeaponId != uiState.confirmedWeaponId
                                val badgeColor = if (isPendingPreview) IndustrialYellowBright else StatusSuccess
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CharcoalBase.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.85f)),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .testTag("weapon_preview_badge")
                                        .semantics {
                                            contentDescription = if (isPendingPreview) {
                                                "Previewing ${displayedWeapon.code} ${displayedWeapon.name}"
                                            } else {
                                                "Equipped weapon ${displayedWeapon.code} ${displayedWeapon.name}"
                                            }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isPendingPreview) Icons.Filled.Visibility else Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = badgeColor,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Text(
                                            text = displayedWeapon.code,
                                            color = badgeColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            val activeGlb = GlbModelRepository.loadedAsset
                            if (activeGlb != null) {
                                val rigLabel = activeGlb.rigKind.label
                                val badgeText = stringResource(R.string.glb_badge_label_fmt, rigLabel)
                                val badgeCd = stringResource(R.string.glb_badge_cd, rigLabel)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CharcoalBase.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, IndustrialYellow.copy(alpha = 0.75f)),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .testTag("glb_model_status_badge")
                                        .semantics { contentDescription = badgeCd },
                                ) {
                                    Text(
                                        text = badgeText,
                                        color = IndustrialYellowBright,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            // Compact top-right rotate buttons only
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                IndustrialIconButton(
                                    onClick = onStepRotateLeft,
                                    label = "Rotate Left",
                                    icon = Icons.AutoMirrored.Filled.RotateLeft,
                                    containerColor = CharcoalPanel.copy(alpha = 0.84f),
                                    contentColor = IndustrialYellowBright,
                                    touchSize = 48.dp,
                                    iconSize = 18.dp,
                                    tag = "hangar_rotate_left_button",
                                )
                                IndustrialIconButton(
                                    onClick = onStepRotateRight,
                                    label = "Rotate Right",
                                    icon = Icons.AutoMirrored.Filled.RotateRight,
                                    containerColor = CharcoalPanel.copy(alpha = 0.84f),
                                    contentColor = IndustrialYellowBright,
                                    touchSize = 48.dp,
                                    iconSize = 18.dp,
                                    tag = "hangar_rotate_right_button",
                                )
                            }

                            // Slim bottom glass telemetry bar (Firepower / Armor / Mobility)
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(9.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, CharcoalBorder.copy(alpha = 0.88f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .background(tacticalPanelBrush(0.86f))
                                        .topSpecularSheen()
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MiniIconStatBar(
                                        icon = Icons.Filled.Bolt,
                                        label = "Firepower",
                                        value = loadout.weaponModel.firepowerRating,
                                        color = TerracottaAccent,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MiniIconStatBar(
                                        icon = Icons.Filled.Shield,
                                        label = "Armor",
                                        value = loadout.armorPlating.protectionRating,
                                        color = IndustrialCyan,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MiniIconStatBar(
                                        icon = Icons.Filled.Speed,
                                        label = "Mobility",
                                        value = loadout.armorPlating.speedMultiplier,
                                        color = IndustrialYellowBright,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }

                // RIGHT: Active Tab Panel (Loadout / Inventory / Forge / Cosmetics / Guns)
                Surface(
                    modifier = Modifier
                        .weight(1f - leftWeight)
                        .fillMaxHeight()
                        .testTag("modular_garage_panel"),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.2.dp, CharcoalBorder),
                    shadowElevation = 8.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(tacticalPanelBrush())
                            .topSpecularSheen(),
                    ) {
                        when (uiState.garageTab) {
                        GarageTab.LOADOUT -> {
                            GarageEquipmentTab(
                                selectedSlot = uiState.selectedEquipmentSlot,
                                equippedBySlot = uiState.equippedBySlot,
                                allEquipment = uiState.allEquipment,
                                previewCandidate = uiState.previewCandidate,
                                previewComparison = uiState.previewComparison,
                                onPreviewCandidate = onPreviewEquipmentCandidate,
                                onClearPreview = onClearEquipmentPreview,
                                onConfirmEquip = onConfirmPreviewEquip,
                                onUnequipSlot = onUnequipEquipmentSlot,
                                onToggleLock = onToggleEquipmentLock,
                                onUpgradeItem = onUpgradeEquipmentFree,
                                onSalvageItem = onSalvageEquipmentItem,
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
                                    if (item != null) {
                                        onPreviewEquipmentCandidate(item)
                                        onConfirmPreviewEquip()
                                    }
                                },
                                onToggleLock = onToggleEquipmentLock,
                                onUpgradeItem = onUpgradeEquipmentFree,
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
                        GarageTab.COSMETICS -> {
                            GarageCosmeticsTab(
                                confirmedCosmeticId = uiState.confirmedCosmeticId,
                                previewCosmeticId = uiState.previewCosmeticId,
                                onPreviewCosmetic = onPreviewCosmetic,
                                onClearPreview = onClearCosmeticPreview,
                                onConfirmSelection = onConfirmCosmeticSelection,
                            )
                        }
                        GarageTab.GUNS -> {
                            GarageGunsTab(
                                confirmedWeaponId = uiState.confirmedWeaponId,
                                previewWeaponId = uiState.previewWeaponId,
                                onPreviewWeapon = onPreviewWeapon,
                                onClearPreview = onClearWeaponPreview,
                                onConfirmSelection = onConfirmWeaponSelection,
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniIconStatBar(
    icon: ImageVector,
    label: String,
    value: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.semantics { contentDescription = "$label ${(value * 100).toInt()}%" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp),
        )
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            modifier = Modifier
                .weight(1f)
                .height(5.dp)
                .clip(RoundedCornerShape(2.5.dp)),
            color = color,
            trackColor = CharcoalElevated,
        )
    }
}
