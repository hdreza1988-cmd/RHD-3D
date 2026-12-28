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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.equipment.CombineValidation
import com.example.game.equipment.EquipmentComparison
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.UpgradePreview
import com.example.ui.components.CombineForgeIcon
import com.example.ui.components.EquipmentSlotIcon
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.tacticalAmberActionBrush
import com.example.ui.components.tacticalElevatedBrush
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
import com.example.ui.theme.StatusForgePurple
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private enum class ForgeMode {
    UPGRADE,
    COMBINE,
}

/**
 * Clean, icon-first Forge tab split into 2 compact sub-modes:
 *  - Upgrade (+1 level, free)
 *  - Combine (3 -> 1 higher rarity, free)
 * Uses visual item grids and numeric deltas instead of explanatory prose blocks.
 */
@OptIn(ExperimentalLayoutApi::class)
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
    var mode by remember { mutableStateOf(ForgeMode.UPGRADE) }
    val equippedIdSet = remember(equippedIdsBySlot) { equippedIdsBySlot.values.filterNotNull().toSet() }
    val byId = remember(allEquipment) { allEquipment.associateBy { it.id } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(10.dp)
            .testTag("garage_forge_root"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 1. Clean 2-Mode Icon Switcher (Upgrade +1 | Combine 3->1)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                onClick = { mode = ForgeMode.UPGRADE },
                color = if (mode == ForgeMode.UPGRADE) IndustrialCyan.copy(alpha = 0.22f) else CharcoalElevated.copy(alpha = 0.55f),
                border = BorderStroke(
                    if (mode == ForgeMode.UPGRADE) 1.5.dp else 1.dp,
                    if (mode == ForgeMode.UPGRADE) IndustrialCyan else CharcoalBorder,
                ),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("forge_mode_upgrade")
                    .semantics { contentDescription = "Upgrade Mode" },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                        contentDescription = null,
                        tint = if (mode == ForgeMode.UPGRADE) IndustrialCyan else TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "+1",
                        color = if (mode == ForgeMode.UPGRADE) TextPrimary else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }

            Surface(
                onClick = { mode = ForgeMode.COMBINE },
                color = if (mode == ForgeMode.COMBINE) StatusForgePurple.copy(alpha = 0.24f) else CharcoalElevated.copy(alpha = 0.55f),
                border = BorderStroke(
                    if (mode == ForgeMode.COMBINE) 1.5.dp else 1.dp,
                    if (mode == ForgeMode.COMBINE) StatusForgePurple else CharcoalBorder,
                ),
                shape = RoundedCornerShape(9.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("forge_mode_combine")
                    .semantics { contentDescription = "Combine 3 to 1 Mode" },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    CombineForgeIcon(
                        tint = if (mode == ForgeMode.COMBINE) StatusForgePurple else TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "3→1",
                        color = if (mode == ForgeMode.COMBINE) TextPrimary else TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
        }

        if (mode == ForgeMode.UPGRADE) {
            // --- UPGRADE STATION ---
            if (forgeUpgradePreview != null) {
                val item = forgeUpgradePreview.item
                val rCol = rarityColor(item.rarity)
                Surface(
                    color = Color.Transparent,
                    border = BorderStroke(1.3.dp, rCol.copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .background(tacticalElevatedBrush())
                            .topSpecularSheen(color = rCol.copy(alpha = 0.35f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = CharcoalBase,
                                border = BorderStroke(1.dp, rCol.copy(alpha = 0.7f)),
                                modifier = Modifier.size(42.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    EquipmentSlotIcon(slot = item.slot, tint = rCol, modifier = Modifier.size(26.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.displayTitle,
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    RarityBadge(rarity = item.rarity)
                                    Text(
                                        text = "${item.clampedLevel}→${forgeUpgradePreview.nextLevel}/${item.rarity.maxLevel}",
                                        color = if (forgeUpgradePreview.isMaxLevel) IndustrialYellowBright else StatusSuccess,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            Surface(
                                onClick = { onUpgradeItemFree(item.id) },
                                enabled = forgeUpgradePreview.canUpgrade,
                                color = Color.Transparent,
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (forgeUpgradePreview.canUpgrade) IndustrialYellowBright else CharcoalBorder,
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("forge_upgrade_action_button")
                                    .semantics {
                                        contentDescription = if (forgeUpgradePreview.isMaxLevel) "Max Level" else "Upgrade +1 Free"
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .background(
                                            if (forgeUpgradePreview.canUpgrade) {
                                                tacticalAmberActionBrush()
                                            } else {
                                                Brush.verticalGradient(listOf(CharcoalBase, CharcoalBase))
                                            },
                                        )
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                        contentDescription = null,
                                        tint = if (forgeUpgradePreview.canUpgrade) SlateObsidian else TextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = if (forgeUpgradePreview.isMaxLevel) "MAX" else "+1",
                                        color = if (forgeUpgradePreview.canUpgrade) SlateObsidian else TextMuted,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                        }

                        CompactStatDeltaGrid(
                            comparison = EquipmentComparison(
                                current = forgeUpgradePreview.beforeStats,
                                candidate = forgeUpgradePreview.afterStats,
                                delta = forgeUpgradePreview.deltaStats,
                            ),
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                contentPadding = PaddingValues(bottom = 6.dp),
            ) {
                item {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        allEquipment.forEach { item ->
                            VisualEquipmentItemCard(
                                item = item,
                                isEquipped = item.id in equippedIdSet,
                                isSelected = forgeUpgradeTargetId == item.id,
                                onClick = { onSelectForgeUpgradeTarget(item.id) },
                                selectionColor = IndustrialCyan,
                                tag = "forge_upgrade_select_${item.id}",
                                showSlotMiniIcon = true,
                            )
                        }
                    }
                }
            }
        } else {
            // --- 3->1 COMBINE STATION ---
            Surface(
                color = Color.Transparent,
                border = BorderStroke(1.3.dp, StatusForgePurple.copy(alpha = 0.72f)),
                shape = RoundedCornerShape(11.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .background(tacticalElevatedBrush())
                        .topSpecularSheen(color = StatusForgePurple.copy(alpha = 0.35f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Formula slot row: [1] [2] [3] -> [Result] [Clear]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        for (idx in 0 until 3) {
                            val selected = forgeCombineSelectedIds.getOrNull(idx)?.let { byId[it] }
                            CombineSlotBox(
                                item = selected,
                                accent = StatusForgePurple,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = StatusForgePurple,
                            modifier = Modifier.size(16.dp),
                        )
                        CombineSlotBox(
                            item = forgeCombineValidation?.previewResult,
                            accent = if (forgeCombineValidation?.isValid == true) StatusSuccess else CharcoalBorder,
                            modifier = Modifier.weight(1f),
                        )
                        if (forgeCombineSelectedIds.isNotEmpty()) {
                            IndustrialIconButton(
                                onClick = onClearCombineSelection,
                                label = "Clear selection",
                                icon = Icons.Filled.Close,
                                contentColor = StatusDanger,
                                touchSize = 48.dp,
                                iconSize = 18.dp,
                                tag = "forge_clear_combine_button",
                            )
                        }
                    }

                    // Status + Combine Action
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val isValid = forgeCombineValidation?.isValid == true
                        Surface(
                            color = when {
                                forgeCombineValidation == null -> CharcoalBase
                                isValid -> StatusSuccess.copy(alpha = 0.14f)
                                else -> StatusDanger.copy(alpha = 0.14f)
                            },
                            shape = RoundedCornerShape(7.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (isValid) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (forgeCombineValidation == null) TextMuted else if (isValid) StatusSuccess else StatusDanger,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = forgeCombineValidation?.let {
                                        if (isValid && it.previewResult != null) {
                                            "${it.previewResult.rarity.shortCode} Lv.${it.previewResult.clampedLevel}"
                                        } else {
                                            "${forgeCombineSelectedIds.size}/3"
                                        }
                                    } ?: "${forgeCombineSelectedIds.size}/3",
                                    color = if (isValid) StatusSuccess else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                        }

                        Surface(
                            onClick = onExecuteCombine,
                            enabled = isValid,
                            color = if (isValid) StatusForgePurple else CharcoalBase,
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("execute_combine_button")
                                .semantics { contentDescription = "Combine 3 to 1 Free" },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                CombineForgeIcon(
                                    tint = if (isValid) Color.White else TextMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "3→1",
                                    color = if (isValid) Color.White else TextMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }
            }

            // Combinable Visual Item Grid
            val combinableItems = remember(allEquipment, equippedIdSet) {
                allEquipment.filter { it.id !in equippedIdSet && !it.isLocked && it.rarity != EquipmentRarity.MYTHIC }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                contentPadding = PaddingValues(bottom = 6.dp),
            ) {
                item {
                    if (combinableItems.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CombineForgeIcon(tint = CharcoalBorder, modifier = Modifier.size(34.dp))
                        }
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            combinableItems.forEach { item ->
                                VisualEquipmentItemCard(
                                    item = item,
                                    isEquipped = false,
                                    isSelected = item.id in forgeCombineSelectedIds,
                                    onClick = { onToggleCombineSelection(item.id) },
                                    selectionColor = StatusForgePurple,
                                    tag = "forge_combine_item_${item.id}",
                                    showSlotMiniIcon = true,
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
private fun CombineSlotBox(
    item: EquipmentInstance?,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val borderCol = if (item != null) rarityColor(item.rarity) else accent.copy(alpha = 0.55f)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = CharcoalBase,
        border = BorderStroke(1.dp, borderCol),
        modifier = modifier.height(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
            if (item != null) {
                EquipmentSlotIcon(
                    slot = item.slot,
                    tint = rarityColor(item.rarity),
                    modifier = Modifier.size(24.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(CharcoalBorder, RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}
