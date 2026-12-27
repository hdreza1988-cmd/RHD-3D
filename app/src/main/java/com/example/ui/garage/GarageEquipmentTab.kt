package com.example.ui.garage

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.equipment.EquipmentComparison
import com.example.game.equipment.EquipmentConfig
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.EquipmentVisualCatalog
import com.example.game.equipment.SetBonusStatus

@Composable
fun GarageEquipmentTab(
    selectedSlot: EquipmentSlot,
    onSelectSlot: (EquipmentSlot) -> Unit,
    equippedBySlot: Map<EquipmentSlot, EquipmentInstance?>,
    allEquipment: List<EquipmentInstance>,
    previewCandidate: EquipmentInstance?,
    previewComparison: EquipmentComparison?,
    onPreviewCandidate: (EquipmentInstance) -> Unit,
    onConfirmEquip: () -> Unit,
    onUnequipSlot: (EquipmentSlot) -> Unit,
    onCraftFreeVariant: (EquipmentSlot, EquipmentSet, EquipmentRarity, String) -> Unit,
    onApplySetPreset: (EquipmentSet, EquipmentRarity) -> Unit,
    activeSetStatuses: List<SetBonusStatus>,
    currentArmAttachment: ArmAttachment,
    currentArmorPlating: ArmorPlating,
    onEquipArm: (ArmAttachment) -> Unit,
    onEquipArmor: (ArmorPlating) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = remember { LazyListState() }
    val quickFling = remember {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                scrollBy(initialVelocity * 0.05f)
                return 0f
            }
        }
    }
    LazyColumn(
        state = listState,
        flingBehavior = quickFling,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("modular_garage_scroll"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // --- PRIMARY ARM & ARMOR MODULES (Displayed immediately on opening) ---
        item {
            Text(
                text = "ARM WEAPON SYSTEMS",
                color = Color(0xFFF5A623),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(ArmAttachment.ROTARY_AUTOCANNON, ArmAttachment.TWIN_PLASMA_LANCE).forEach { arm ->
                    val isSelectedArm = currentArmAttachment == arm
                    val tag = when (arm) {
                        ArmAttachment.ROTARY_AUTOCANNON -> "garage_arm_rotary_autocannon"
                        ArmAttachment.TWIN_PLASMA_LANCE -> "garage_arm_twin_plasma_lance"
                        else -> ""
                    }
                    Button(
                        onClick = { onEquipArm(arm) },
                        colors = ButtonDefaults.buttonColors(containerColor = if (isSelectedArm) Color(0xFFE36D24) else Color(0xFF1E232B)),
                        modifier = Modifier.fillMaxWidth().height(36.dp).testTag(tag),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(text = stringResource(arm.titleRes), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            Text(
                text = "ARMOR PLATING TIERS",
                color = Color(0xFFF5A623),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(ArmorPlating.STANDARD_CHASSIS, ArmorPlating.REINFORCED_BULWARK).forEach { armor ->
                    val isSelectedArmor = currentArmorPlating == armor
                    val tag = when (armor) {
                        ArmorPlating.STANDARD_CHASSIS -> "garage_armor_standard_chassis"
                        ArmorPlating.REINFORCED_BULWARK -> "garage_armor_reinforced_bulwark"
                        else -> ""
                    }
                    Button(
                        onClick = { onEquipArmor(armor) },
                        colors = ButtonDefaults.buttonColors(containerColor = if (isSelectedArmor) Color(0xFFE36D24) else Color(0xFF1E232B)),
                        modifier = Modifier.fillMaxWidth().height(36.dp).testTag(tag),
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(text = stringResource(armor.titleRes), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // --- HEAVY SIEGE MODULES (Revealed on swipe / scroll) ---
        item {
            Spacer(modifier = Modifier.height(40.dp))
            Text(
                text = "HEAVY SIEGE CONFIGURATIONS",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val heavyArm = ArmAttachment.HEAVY_SIEGE_GAUNTLET
                val isSelectedArm = currentArmAttachment == heavyArm
                Button(
                    onClick = { onEquipArm(heavyArm) },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isSelectedArm) Color(0xFFE36D24) else Color(0xFF1E232B)),
                    modifier = Modifier.fillMaxWidth().height(40.dp).testTag("garage_arm_heavy_siege_gauntlet"),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(text = stringResource(heavyArm.titleRes), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                val heavyArmor = ArmorPlating.JUGGERNAUT_SIEGE
                val isSelectedArmor = currentArmorPlating == heavyArmor
                Button(
                    onClick = { onEquipArmor(heavyArmor) },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isSelectedArmor) Color(0xFFE36D24) else Color(0xFF1E232B)),
                    modifier = Modifier.fillMaxWidth().height(40.dp).testTag("garage_armor_juggernaut_siege"),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(text = stringResource(heavyArmor.titleRes), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Free Development Mode Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1710)),
                border = BorderStroke(1.dp, Color(0xFFF5A623).copy(alpha = 0.6f)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = EquipmentConfig.devModeLabel,
                            color = Color(0xFFF5A623),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "All 5 slots, 20 variants, 6 rarities & 4 sets unlocked free",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp,
                        )
                    }
                    Surface(
                        color = Color(0xFF34D399).copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text(
                            text = "100% FREE",
                            color = Color(0xFF34D399),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        // 5 Slot Selector Tabs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EquipmentSlot.entries.forEach { slot ->
                    val isEquipped = equippedBySlot[slot] != null
                    SlotTabButton(
                        slot = slot,
                        isSelected = slot == selectedSlot,
                        isEquipped = isEquipped,
                        onClick = { onSelectSlot(slot) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Currently Equipped Item in Selected Slot
        item {
            val equippedItem = equippedBySlot[selectedSlot]
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141820)),
                border = BorderStroke(1.dp, if (equippedItem != null) rarityColor(equippedItem.rarity) else Color(0xFF2C333D)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("equipped_card_${selectedSlot.name.lowercase()}"),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "EQUIPPED ${selectedSlot.displayName.uppercase()}",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (equippedItem != null) {
                            RarityBadge(rarity = equippedItem.rarity)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (equippedItem != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = equippedItem.displayTitle,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SetBadge(set = equippedItem.set)
                                    Text(
                                        text = "Lv. ${equippedItem.clampedLevel} / ${equippedItem.rarity.maxLevel}",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { onUnequipSlot(selectedSlot) },
                                modifier = Modifier.height(36.dp).testTag("unequip_${selectedSlot.name.lowercase()}_button"),
                                border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.7f)),
                            ) {
                                Text(text = "Unequip", color = Color(0xFFFB7185), fontSize = 11.sp)
                            }
                        }
                    } else {
                        Text(
                            text = "Slot empty (Bare skeleton frame)",
                            color = Color(0xFF64748B),
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        // Candidate Preview & Comparison (if any)
        if (previewCandidate != null && previewComparison != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF181C25)),
                    border = BorderStroke(1.5.dp, Color(0xFFF5A623)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "INSPECTING CANDIDATE",
                                color = Color(0xFFF5A623),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            RarityBadge(rarity = previewCandidate.rarity)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = previewCandidate.displayTitle,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        StatsComparisonPanel(comparison = previewComparison)
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onConfirmEquip,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE36D24)),
                            modifier = Modifier.fillMaxWidth().height(44.dp).testTag("confirm_equip_button"),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(text = "CONFIRM EQUIP (${previewCandidate.displayTitle})", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Available Inventory Items for Selected Slot
        item {
            Text(
                text = "AVAILABLE ${selectedSlot.displayName.uppercase()} INVENTORY & VARIANTS",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        val slotInventory = allEquipment.filter { it.slot == selectedSlot }
        if (slotInventory.isEmpty()) {
            item {
                Text(
                    text = "No items in inventory for this slot. Fabricate below free!",
                    color = Color(0xFF64748B),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        } else {
            items(slotInventory, key = { it.id }) { item ->
                val isSelectedCandidate = previewCandidate?.id == item.id
                val isCurrentlyEquipped = equippedBySlot[selectedSlot]?.id == item.id
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (isSelectedCandidate) Color(0xFF222834) else Color(0xFF11151C)),
                    border = BorderStroke(1.dp, if (isSelectedCandidate) Color(0xFFF5A623) else if (isCurrentlyEquipped) Color(0xFF34D399) else Color(0xFF2A323D)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPreviewCandidate(item) }
                        .testTag("inventory_item_${item.id}"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = item.displayTitle,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                RarityBadge(rarity = item.rarity)
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SetBadge(set = item.set)
                                Text(
                                    text = "Lv. ${item.clampedLevel}",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                )
                                if (isCurrentlyEquipped) {
                                    Text(
                                        text = "• EQUIPPED",
                                        color = Color(0xFF34D399),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        Button(
                            onClick = { onPreviewCandidate(item) },
                            colors = ButtonDefaults.buttonColors(containerColor = if (isSelectedCandidate) Color(0xFFF5A623) else Color(0xFF2A323D)),
                            modifier = Modifier.height(34.dp),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = if (isSelectedCandidate) "Inspecting" else "Inspect",
                                color = if (isSelectedCandidate) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Quick Free Development Fabricator & Set Presets
        item {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = "FREE FABRICATOR (INSTANT CRAFT ANY VARIANT)",
                    color = Color(0xFFF5A623),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EquipmentSet.entries.forEach { setOption ->
                        OutlinedButton(
                            onClick = {
                                val defVar = EquipmentVisualCatalog.defaultVariantFor(selectedSlot, setOption)
                                onCraftFreeVariant(selectedSlot, setOption, EquipmentRarity.LEGENDARY, defVar.id)
                            },
                            modifier = Modifier.weight(1f).height(36.dp),
                            border = BorderStroke(1.dp, setPrimaryColor(setOption)),
                        ) {
                            Text(text = setOption.shortCode, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Set Bonus Summary Card
        item {
            Spacer(modifier = Modifier.height(4.dp))
            SetBonusSummaryCard(activeStatuses = activeSetStatuses)
        }
    }
}
