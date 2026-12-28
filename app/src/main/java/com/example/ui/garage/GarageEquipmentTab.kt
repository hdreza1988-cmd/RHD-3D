package com.example.ui.garage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.equipment.EquipmentComparison
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.EquipmentStatsCalculator
import com.example.game.equipment.MechAttributes
import com.example.game.equipment.SetBonusStatus
import com.example.ui.components.ArmModuleSchematicIcon
import com.example.ui.components.ArmorModuleSchematicIcon
import com.example.ui.components.EquipmentSetEmblem
import com.example.ui.components.EquipmentSlotIcon
import com.example.ui.components.StatMetricKind
import com.example.ui.components.tacticalAmberActionBrush
import com.example.ui.components.tacticalElevatedBrush
import com.example.ui.components.tacticalPanelBrush
import com.example.ui.components.topSpecularSheen
import com.example.ui.lobby.armAccentColor
import com.example.ui.lobby.armorAccentColor
import com.example.ui.theme.CharcoalBase
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.abs

/**
 * Clean, compact right-hand Equipment Browser for the RHD-3D Modular Garage.
 *
 * Hierarchy:
 *  1. Fixed Selected Slot Header (slot icon + short name + active state + variant count + Rig toggle)
 *  2. Independently scrollable Model Grid showing only models for the active slot with distinct
 *     procedural geometry thumbnails, short names, rarity borders/badges, levels, checkmarks & yellow preview highlight
 *  3. One dedicated Detail & Compare Panel pinned directly below the grid with clear labeled stats
 *     and a single prominent Equip button (secondary actions stay in Forge / Inventory).
 */
