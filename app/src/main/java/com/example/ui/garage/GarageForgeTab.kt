package com.example.ui.garage

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.CombineValidation
import com.example.game.equipment.EquipmentConfig
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.UpgradePreview

@Composable
fun GarageForgeTab(
    allEquipment: List<EquipmentInstance>,
    equippedIdsBySlot: Map<EquipmentSlot, String?>,
    forgeUpgradeTargetId: String?,
    forgeUpgradePreview: UpgradePreview?,
    onSelectForgeUpgradeTarget: (String) -> Unit,
    onUpgradeItemFree: (String) -> Unit,
    forgeCombineSelectedIds: List<String>,
    forgeCombineValidation: CombineValidation?,
    onToggleCombineSelection: (String) -> Unit,
    onClearCombineSelection: () -> Unit,
    onExecuteCombine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val equippedIdSet = rememberEquippedSet(equippedIdsBySlot)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("garage_forge_root"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Free Development Mode Notice
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1710)),
                border = BorderStroke(1.dp, Color(0xFFF5A623).copy(alpha = 0.6f)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "FORGE & UPGRADE STATION (${EquipmentConfig.devModeLabel})",
                        color = Color(0xFFF5A623),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "All upgrades and 3→1 combining are completely free with zero credit or currency costs.",
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                    )
                }
            }
        }

        // --- 1. FREE +1 UPGRADE STATION ---
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141820)),
                border = BorderStroke(1.dp, Color(0xFF2A323D)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "FREE +1 RARITY LEVEL UPGRADE",
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (forgeUpgradePreview != null) {
                        val item = forgeUpgradePreview.item
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(text = item.displayTitle, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    RarityBadge(rarity = item.rarity)
                                    Text(
                                        text = "Lv. ${item.clampedLevel} → ${forgeUpgradePreview.nextLevel} (Max ${item.rarity.maxLevel})",
                                        color = Color(0xFF34D399),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            Button(
                                onClick = { onUpgradeItemFree(item.id) },
                                enabled = forgeUpgradePreview.canUpgrade,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE36D24)),
                                modifier = Modifier.height(36.dp).testTag("forge_upgrade_action_button"),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = if (forgeUpgradePreview.isMaxLevel) "Max Lv" else "Upgrade (+1)",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        StatsComparisonPanel(
                            comparison = com.example.game.equipment.EquipmentComparison(
                                current = forgeUpgradePreview.beforeStats,
                                candidate = forgeUpgradePreview.afterStats,
                                delta = forgeUpgradePreview.deltaStats,
                            ),
                        )
                    } else {
                        Text(text = "Select an item from inventory below to preview upgrade.", color = Color(0xFF64748B), fontSize = 12.sp)
                    }
                }
            }
        }

        // Inventory Selector for Upgrade Target
        item {
            Text(
                text = "SELECT ITEM TO UPGRADE",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        items(allEquipment, key = { "upg_${it.id}" }) { item ->
            val isSelected = forgeUpgradeTargetId == item.id
            Card(
                colors = CardDefaults.cardColors(containerColor = if (isSelected) Color(0xFF222834) else Color(0xFF11151C)),
                border = BorderStroke(1.dp, if (isSelected) Color(0xFF38BDF8) else Color(0xFF2A323D)),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectForgeUpgradeTarget(item.id) }
                    .testTag("forge_upgrade_select_${item.id}"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(text = item.displayTitle, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(text = "Lv. ${item.clampedLevel}/${item.rarity.maxLevel}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    }
                    RarityBadge(rarity = item.rarity)
                }
            }
        }

        // --- 2. OPTIONAL 3→1 COMBINE FORGE ---
        item {
            Spacer(modifier = Modifier.height(10.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141820)),
                border = BorderStroke(1.dp, Color(0xFFA855F7).copy(alpha = 0.5f)),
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
                            text = "OPTIONAL 3→1 COMBINE FORGE",
                            color = Color(0xFFA855F7),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (forgeCombineSelectedIds.isNotEmpty()) {
                            TextButton(onClick = onClearCombineSelection) {
                                Text(text = "Clear (${forgeCombineSelectedIds.size}/3)", color = Color(0xFFFB7185), fontSize = 11.sp)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Select 3 unequipped, unlocked items of the same slot & rarity to forge 1 higher rarity item free.",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    if (forgeCombineValidation != null) {
                        Surface(
                            color = if (forgeCombineValidation.isValid) Color(0xFF34D399).copy(alpha = 0.15f) else Color(0xFFFB7185).copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = forgeCombineValidation.message,
                                color = if (forgeCombineValidation.isValid) Color(0xFF34D399) else Color(0xFFFB7185),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                        if (forgeCombineValidation.isValid && forgeCombineValidation.previewResult != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            val res = forgeCombineValidation.previewResult
                            Text(
                                text = "Result Preview: ${res.displayTitle} (Lv.${res.clampedLevel})",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onExecuteCombine,
                            enabled = forgeCombineValidation.isValid,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7)),
                            modifier = Modifier.fillMaxWidth().height(42.dp).testTag("execute_combine_button"),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(text = "EXECUTE 3→1 COMBINE (FREE)", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(text = "Select 3 items from inventory below.", color = Color(0xFF64748B), fontSize = 12.sp)
                    }
                }
            }
        }

        // Inventory Selector for Combine Inputs
        item {
            Text(
                text = "SELECT 3 ITEMS FOR COMBINING",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        val combinableItems = allEquipment.filter { it.id !in equippedIdSet && !it.isLocked && it.rarity != com.example.game.equipment.EquipmentRarity.MYTHIC }
        if (combinableItems.isEmpty()) {
            item {
                Text(text = "No unequipped un-locked non-Mythic items available. Fabricate some free in Loadout!", color = Color(0xFF64748B), fontSize = 12.sp)
            }
        } else {
            items(combinableItems, key = { "cmb_${it.id}" }) { item ->
                val isSelected = item.id in forgeCombineSelectedIds
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (isSelected) Color(0xFF2A1C38) else Color(0xFF11151C)),
                    border = BorderStroke(1.dp, if (isSelected) Color(0xFFA855F7) else Color(0xFF2A323D)),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleCombineSelection(item.id) }
                        .testTag("forge_combine_item_${item.id}"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(text = item.displayTitle, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(text = "Lv. ${item.clampedLevel} • ${item.slot.shortLabel}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RarityBadge(rarity = item.rarity)
                            if (isSelected) {
                                Surface(
                                    color = Color(0xFFA855F7),
                                    shape = RoundedCornerShape(percent = 50),
                                    modifier = Modifier.size(18.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = "✓", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberEquippedSet(equippedIdsBySlot: Map<EquipmentSlot, String?>): Set<String> {
    return androidx.compose.runtime.remember(equippedIdsBySlot) {
        equippedIdsBySlot.values.filterNotNull().toSet()
    }
}
