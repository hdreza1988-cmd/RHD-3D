package com.example.ui.garage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.equipment.EquipmentComparison
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.MechAttributes
import com.example.game.equipment.SetBonusStatus
import com.example.ui.components.EquipmentSetEmblem
import com.example.ui.components.EquipmentSlotIcon
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.RarityPipBadge
import com.example.ui.components.StatIconChip
import com.example.ui.components.StatMetricKind
import com.example.ui.components.pulsingBorderGlow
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
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

fun rarityColor(rarity: EquipmentRarity): Color = Color(rarity.colorHex)

fun setPrimaryColor(set: EquipmentSet): Color = Color(set.primaryColorHex)

@Composable
fun RarityBadge(rarity: EquipmentRarity, modifier: Modifier = Modifier) {
    RarityPipBadge(rarity = rarity, modifier = modifier, showShortCode = true)
}

@Composable
fun SetBadge(set: EquipmentSet, modifier: Modifier = Modifier, compact: Boolean = false) {
    val col = setPrimaryColor(set)
    Surface(
        color = col.copy(alpha = 0.18f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, col.copy(alpha = 0.85f)),
        modifier = modifier.semantics { contentDescription = "${set.displayName} Set" },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 4.dp else 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            EquipmentSetEmblem(set = set, modifier = Modifier.size(11.dp))
            if (!compact) {
                Text(
                    text = set.shortCode,
                    color = col,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Icon-first equipment slot button positioned around or beside the mech preview.
 * Shows procedural slot silhouette, rarity border, level badge, equipped check dot, and selected glow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HangarSlotIconButton(
    slot: EquipmentSlot,
    equippedItem: EquipmentInstance?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    slotSize: Dp = 52.dp,
) {
    val isEquipped = equippedItem != null
    val rCol = if (equippedItem != null) rarityColor(equippedItem.rarity) else CharcoalBorder
    val borderCol = if (isSelected) IndustrialYellow else if (isEquipped) rCol else CharcoalBorder
    val iconTint = if (isSelected) IndustrialYellowBright else if (isEquipped) rCol else TextSecondary.copy(alpha = 0.65f)
    val label = if (equippedItem != null) {
        "${slot.displayName} • ${equippedItem.rarity.displayName} ${equippedItem.set.displayName} Lv ${equippedItem.clampedLevel}"
    } else {
        "${slot.displayName} • Empty"
    }

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.End),
        tooltip = {
            PlainTooltip(containerColor = CharcoalElevated, contentColor = TextPrimary) {
                Text(text = label, style = MaterialTheme.typography.labelSmall)
            }
        },
        state = rememberTooltipState(),
    ) {
        Surface(
            onClick = onClick,
            color = Color.Transparent,
            shape = RoundedCornerShape(11.dp),
            border = BorderStroke(if (isSelected) 2.dp else 1.2.dp, borderCol),
            shadowElevation = if (isSelected) 6.dp else 2.dp,
            modifier = modifier
                .size(slotSize)
                .then(
                    if (isSelected) {
                        Modifier.pulsingBorderGlow(IndustrialYellow, minAlpha = 0.25f, maxAlpha = 0.72f)
                    } else {
                        Modifier
                    },
                )
                .testTag("slot_tab_${slot.name.lowercase()}")
                .semantics { contentDescription = label },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                (if (isSelected) IndustrialYellow else rCol).copy(alpha = if (isSelected) 0.22f else 0.12f),
                                CharcoalPanel.copy(alpha = 0.92f),
                            ),
                        ),
                    )
                    .padding(4.dp),
            ) {
                EquipmentSlotIcon(
                    slot = slot,
                    tint = iconTint,
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.Center),
                )

                // Top-left compact level number
                if (equippedItem != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .background(SlateObsidian.copy(alpha = 0.9f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 3.dp, vertical = 0.5.dp),
                    ) {
                        Text(
                            text = "${equippedItem.clampedLevel}",
                            color = TextPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                    }
                }

                // Top-right equipped emerald checkmark
                if (isEquipped) {
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .align(Alignment.TopEnd)
                            .background(StatusSuccess, CircleShape)
                            .border(1.dp, CharcoalPanel, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = SlateObsidian,
                            modifier = Modifier.size(9.dp),
                        )
                    }
                }

                // Bottom-right subtle set emblem pip
                if (equippedItem != null) {
                    EquipmentSetEmblem(
                        set = equippedItem.set,
                        modifier = Modifier
                            .size(11.dp)
                            .align(Alignment.BottomEnd),
                    )
                }
            }
        }
    }
}

/**
 * Clean, visual, icon-first equipment card used across Loadout, Inventory, and Forge grids.
 * Reserves distinct corner zones so badges, level number, lock icon, and thumbnail never overlap.
 */