@Composable
fun GarageEquipmentTab(
    selectedSlot: EquipmentSlot,
    equippedBySlot: Map<EquipmentSlot, EquipmentInstance?>,
    allEquipment: List<EquipmentInstance>,
    previewCandidate: EquipmentInstance?,
    previewComparison: EquipmentComparison?,
    onPreviewCandidate: (EquipmentInstance) -> Unit,
    onClearPreview: () -> Unit,
    onConfirmEquip: () -> Unit,
    onUnequipSlot: (EquipmentSlot) -> Unit,
    onToggleLock: (String) -> Unit,
    onUpgradeItem: (String) -> Unit,
    onSalvageItem: (String) -> Unit,
    onCraftFreeVariant: (EquipmentSlot, EquipmentSet, EquipmentRarity, String) -> Unit,
    onApplySetPreset: (EquipmentSet, EquipmentRarity) -> Unit,
    activeSetStatuses: List<SetBonusStatus>,
    currentArmAttachment: ArmAttachment,
    currentArmorPlating: ArmorPlating,
    onEquipArm: (ArmAttachment) -> Unit,
    onEquipArmor: (ArmorPlating) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showRigModules by remember { mutableStateOf(false) }

    val equippedItem = equippedBySlot[selectedSlot]
    val slotModels = remember(allEquipment, selectedSlot) {
        allEquipment.filter { it.slot == selectedSlot }
    }
    val activePreview = previewCandidate?.takeIf { it.slot == selectedSlot }
    val detailItem = activePreview ?: equippedItem
    val detailIsEquipped = detailItem != null && equippedItem?.id == detailItem.id
    val detailComparison = if (activePreview != null && !detailIsEquipped) previewComparison else null

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("equipment_browser_root"),
    ) {
        val compact = maxHeight < 330.dp
        val pad = if (compact) 6.dp else 8.dp
        val gap = if (compact) 5.dp else 7.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(pad),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            // 1. SELECTED SLOT HEADER
            SelectedSlotHeader(
                slot = selectedSlot,
                modelCount = slotModels.size,
                showingRigModules = showRigModules,
                onToggleRigModules = { showRigModules = !showRigModules },
                compact = compact,
            )

            if (showRigModules) {
                // Dedicated clearly labeled Weapon Arm & Chassis Armor switcher (1 tap away)
                RigModulesBrowser(
                    currentArmAttachment = currentArmAttachment,
                    currentArmorPlating = currentArmorPlating,
                    onEquipArm = onEquipArm,
                    onEquipArmor = onEquipArmor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            } else {
                // 2. INDEPENDENTLY SCROLLABLE MODEL GRID (active slot models only)
                if (slotModels.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(CharcoalBase.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .border(1.dp, CharcoalBorder, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EquipmentSlotIcon(
                                slot = selectedSlot,
                                tint = TextMuted,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = "No ${selectedSlot.displayName} models",
                                color = TextMuted,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (compact) 84.dp else 94.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("equipment_model_grid"),
                        contentPadding = PaddingValues(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(slotModels, key = { it.id }) { item ->
                            val isEquipped = equippedItem?.id == item.id
                            val isPreviewed = activePreview?.id == item.id
                            EquipmentBrowserCard(
                                item = item,
                                isEquipped = isEquipped,
                                isPreviewed = isPreviewed,
                                compact = compact,
                                onClick = { onPreviewCandidate(item) },
                            )
                        }
                    }
                }

                // 3. ONE DEDICATED DETAIL & COMPARE PANEL BELOW THE GRID
                SelectedItemDetailPanel(
                    slot = selectedSlot,
                    item = detailItem,
                    isEquipped = detailIsEquipped,
                    isPendingPreview = activePreview != null && !detailIsEquipped,
                    comparison = detailComparison,
                    compact = compact,
                    onEquip = onConfirmEquip,
                )
            }
        }
    }
}

@Composable
private fun SelectedSlotHeader(
    slot: EquipmentSlot,
    modelCount: Int,
    showingRigModules: Boolean,
    onToggleRigModules: () -> Unit,
    compact: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("equipment_slot_header"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tacticalPanelBrush(0.84f))
                .topSpecularSheen()
                .padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 30.dp else 34.dp)
                    .background(IndustrialYellow.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                    .border(1.dp, IndustrialYellow.copy(alpha = 0.70f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                EquipmentSlotIcon(
                    slot = slot,
                    tint = IndustrialYellowBright,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = if (showingRigModules) "RIG MODULES" else slot.displayName.uppercase(),
                        color = TextPrimary,
                        fontSize = if (compact) 12.sp else 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!showingRigModules) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = IndustrialYellow.copy(alpha = 0.18f),
                            border = BorderStroke(0.8.dp, IndustrialYellow.copy(alpha = 0.75f)),
                        ) {
                            Text(
                                text = "ACTIVE",
                                color = IndustrialYellowBright,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                maxLines = 1,
                            )
                        }
                    }
                }
                Text(
                    text = if (showingRigModules) {
                        "Weapons & Chassis"
                    } else {
                        "$modelCount ${if (modelCount == 1) "variant" else "variants"}"
                    },
                    color = IndustrialCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.testTag("equipment_variant_count"),
                )
            }

            // Clearly labeled 1-tap toggle for Arm Weapon & Chassis Armor modules
            Surface(
                onClick = onToggleRigModules,
                shape = RoundedCornerShape(8.dp),
                color = if (showingRigModules) IndustrialYellow else CharcoalElevated,
                border = BorderStroke(
                    1.dp,
                    if (showingRigModules) IndustrialYellowBright else CharcoalBorder,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("equipment_modules_toggle")
                    .semantics {
                        contentDescription = if (showingRigModules) {
                            "Back to ${slot.displayName} models"
                        } else {
                            "Open weapon and chassis modules"
                        }
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (showingRigModules) Icons.Filled.GridView else Icons.Filled.Build,
                        contentDescription = null,
                        tint = if (showingRigModules) SlateObsidian else TextSecondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = if (showingRigModules) "MODELS" else "RIG",
                        color = if (showingRigModules) SlateObsidian else TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun EquipmentBrowserCard(
    item: EquipmentInstance,
    isEquipped: Boolean,
    isPreviewed: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val rCol = rarityColor(item.rarity)
    val sCol = setPrimaryColor(item.set)
    val modelName = remember(item.visualVariantId) { shortEquipmentModelName(item) }
    val borderCol = when {
        isPreviewed -> IndustrialYellow
        isEquipped -> StatusSuccess
        else -> rCol.copy(alpha = 0.78f)
    }
    val borderWidth = if (isPreviewed || isEquipped) 2.dp else 1.2.dp
    val bgTop = when {
        isPreviewed -> IndustrialYellow.copy(alpha = 0.16f)
        else -> rCol.copy(alpha = 0.12f)
    }

    val stateDesc = buildString {
        append(item.rarity.displayName).append(' ')
        append(modelName).append(' ')
        append("Level ").append(item.clampedLevel)
        if (isEquipped) append(", Equipped")
        if (isPreviewed) append(", Previewing")
        if (item.isLocked) append(", Locked")
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (isPreviewed) CharcoalElevated else CharcoalBase.copy(alpha = 0.90f),
        border = BorderStroke(borderWidth, borderCol),
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 86.dp else 98.dp)
            .testTag("inventory_item_${item.id}")
            .semantics { contentDescription = stateDesc },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(bgTop, CharcoalPanel.copy(alpha = 0.72f), CharcoalBase)))
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: Level pill (left) + Status icons (right: Lock / Equipped Check / Preview Eye)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = SlateObsidian.copy(alpha = 0.92f),
                    border = BorderStroke(0.6.dp, CharcoalBorder),
                ) {
                    Text(
                        text = "Lv.${item.clampedLevel}",
                        color = TextPrimary,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 3.5.dp, vertical = 1.dp),
                        maxLines = 1,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.isLocked) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = IndustrialYellowBright,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                    if (isPreviewed) {
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .background(IndustrialYellow, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = SlateObsidian,
                                modifier = Modifier.size(10.dp),
                            )
                        }
                    } else if (isEquipped) {
                        Box(
                            modifier = Modifier
                                .size(15.dp)
                                .background(StatusSuccess, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = SlateObsidian,
                                modifier = Modifier.size(10.dp),
                            )
                        }
                    }
                }
            }

            // Center: Recognizable procedural geometry thumbnail of the actual equipment variant
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                EquipmentVariantThumbnail(
                    slot = item.slot,
                    archetype = item.visualVariant.archetype,
                    primaryColor = sCol,
                    accentColor = rCol,
                    modifier = Modifier.size(if (compact) 34.dp else 44.dp),
                )
                if (isEquipped && isPreviewed) {
                    // Explicit second marker so equipped+previewed both remain visible simultaneously
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(13.dp)
                            .background(StatusSuccess, CircleShape)
                            .border(1.dp, CharcoalBase, CircleShape),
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

            // Bottom: Short readable model name + rarity badge (color + short text code)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = modelName,
                    color = TextPrimary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(3.dp),
                        color = rCol.copy(alpha = 0.20f),
                        border = BorderStroke(0.7.dp, rCol.copy(alpha = 0.85f)),
                    ) {
                        Text(
                            text = item.rarity.shortCode,
                            color = rCol,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp),
                            maxLines = 1,
                        )
                    }
                    EquipmentSetEmblem(set = item.set, modifier = Modifier.size(10.dp))
                }
            }
        }
    }
}

