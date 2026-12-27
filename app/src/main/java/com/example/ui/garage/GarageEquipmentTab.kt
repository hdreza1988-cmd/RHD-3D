package com.example.ui.garage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.equipment.EquipmentComparison
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.EquipmentVisualCatalog
import com.example.game.equipment.SetBonusStatus
import com.example.ui.components.ArmModuleSchematicIcon
import com.example.ui.components.ArmorModuleSchematicIcon
import com.example.ui.components.EquipmentSetEmblem
import com.example.ui.components.EquipmentSlotIcon
import com.example.ui.components.IndustrialIconButton
import com.example.ui.lobby.armAccentColor
import com.example.ui.lobby.armorAccentColor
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

/**
 * Icon-first Loadout tab. Shows all 3 arm attachments and 3 armor plating tiers as compact
 * schematic buttons, active slot visual cards, set bonus progress chips, and a dedicated
 * detail/compare panel revealed only when an item is selected.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    var inspectEquipped by remember(selectedSlot) { mutableStateOf(false) }
    var salvageTarget by remember { mutableStateOf<EquipmentInstance?>(null) }

    val equippedItem = equippedBySlot[selectedSlot]
    val slotInventory = remember(allEquipment, selectedSlot) {
        allEquipment.filter { it.slot == selectedSlot }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("modular_garage_scroll"),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1. Compact Arm & Armor Schematic Icon Strips (all 3+3 immediately accessible)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ArmAttachment.entries.forEach { arm ->
                    val selected = currentArmAttachment == arm
                    val accent = armAccentColor(arm)
                    val label = stringResource(arm.titleRes)
                    Surface(
                        onClick = { onEquipArm(arm) },
                        color = if (selected) accent.copy(alpha = 0.20f) else CharcoalElevated.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) accent else CharcoalBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("garage_arm_${arm.name.lowercase()}")
                            .semantics { contentDescription = label },
                    ) {
                        Box(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                            ArmModuleSchematicIcon(
                                attachment = arm,
                                accentColor = if (selected) accent else TextMuted,
                                modifier = Modifier
                                    .size(30.dp)
                                    .align(Alignment.Center),
                            )
                            Text(
                                text = "${arm.magazineCapacity}",
                                color = if (selected) TextPrimary else TextSecondary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.BottomStart),
                            )
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .align(Alignment.TopEnd)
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

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ArmorPlating.entries.forEach { armor ->
                    val selected = currentArmorPlating == armor
                    val accent = armorAccentColor(armor)
                    val label = stringResource(armor.titleRes)
                    Surface(
                        onClick = { onEquipArmor(armor) },
                        color = if (selected) accent.copy(alpha = 0.20f) else CharcoalElevated.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(if (selected) 1.6.dp else 1.dp, if (selected) accent else CharcoalBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("garage_armor_${armor.name.lowercase()}")
                            .semantics { contentDescription = label },
                    ) {
                        Box(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                            ArmorModuleSchematicIcon(
                                plating = armor,
                                accentColor = if (selected) accent else TextMuted,
                                modifier = Modifier
                                    .size(28.dp)
                                    .align(Alignment.Center),
                            )
                            // Tier indicator dots (1..3)
                            Row(
                                modifier = Modifier.align(Alignment.BottomStart),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                for (tier in 1..3) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 4.dp, height = 4.dp)
                                            .background(
                                                if (tier <= armor.tierLevel) accent else CharcoalBorder,
                                                CircleShape,
                                            ),
                                    )
                                }
                            }
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .align(Alignment.TopEnd)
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

        // 2. Active Slot Compact Strip (with quick info & unequip icon buttons)
        item {
            val rCol = if (equippedItem != null) rarityColor(equippedItem.rarity) else CharcoalBorder
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CharcoalElevated.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, rCol.copy(alpha = if (equippedItem != null) 0.75f else 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("equipped_card_${selectedSlot.name.lowercase()}"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EquipmentSlotIcon(
                        slot = selectedSlot,
                        tint = if (equippedItem != null) rCol else TextMuted,
                        modifier = Modifier.size(24.dp),
                    )
                    if (equippedItem != null) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                RarityBadge(rarity = equippedItem.rarity)
                                SetBadge(set = equippedItem.set, compact = true)
                                Text(
                                    text = "${equippedItem.clampedLevel}/${equippedItem.rarity.maxLevel}",
                                    color = IndustrialCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }
                        IndustrialIconButton(
                            onClick = {
                                if (previewCandidate != null) onClearPreview()
                                inspectEquipped = !inspectEquipped
                            },
                            label = "Details",
                            icon = Icons.Filled.Info,
                            selected = inspectEquipped && previewCandidate == null,
                            touchSize = 48.dp,
                            iconSize = 18.dp,
                            tag = "equipped_details_button",
                        )
                        IndustrialIconButton(
                            onClick = {
                                inspectEquipped = false
                                onUnequipSlot(selectedSlot)
                            },
                            label = "Unequip",
                            icon = Icons.Filled.Close,
                            contentColor = StatusDanger,
                            borderColor = StatusDanger.copy(alpha = 0.5f),
                            touchSize = 48.dp,
                            iconSize = 18.dp,
                            tag = "unequip_${selectedSlot.name.lowercase()}_button",
                        )
                    } else {
                        Text(
                            text = selectedSlot.shortLabel,
                            color = TextMuted,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 3. Dedicated Detail / Compare Panel (shown ONLY when item is selected or inspected)
        if (previewCandidate != null && previewComparison != null) {
            item(key = "preview_detail_${previewCandidate.id}") {
                val isCandEquipped = equippedItem?.id == previewCandidate.id
                EquipmentDetailPanel(
                    item = previewCandidate,
                    isEquipped = isCandEquipped,
                    comparison = if (isCandEquipped) null else previewComparison,
                    onEquipOrConfirm = onConfirmEquip,
                    onUnequip = { onUnequipSlot(selectedSlot) },
                    onToggleLock = { onToggleLock(previewCandidate.id) },
                    onUpgrade = { onUpgradeItem(previewCandidate.id) },
                    onSalvage = { salvageTarget = previewCandidate },
                    onClose = onClearPreview,
                )
            }
        } else if (inspectEquipped && equippedItem != null) {
            item(key = "equipped_detail_${equippedItem.id}") {
                EquipmentDetailPanel(
                    item = equippedItem,
                    isEquipped = true,
                    comparison = null,
                    onEquipOrConfirm = null,
                    onUnequip = {
                        inspectEquipped = false
                        onUnequipSlot(selectedSlot)
                    },
                    onToggleLock = { onToggleLock(equippedItem.id) },
                    onUpgrade = { onUpgradeItem(equippedItem.id) },
                    onSalvage = null,
                    onClose = { inspectEquipped = false },
                )
            }
        }

        // 4. Visual Item Card Grid for Selected Slot
        if (slotInventory.isNotEmpty()) {
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    slotInventory.forEach { item ->
                        VisualEquipmentItemCard(
                            item = item,
                            isEquipped = equippedItem?.id == item.id,
                            isSelected = previewCandidate?.id == item.id,
                            onClick = {
                                inspectEquipped = false
                                onPreviewCandidate(item)
                            },
                            tag = "inventory_item_${item.id}",
                        )
                    }
                }
            }
        }

        // 5. Compact 4-Set Quick Fabricate Row (Free Development Mode)
        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CharcoalElevated.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Free Fabricate",
                        tint = IndustrialYellowBright,
                        modifier = Modifier.size(16.dp),
                    )
                    EquipmentSet.entries.forEach { setOption ->
                        val sCol = setPrimaryColor(setOption)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(sCol.copy(alpha = 0.14f))
                                .clickable {
                                    val defVar = EquipmentVisualCatalog.defaultVariantFor(selectedSlot, setOption)
                                    onCraftFreeVariant(selectedSlot, setOption, EquipmentRarity.LEGENDARY, defVar.id)
                                }
                                .testTag("craft_free_${setOption.name.lowercase()}")
                                .semantics {
                                    contentDescription = "Craft Legendary ${setOption.displayName} ${selectedSlot.displayName}"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Transparent,
                                border = BorderStroke(1.dp, sCol.copy(alpha = 0.75f)),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    EquipmentSetEmblem(set = setOption, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 6. Active Set Bonus Progress Chips
        if (activeSetStatuses.isNotEmpty()) {
            item {
                SetBonusSummaryStrip(activeStatuses = activeSetStatuses)
            }
        }
    }

    if (salvageTarget != null) {
        val target = salvageTarget!!
        AlertDialog(
            onDismissRequest = { salvageTarget = null },
            containerColor = CharcoalPanel,
            title = { Text(text = target.displayTitle, color = TextPrimary, style = MaterialTheme.typography.titleMedium) },
            text = { Text(text = "Salvage this item into upgrade materials?", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onSalvageItem(target.id)
                        salvageTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                ) {
                    Text(text = "Salvage", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { salvageTarget = null }) {
                    Text(text = "Cancel", color = TextSecondary)
                }
            },
        )
    }
}