@Composable
fun VisualEquipmentItemCard(
    item: EquipmentInstance,
    isEquipped: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectionColor: Color = IndustrialYellow,
    tag: String = "item_card_${item.id}",
    showSlotMiniIcon: Boolean = false,
) {
    val rCol = rarityColor(item.rarity)

    Surface(
        onClick = onClick,
        color = Color.Transparent,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.2.dp,
            color = if (isSelected) selectionColor else rCol.copy(alpha = 0.85f),
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .size(width = 68.dp, height = 74.dp)
            .testTag(tag)
            .semantics {
                contentDescription = "${item.rarity.displayName} ${item.set.displayName} ${item.slot.displayName} Level ${item.clampedLevel}" +
                    (if (isEquipped) " Equipped" else "") +
                    (if (item.isLocked) " Locked" else "")
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            (if (isSelected) selectionColor else rCol).copy(alpha = 0.16f),
                            CharcoalElevated.copy(alpha = 0.88f),
                            CharcoalBase,
                        ),
                    ),
                )
                .padding(4.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top bar: Level number (left) + Equipped/Lock indicators (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .background(SlateObsidian.copy(alpha = 0.9f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "${item.clampedLevel}",
                        color = TextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (item.isLocked) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = IndustrialYellowBright,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                    if (isEquipped) {
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .background(StatusSuccess, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = SlateObsidian,
                                modifier = Modifier.size(9.dp),
                            )
                        }
                    } else if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(selectionColor, CircleShape),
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

            // Center: Procedural Equipment Thumbnail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                EquipmentSlotIcon(
                    slot = item.slot,
                    tint = rCol,
                    modifier = Modifier.size(28.dp),
                )
            }

            // Bottom bar: Rarity pip bar (left) + Set emblem (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                    repeat(item.rarity.visualTier.coerceIn(1, 6)) {
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 4.dp)
                                .background(rCol, RoundedCornerShape(1.dp)),
                        )
                    }
                }
                if (showSlotMiniIcon) {
                    Text(
                        text = item.slot.shortLabel.take(1),
                        color = TextSecondary,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                EquipmentSetEmblem(
                    set = item.set,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

/**
 * Dedicated item detail & comparison panel revealed only after the user selects an item.
 * Keeps the main grid clean while giving full stats and crisp icon-based actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EquipmentDetailPanel(
    item: EquipmentInstance,
    isEquipped: Boolean,
    comparison: EquipmentComparison?,
    onEquipOrConfirm: (() -> Unit)?,
    onUnequip: (() -> Unit)?,
    onToggleLock: (() -> Unit)?,
    onUpgrade: (() -> Unit)?,
    onSalvage: (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rCol = rarityColor(item.rarity)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, rCol.copy(alpha = 0.9f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("equipment_detail_panel"),
    ) {
        Column(
            modifier = Modifier
                .background(tacticalElevatedBrush())
                .topSpecularSheen(color = rCol.copy(alpha = 0.35f))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header row: thumbnail + title/badges + close icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = CharcoalPanel,
                    border = BorderStroke(1.dp, rCol.copy(alpha = 0.8f)),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        EquipmentSlotIcon(
                            slot = item.slot,
                            tint = rCol,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = item.displayTitle,
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RarityBadge(rarity = item.rarity)
                        SetBadge(set = item.set)
                        Text(
                            text = "${item.clampedLevel}/${item.rarity.maxLevel}",
                            color = IndustrialCyan,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                    }
                }

                IndustrialIconButton(
                    onClick = onClose,
                    label = "Close details",
                    icon = Icons.Filled.Close,
                    touchSize = 48.dp,
                    iconSize = 18.dp,
                    tag = "detail_close_button",
                )
            }

            // Icon-based stats (or deltas when comparing)
            if (comparison != null) {
                CompactStatDeltaGrid(comparison = comparison)
            } else {
                val single = com.example.game.equipment.EquipmentStatsCalculator.evaluate(
                    mapOf(item.slot to item),
                ).attributes
                CompactStatsGrid(attributes = single)
            }

            // Icon-first action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onToggleLock != null) {
                    IndustrialIconButton(
                        onClick = onToggleLock,
                        label = if (item.isLocked) "Unlock" else "Lock",
                        icon = if (item.isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        selected = item.isLocked,
                        contentColor = if (item.isLocked) IndustrialYellowBright else TextSecondary,
                        tag = "detail_lock_button",
                    )
                }
                if (onUpgrade != null && !item.isMaxLevel) {
                    IndustrialIconButton(
                        onClick = onUpgrade,
                        label = "Upgrade +1",
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        borderColor = IndustrialCyan.copy(alpha = 0.75f),
                        contentColor = IndustrialCyan,
                        tag = "detail_upgrade_button",
                    )
                }
                if (onSalvage != null && !isEquipped && !item.isLocked) {
                    IndustrialIconButton(
                        onClick = onSalvage,
                        label = "Salvage",
                        icon = Icons.Filled.DeleteOutline,
                        borderColor = StatusDanger.copy(alpha = 0.75f),
                        contentColor = StatusDanger,
                        tag = "detail_salvage_button",
                    )
                }
                if (isEquipped && onUnequip != null) {
                    IndustrialIconButton(
                        onClick = onUnequip,
                        label = "Unequip",
                        icon = Icons.Filled.Close,
                        borderColor = StatusDanger.copy(alpha = 0.8f),
                        contentColor = StatusDanger,
                        tag = "unequip_${item.slot.name.lowercase()}_button",
                    )
                } else if (!isEquipped && onEquipOrConfirm != null) {
                    Surface(
                        onClick = onEquipOrConfirm,
                        color = Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, IndustrialYellowBright),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("confirm_equip_button")
                            .semantics { contentDescription = "Confirm Equip ${item.displayTitle}" },
                    ) {
                        Row(
                            modifier = Modifier
                                .background(tacticalAmberActionBrush())
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = SlateObsidian,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "EQUIP",
                                color = SlateObsidian,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact active set bonus progress strip: emblems + numeric count (e.g. 3/5) + progress dots.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetBonusSummaryStrip(
    activeStatuses: List<SetBonusStatus>,
    modifier: Modifier = Modifier,
) {
    if (activeStatuses.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        activeStatuses.forEach { status ->
            val col = setPrimaryColor(status.set)
            val hasBonus = status.activeTiers.isNotEmpty()
            Surface(
                color = col.copy(alpha = if (hasBonus) 0.20f else 0.10f),
                shape = RoundedCornerShape(7.dp),
                border = BorderStroke(1.dp, col.copy(alpha = if (hasBonus) 0.9f else 0.45f)),
                modifier = Modifier.semantics {
                    contentDescription = "${status.set.displayName} Set ${status.equippedCount} of 5"
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    EquipmentSetEmblem(set = status.set, modifier = Modifier.size(13.dp))
                    Text(
                        text = "${status.equippedCount}/5",
                        color = if (hasBonus) StatusSuccess else TextPrimary,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (i in 1..5) {
                            Box(
                                modifier = Modifier
                                    .size(width = 4.dp, height = 6.dp)
                                    .background(
                                        if (i <= status.equippedCount) col else CharcoalBorder,
                                        RoundedCornerShape(1.dp),
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactStatsGrid(
    attributes: MechAttributes,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        StatIconChip(StatMetricKind.DURABILITY, "${attributes.maxDurability.toInt()}")
        StatIconChip(StatMetricKind.ARMOR, "${attributes.armor.toInt()}")
        StatIconChip(StatMetricKind.MITIGATION, "${attributes.damageMitigationPct.toInt()}%")
        StatIconChip(StatMetricKind.SPEED, String.format("%.2f", attributes.movementSpeedMps))
        StatIconChip(StatMetricKind.STABILITY, "${attributes.mechanicalStability.toInt()}")
        StatIconChip(StatMetricKind.RECOVERY, String.format("%.1f", attributes.recoveryRatePerSec))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactStatDeltaGrid(
    comparison: EquipmentComparison,
    modifier: Modifier = Modifier,
) {
    fun fmtIntDelta(v: Float): String = if (v > 0f) "+${v.toInt()}" else "${v.toInt()}"
    fun fmtDecDelta(v: Float, dec: Int): String {
        val sign = if (v > 0f) "+" else ""
        return "$sign${String.format("%.${dec}f", v)}"
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        StatIconChip(
            StatMetricKind.DURABILITY,
            "${comparison.candidate.maxDurability.toInt()}",
            deltaVal = comparison.delta.maxDurability,
            deltaText = fmtIntDelta(comparison.delta.maxDurability),
        )
        StatIconChip(
            StatMetricKind.ARMOR,
            "${comparison.candidate.armor.toInt()}",
            deltaVal = comparison.delta.armor,
            deltaText = fmtIntDelta(comparison.delta.armor),
        )
        StatIconChip(
            StatMetricKind.MITIGATION,
            "${comparison.candidate.damageMitigationPct.toInt()}%",
            deltaVal = comparison.delta.damageMitigationPct,
            deltaText = "${fmtIntDelta(comparison.delta.damageMitigationPct)}%",
        )
        StatIconChip(
            StatMetricKind.SPEED,
            String.format("%.2f", comparison.candidate.movementSpeedMps),
            deltaVal = comparison.delta.movementSpeedMps,
            deltaText = fmtDecDelta(comparison.delta.movementSpeedMps, 2),
        )
        StatIconChip(
            StatMetricKind.STABILITY,
            "${comparison.candidate.mechanicalStability.toInt()}",
            deltaVal = comparison.delta.mechanicalStability,
            deltaText = fmtIntDelta(comparison.delta.mechanicalStability),
        )
        StatIconChip(
            StatMetricKind.RECOVERY,
            String.format("%.1f", comparison.candidate.recoveryRatePerSec),
            deltaVal = comparison.delta.recoveryRatePerSec,
            deltaText = fmtDecDelta(comparison.delta.recoveryRatePerSec, 1),
        )
    }
}

@Composable
fun StatsComparisonPanel(
    comparison: EquipmentComparison,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = CharcoalPanel,
        border = BorderStroke(1.dp, CharcoalBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.padding(8.dp)) {
            CompactStatDeltaGrid(comparison = comparison)
        }
    }
}