@Composable
private fun SelectedItemDetailPanel(
    slot: EquipmentSlot,
    item: EquipmentInstance?,
    isEquipped: Boolean,
    isPendingPreview: Boolean,
    comparison: EquipmentComparison?,
    compact: Boolean,
    onEquip: () -> Unit,
) {
    if (item == null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CharcoalElevated.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, CharcoalBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("equipment_detail_panel"),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EquipmentSlotIcon(slot = slot, tint = TextMuted, modifier = Modifier.size(22.dp))
                Text(
                    text = "Select a ${slot.displayName} model to preview",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        return
    }

    val rCol = rarityColor(item.rarity)
    val sCol = setPrimaryColor(item.set)
    val panelBorder = when {
        isPendingPreview -> IndustrialYellow
        isEquipped -> StatusSuccess.copy(alpha = 0.85f)
        else -> rCol.copy(alpha = 0.85f)
    }

    val baseAttrs = remember(item) {
        EquipmentStatsCalculator.evaluate(mapOf(item.slot to item)).attributes
    }
    val displayAttrs = comparison?.candidate ?: baseAttrs
    val deltaAttrs = comparison?.delta

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = Color.Transparent,
        border = BorderStroke(1.4.dp, panelBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("equipment_detail_panel"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(tacticalElevatedBrush(0.95f))
                .topSpecularSheen(color = panelBorder.copy(alpha = 0.35f))
                .padding(horizontal = 8.dp, vertical = if (compact) 6.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp),
        ) {
            // Top Row: Thumbnail + Name/Rarity/Level + Prominent Equip Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CharcoalBase,
                    border = BorderStroke(1.2.dp, rCol.copy(alpha = 0.9f)),
                    modifier = Modifier.size(if (compact) 38.dp else 44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        EquipmentVariantThumbnail(
                            slot = item.slot,
                            archetype = item.visualVariant.archetype,
                            primaryColor = sCol,
                            accentColor = rCol,
                            modifier = Modifier.size(if (compact) 30.dp else 36.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = item.displayTitle,
                        color = TextPrimary,
                        fontSize = if (compact) 11.5.sp else 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = rCol.copy(alpha = 0.22f),
                            border = BorderStroke(0.8.dp, rCol),
                        ) {
                            Text(
                                text = item.rarity.displayName.uppercase(),
                                color = rCol,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = "Lv.${item.clampedLevel}/${item.rarity.maxLevel}",
                            color = IndustrialCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                // Clearly labeled primary action
                if (isPendingPreview) {
                    Surface(
                        onClick = onEquip,
                        shape = RoundedCornerShape(9.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, IndustrialYellowBright),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("confirm_equip_button")
                            .semantics { contentDescription = "Equip ${item.displayTitle}" },
                    ) {
                        Row(
                            modifier = Modifier
                                .background(tacticalAmberActionBrush())
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = SlateObsidian,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "EQUIP",
                                color = SlateObsidian,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = StatusSuccess.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.72f)),
                        modifier = Modifier
                            .height(if (compact) 34.dp else 38.dp)
                            .testTag("equipped_state_badge"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = StatusSuccess,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "EQUIPPED",
                                color = StatusSuccess,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Bottom: Crisp 2x3 Labeled Stat Grid with explicit signed comparison deltas
            DetailStatsComparisonGrid(
                attributes = displayAttrs,
                delta = deltaAttrs,
                compact = compact,
            )
        }
    }
}

@Composable
private fun DetailStatsComparisonGrid(
    attributes: MechAttributes,
    delta: MechAttributes?,
    compact: Boolean,
) {
    fun intDelta(v: Float?): String? = v?.takeIf { abs(it) >= 0.5f }?.let {
        if (it > 0f) "+${it.toInt()}" else "${it.toInt()}"
    }
    fun decDelta(v: Float?, dec: Int): String? = v?.takeIf { abs(it) > 0.005f }?.let {
        val sign = if (it > 0f) "+" else ""
        "$sign${String.format("%.${dec}f", it)}"
    }

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LabeledStatCell(
                kind = StatMetricKind.DURABILITY,
                shortLabel = "HP",
                valueText = "${attributes.maxDurability.toInt()}",
                deltaVal = delta?.maxDurability,
                deltaText = intDelta(delta?.maxDurability),
                modifier = Modifier.weight(1f),
            )
            LabeledStatCell(
                kind = StatMetricKind.ARMOR,
                shortLabel = "ARM",
                valueText = "${attributes.armor.toInt()}",
                deltaVal = delta?.armor,
                deltaText = intDelta(delta?.armor),
                modifier = Modifier.weight(1f),
            )
            LabeledStatCell(
                kind = StatMetricKind.MITIGATION,
                shortLabel = "MIT",
                valueText = "${attributes.damageMitigationPct.toInt()}%",
                deltaVal = delta?.damageMitigationPct,
                deltaText = intDelta(delta?.damageMitigationPct)?.let { "$it%" },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LabeledStatCell(
                kind = StatMetricKind.SPEED,
                shortLabel = "SPD",
                valueText = String.format("%.2f", attributes.movementSpeedMps),
                deltaVal = delta?.movementSpeedMps,
                deltaText = decDelta(delta?.movementSpeedMps, 2),
                modifier = Modifier.weight(1f),
            )
            LabeledStatCell(
                kind = StatMetricKind.STABILITY,
                shortLabel = "STB",
                valueText = "${attributes.mechanicalStability.toInt()}",
                deltaVal = delta?.mechanicalStability,
                deltaText = intDelta(delta?.mechanicalStability),
                modifier = Modifier.weight(1f),
            )
            LabeledStatCell(
                kind = StatMetricKind.RECOVERY,
                shortLabel = "REC",
                valueText = String.format("%.1f", attributes.recoveryRatePerSec),
                deltaVal = delta?.recoveryRatePerSec,
                deltaText = decDelta(delta?.recoveryRatePerSec, 1),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LabeledStatCell(
    kind: StatMetricKind,
    shortLabel: String,
    valueText: String,
    deltaVal: Float?,
    deltaText: String?,
    modifier: Modifier = Modifier,
) {
    val deltaColor = when {
        deltaVal == null -> TextMuted
        deltaVal > 0.005f -> StatusSuccess
        deltaVal < -0.005f -> StatusDanger
        else -> TextMuted
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = CharcoalBase.copy(alpha = 0.78f),
        border = BorderStroke(0.7.dp, CharcoalBorder),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = buildString {
                append(kind.label).append(' ').append(valueText)
                if (!deltaText.isNullOrEmpty()) append(" (").append(deltaText).append(')')
            }
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = kind.icon,
                contentDescription = null,
                tint = kind.tint,
                modifier = Modifier.size(11.dp),
            )
            Text(
                text = shortLabel,
                color = TextMuted,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = valueText,
                color = TextPrimary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            if (!deltaText.isNullOrEmpty()) {
                Text(
                    text = deltaText,
                    color = deltaColor,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RigModulesBrowser(
    currentArmAttachment: ArmAttachment,
    currentArmorPlating: ArmorPlating,
    onEquipArm: (ArmAttachment) -> Unit,
    onEquipArmor: (ArmorPlating) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("rig_modules_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "ARM WEAPON",
            color = TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ArmAttachment.entries.forEach { arm ->
                val selected = currentArmAttachment == arm
                val accent = armAccentColor(arm)
                val title = stringResource(arm.titleRes)
                val shortName = when (arm) {
                    ArmAttachment.ROTARY_AUTOCANNON -> "Autocannon"
                    ArmAttachment.TWIN_PLASMA_LANCE -> "Plasma"
                    ArmAttachment.HEAVY_SIEGE_GAUNTLET -> "Siege"
                }
                Surface(
                    onClick = { onEquipArm(arm) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accent.copy(alpha = 0.18f) else CharcoalBase.copy(alpha = 0.85f),
                    border = BorderStroke(if (selected) 1.8.dp else 1.dp, if (selected) accent else CharcoalBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(78.dp)
                        .testTag("garage_arm_${arm.name.lowercase()}")
                        .semantics { contentDescription = title },
                ) {
                    Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .align(Alignment.TopEnd)
                                    .background(StatusSuccess, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = SlateObsidian, modifier = Modifier.size(10.dp))
                            }
                        }
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            ArmModuleSchematicIcon(
                                attachment = arm,
                                accentColor = if (selected) accent else TextMuted,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = shortName,
                                color = TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "MAG ${arm.magazineCapacity}",
                                color = IndustrialCyan,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = "CHASSIS ARMOR",
            color = TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ArmorPlating.entries.forEach { armor ->
                val selected = currentArmorPlating == armor
                val accent = armorAccentColor(armor)
                val title = stringResource(armor.titleRes)
                val shortName = when (armor) {
                    ArmorPlating.STANDARD_CHASSIS -> "Standard"
                    ArmorPlating.REINFORCED_BULWARK -> "Bulwark"
                    ArmorPlating.JUGGERNAUT_SIEGE -> "Juggernaut"
                }
                Surface(
                    onClick = { onEquipArmor(armor) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) accent.copy(alpha = 0.18f) else CharcoalBase.copy(alpha = 0.85f),
                    border = BorderStroke(if (selected) 1.8.dp else 1.dp, if (selected) accent else CharcoalBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(78.dp)
                        .testTag("garage_armor_${armor.name.lowercase()}")
                        .semantics { contentDescription = title },
                ) {
                    Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                        if (selected) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .align(Alignment.TopEnd)
                                    .background(StatusSuccess, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = SlateObsidian, modifier = Modifier.size(10.dp))
                            }
                        }
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            ArmorModuleSchematicIcon(
                                plating = armor,
                                accentColor = if (selected) accent else TextMuted,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = shortName,
                                color = TextPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "T${armor.tierLevel} • ${(armor.speedMultiplier * 100).toInt()}%",
                                color = IndustrialYellowBright,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
