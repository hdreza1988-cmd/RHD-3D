package com.example.ui.garage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.equipment.AuxiliaryInventoryItem
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.InventoryCategory
import com.example.game.equipment.InventoryFilter
import com.example.game.equipment.InventorySortOption
import com.example.ui.components.EquipmentSlotIcon
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.RarityPipBadge
import com.example.ui.components.tacticalPanelBrush
import com.example.ui.components.topSpecularSheen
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Clean, icon-first Inventory tab with category icon bar, compact icon filters,
 * visual item card grid, and a dedicated detail panel shown only on selection.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    onUpgradeItem: (String) -> Unit = {},
    onSalvageItem: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedItemId by remember { mutableStateOf<String?>(null) }
    var searchExpanded by remember { mutableStateOf(false) }
    var salvageTargetItem by remember { mutableStateOf<EquipmentInstance?>(null) }

    val equippedIdSet = remember(equippedIdsBySlot) { equippedIdsBySlot.values.filterNotNull().toSet() }
    val selectedItem = remember(filteredEquipment, selectedItemId) {
        filteredEquipment.firstOrNull { it.id == selectedItemId }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
            .testTag("garage_inventory_root"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1. Category Icon Tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            InventoryCategory.entries.forEach { cat ->
                val isSelected = cat == selectedCategory
                val catIcon = when (cat) {
                    InventoryCategory.EQUIPMENT -> Icons.Filled.Inventory2
                    InventoryCategory.UPGRADE_MATERIALS -> Icons.Filled.Build
                    InventoryCategory.RESOURCES -> Icons.Filled.Diamond
                    InventoryCategory.CONSUMABLES -> Icons.Filled.LocalDrink
                    InventoryCategory.COLLECTIBLES -> Icons.Filled.Stars
                }
                IndustrialIconButton(
                    onClick = {
                        onSelectCategory(cat)
                        selectedItemId = null
                    },
                    label = cat.displayName,
                    icon = catIcon,
                    selected = isSelected,
                    containerColor = if (isSelected) IndustrialYellow else CharcoalElevated.copy(alpha = 0.6f),
                    contentColor = if (isSelected) SlateObsidian else TextSecondary,
                    borderColor = if (isSelected) IndustrialYellowBright else CharcoalBorder,
                    tag = "inv_cat_${cat.name.lowercase()}",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (selectedCategory == InventoryCategory.EQUIPMENT) {
            // 2. Compact Icon Filter + Count + Sort Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Slot filter cycler icon
                val nextSlot = when (val s = filter.slot) {
                    null -> EquipmentSlot.HELMET
                    EquipmentSlot.HELMET -> EquipmentSlot.CORE
                    EquipmentSlot.CORE -> EquipmentSlot.ARMS
                    EquipmentSlot.ARMS -> EquipmentSlot.LEGS
                    EquipmentSlot.LEGS -> EquipmentSlot.FEET
                    EquipmentSlot.FEET -> null
                }
                IndustrialIconButton(
                    onClick = { onUpdateFilter(filter.copy(slot = nextSlot)) },
                    label = filter.slot?.displayName ?: "All Slots",
                    selected = filter.slot != null,
                    tag = "inv_filter_slot",
                    customContent = {
                        if (filter.slot != null) {
                            EquipmentSlotIcon(
                                slot = filter.slot,
                                tint = IndustrialYellowBright,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.FilterList,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )

                // Rarity filter dot cycler
                val nextRarity = when (val r = filter.rarity) {
                    null -> EquipmentRarity.COMMON
                    else -> r.nextRarityOrNull()
                }
                IndustrialIconButton(
                    onClick = { onUpdateFilter(filter.copy(rarity = nextRarity)) },
                    label = filter.rarity?.displayName ?: "All Rarities",
                    selected = filter.rarity != null,
                    borderColor = filter.rarity?.let { rarityColor(it) } ?: CharcoalBorder,
                    tag = "inv_filter_rarity",
                    customContent = {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .background(
                                    color = filter.rarity?.let { rarityColor(it) } ?: TextSecondary,
                                    shape = RoundedCornerShape(3.dp),
                                ),
                        )
                    },
                )

                // Locked-only filter toggle
                IndustrialIconButton(
                    onClick = { onUpdateFilter(filter.copy(lockedOnly = !filter.lockedOnly)) },
                    label = "Locked only",
                    icon = Icons.Filled.Lock,
                    selected = filter.lockedOnly,
                    tag = "inv_filter_locked",
                )

                // Search toggle icon
                IndustrialIconButton(
                    onClick = {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded && filter.searchQuery.isNotEmpty()) {
                            onUpdateFilter(filter.copy(searchQuery = ""))
                        }
                    },
                    label = "Search",
                    icon = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                    selected = searchExpanded || filter.searchQuery.isNotEmpty(),
                    tag = "inventory_search_toggle",
                )

                // Sort cycler icon
                val nextSort = when (sort) {
                    InventorySortOption.RARITY_DESC -> InventorySortOption.LEVEL_DESC
                    InventorySortOption.LEVEL_DESC -> InventorySortOption.NAME_ASC
                    InventorySortOption.NAME_ASC -> InventorySortOption.NEWEST_DESC
                    InventorySortOption.NEWEST_DESC -> InventorySortOption.RARITY_DESC
                }
                IndustrialIconButton(
                    onClick = { onUpdateSort(nextSort) },
                    label = "Sort: ${sort.displayName}",
                    icon = Icons.AutoMirrored.Filled.Sort,
                    contentColor = IndustrialCyan,
                    tag = "inv_sort_button",
                )

                // Item count numeric badge
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = CharcoalBase,
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.semantics { contentDescription = "${filteredEquipment.size} items" },
                ) {
                    Text(
                        text = "${filteredEquipment.size}",
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                        maxLines = 1,
                    )
                }
            }

            if (searchExpanded) {
                TextField(
                    value = filter.searchQuery,
                    onValueChange = { onUpdateFilter(filter.copy(searchQuery = it)) },
                    singleLine = true,
                    placeholder = { Text("Filter...", color = TextSecondary, fontSize = 12.sp) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = CharcoalBase,
                        unfocusedContainerColor = CharcoalBase,
                        focusedIndicatorColor = IndustrialYellow,
                        unfocusedIndicatorColor = CharcoalBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inventory_search_input"),
                )
            }

            // 3. Dedicated Detail Panel (appears when an item card is tapped)
            if (selectedItem != null) {
                val isEq = selectedItem.id in equippedIdSet
                EquipmentDetailPanel(
                    item = selectedItem,
                    isEquipped = isEq,
                    comparison = null,
                    onEquipOrConfirm = { onEquipItem(selectedItem.id) },
                    onUnequip = null,
                    onToggleLock = { onToggleLock(selectedItem.id) },
                    onUpgrade = { onUpgradeItem(selectedItem.id) },
                    onSalvage = { salvageTargetItem = selectedItem },
                    onClose = { selectedItemId = null },
                )
            }

            // 4. Scrollable Visual Item Card Grid
            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                contentPadding = PaddingValues(bottom = 6.dp),
            ) {
                item {
                    if (filteredEquipment.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inventory2,
                                contentDescription = "No items",
                                tint = CharcoalBorder,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            filteredEquipment.forEach { item ->
                                VisualEquipmentItemCard(
                                    item = item,
                                    isEquipped = item.id in equippedIdSet,
                                    isSelected = item.id == selectedItemId,
                                    onClick = {
                                        selectedItemId = if (selectedItemId == item.id) null else item.id
                                    },
                                    tag = "inventory_gear_card_${item.id}",
                                    showSlotMiniIcon = true,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Auxiliary Categories (Materials, Resources, Consumables, Collectibles) — clean icon + quantity
            val filteredAux = remember(auxiliaryItems, selectedCategory) {
                auxiliaryItems.filter { it.category == selectedCategory }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filteredAux.size, key = { filteredAux[it].id }) { idx ->
                    val aux = filteredAux[idx]
                    val rCol = rarityColor(aux.rarity)
                    val auxIcon = when (aux.category) {
                        InventoryCategory.UPGRADE_MATERIALS -> Icons.Filled.Build
                        InventoryCategory.RESOURCES -> Icons.Filled.Diamond
                        InventoryCategory.CONSUMABLES -> Icons.Filled.LocalDrink
                        else -> Icons.Filled.Stars
                    }
                    Surface(
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, rCol.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(9.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(tacticalPanelBrush(0.92f))
                                .topSpecularSheen(color = rCol.copy(alpha = 0.28f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = auxIcon,
                                contentDescription = null,
                                tint = rCol,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = aux.name,
                                color = TextPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            RarityPipBadge(rarity = aux.rarity)
                            Surface(
                                color = CharcoalElevated,
                                shape = RoundedCornerShape(6.dp),
                            ) {
                                Text(
                                    text = "x${aux.quantity}",
                                    color = StatusSuccess,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (salvageTargetItem != null) {
        val target = salvageTargetItem!!
        AlertDialog(
            onDismissRequest = { salvageTargetItem = null },
            containerColor = CharcoalPanel,
            title = { Text(text = target.displayTitle, color = TextPrimary, style = MaterialTheme.typography.titleMedium) },
            text = { Text(text = "Salvage into upgrade materials?", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onSalvageItem(target.id)
                        selectedItemId = null
                        salvageTargetItem = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                ) {
                    Text(text = "Salvage", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { salvageTargetItem = null }) {
                    Text(text = "Cancel", color = TextSecondary)
                }
            },
        )
    }
}
