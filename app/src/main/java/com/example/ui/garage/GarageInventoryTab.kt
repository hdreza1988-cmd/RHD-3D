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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.game.equipment.EquipmentSlot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.equipment.AuxiliaryInventoryItem
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.InventoryCategory
import com.example.game.equipment.InventoryFilter
import com.example.game.equipment.InventorySortOption

@Composable
fun GarageInventoryTab(
    selectedCategory: InventoryCategory,
    onSelectCategory: (InventoryCategory) -> Unit,
    filteredEquipment: List<EquipmentInstance>,
    auxiliaryItems: List<AuxiliaryInventoryItem>,
    equippedIdsBySlot: Map<EquipmentSlot, String?>,
    filter: InventoryFilter,
    sort: InventorySortOption,
    onUpdateFilter: (InventoryFilter) -> Unit,
    onUpdateSort: (InventorySortOption) -> Unit,
    onEquipItem: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onSalvageItem: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var salvageTargetItem by remember { mutableStateOf<EquipmentInstance?>(null) }
    val equippedIdSet = remember(equippedIdsBySlot) { equippedIdsBySlot.values.filterNotNull().toSet() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(12.dp)
            .testTag("garage_inventory_root"),
    ) {
        // Category Selector Tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            InventoryCategory.entries.forEach { cat ->
                val isSelected = cat == selectedCategory
                Surface(
                    onClick = { onSelectCategory(cat) },
                    color = if (isSelected) Color(0xFFE36D24) else Color(0xFF1E232B),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (isSelected) Color(0xFFF5A623) else Color(0xFF2C333D)),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .testTag("inv_cat_${cat.name.lowercase()}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = cat.shortLabel,
                            color = if (isSelected) Color.White else Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (selectedCategory == InventoryCategory.EQUIPMENT) {
            // Search Bar & Filter options
            TextField(
                value = filter.searchQuery,
                onValueChange = { onUpdateFilter(filter.copy(searchQuery = it)) },
                placeholder = { Text("Search equipment...", color = Color(0xFF64748B), fontSize = 12.sp) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF11151C),
                    unfocusedContainerColor = Color(0xFF11151C),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("inventory_search_input"),
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Sort & Quick Filters Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${filteredEquipment.size} Items Found",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            val nextSort = when (sort) {
                                InventorySortOption.RARITY_DESC -> InventorySortOption.LEVEL_DESC
                                InventorySortOption.LEVEL_DESC -> InventorySortOption.NAME_ASC
                                InventorySortOption.NAME_ASC -> InventorySortOption.NEWEST_DESC
                                InventorySortOption.NEWEST_DESC -> InventorySortOption.RARITY_DESC
                            }
                            onUpdateSort(nextSort)
                        },
                        modifier = Modifier.height(32.dp),
                        border = BorderStroke(1.dp, Color(0xFF2C333D)),
                    ) {
                        Text(text = "Sort: ${sort.displayName}", color = Color.White, fontSize = 10.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Equipment LazyColumn
            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filteredEquipment, key = { it.id }) { item ->
                    val isEquipped = item.id in equippedIdSet
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF11151C)),
                        border = BorderStroke(1.dp, if (item.isLocked) Color(0xFFF5A623).copy(alpha = 0.5f) else Color(0xFF2A323D)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("inventory_gear_card_${item.id}"),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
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
                                if (item.isLocked) {
                                    Text(text = "🔒", fontSize = 12.sp)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SetBadge(set = item.set)
                                    Text(text = "Lv. ${item.clampedLevel} / ${item.rarity.maxLevel}", color = Color(0xFF38BDF8), fontSize = 11.sp)
                                    if (isEquipped) {
                                        Text(text = "• EQUIPPED", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (!isEquipped) {
                                        Button(
                                            onClick = { onEquipItem(item.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE36D24)),
                                            modifier = Modifier.height(30.dp),
                                            shape = RoundedCornerShape(4.dp),
                                        ) {
                                            Text(text = "Equip", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onToggleLock(item.id) },
                                        modifier = Modifier.height(30.dp),
                                    ) {
                                        Text(text = if (item.isLocked) "Unlock" else "Lock", color = Color.White, fontSize = 10.sp)
                                    }
                                    if (!isEquipped && !item.isLocked) {
                                        OutlinedButton(
                                            onClick = { salvageTargetItem = item },
                                            modifier = Modifier.height(30.dp),
                                            border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.5f)),
                                        ) {
                                            Text(text = "Salvage", color = Color(0xFFFB7185), fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Auxiliary Categories (Materials, Resources, Consumables, Collectibles)
            val filteredAux = auxiliaryItems.filter { it.category == selectedCategory }
            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filteredAux, key = { it.id }) { aux ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF11151C)),
                        border = BorderStroke(1.dp, Color(0xFF2A323D)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = aux.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    RarityBadge(rarity = aux.rarity)
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(text = aux.description, color = Color(0xFF94A3B8), fontSize = 11.sp)
                            }
                            Surface(
                                color = Color(0xFF222834),
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = "x${aux.quantity}",
                                    color = Color(0xFF34D399),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Salvage Confirmation Dialog
    if (salvageTargetItem != null) {
        val target = salvageTargetItem!!
        AlertDialog(
            onDismissRequest = { salvageTargetItem = null },
            title = { Text(text = "Salvage ${target.displayTitle}?", color = Color.White) },
            text = { Text(text = "Salvaging will convert this item into upgrade materials and scrap metal. Free Development Mode guarantees you can fabricate replacements anytime.", color = Color(0xFF94A3B8)) },
            confirmButton = {
                Button(
                    onClick = {
                        onSalvageItem(target.id)
                        salvageTargetItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFB7185)),
                ) {
                    Text(text = "Confirm Salvage", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { salvageTargetItem = null }) {
                    Text(text = "Cancel", color = Color(0xFF94A3B8))
                }
            },
            containerColor = Color(0xFF141820),
        )
    }
}
