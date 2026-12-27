package com.example.ui.garage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.equipment.EquipmentComparison
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.SetBonusStatus
import com.example.ui.components.EquipmentSetEmblem
import com.example.ui.components.EquipmentSlotIcon
import com.example.ui.components.pulsingBorderGlow

fun rarityColor(rarity: EquipmentRarity): Color = Color(rarity.colorHex)

fun setPrimaryColor(set: EquipmentSet): Color = Color(set.primaryColorHex)

@Composable
fun RarityBadge(rarity: EquipmentRarity, modifier: Modifier = Modifier) {
    val col = rarityColor(rarity)
    Surface(
        color = col.copy(alpha = 0.20f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, col.copy(alpha = 0.8f)),
        modifier = modifier,
    ) {
        Text(
            text = rarity.displayName.uppercase(),
            color = col,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun SetBadge(set: EquipmentSet, modifier: Modifier = Modifier) {
    val col = setPrimaryColor(set)
    Surface(
        color = col.copy(alpha = 0.20f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, col),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            EquipmentSetEmblem(set = set, modifier = Modifier.size(10.dp))
            Text(
                text = set.displayName.uppercase(),
                color = col,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Clean, icon-first slot selection tab button with procedural vector slot icon,
 * equipped checkmark dot, and animated glow when selected.
 */
@Composable
fun SlotTabButton(
    slot: EquipmentSlot,
    isSelected: Boolean,
    isEquipped: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (isSelected) Color(0xFF1E232B) else Color(0xFF13171F)
    val borderCol = if (isSelected) Color(0xFFF5A623) else if (isEquipped) Color(0xFF38BDF8).copy(alpha = 0.6f) else Color(0xFF2C333D)
    val iconTint = if (isSelected) Color(0xFFF5A623) else if (isEquipped) Color.White else Color(0xFF94A3B8)

    Surface(
        color = bg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (isSelected) 1.8.dp else 1.dp, borderCol),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .then(if (isSelected) Modifier.pulsingBorderGlow(Color(0xFFF5A623), minAlpha = 0.3f, maxAlpha = 0.75f) else Modifier)
            .testTag("slot_tab_${slot.name.lowercase()}")
            .semantics { contentDescription = "${slot.displayName} Slot" },
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                EquipmentSlotIcon(
                    slot = slot,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = slot.shortLabel,
                    color = if (isSelected) Color.White else Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Equipped Emerald Dot in top right
            if (isEquipped) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .align(Alignment.TopEnd)
                        .background(Color(0xFF34D399), CircleShape)
                        .border(0.8.dp, Color(0xFF13171F), CircleShape),
                )
            }
        }
    }
}

/**
 * Visual, icon-first item card for grid and list views with procedural thumbnail,
 * rarity border, numeric level badge, equipped checkmark, and lock indicator.
 */
@Composable
fun VisualEquipmentItemCard(
    item: EquipmentInstance,
    isEquipped: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val rCol = rarityColor(item.rarity)
    val sCol = setPrimaryColor(item.set)

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFF1E2633) else Color(0xFF141922),
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.2.dp,
            color = if (isSelected) Color(0xFFF5A623) else rCol.copy(alpha = 0.85f),
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .size(width = 72.dp, height = 76.dp)
            .clickable(onClick = onClick)
            .testTag("item_card_${item.id}")
            .semantics {
                contentDescription = "${item.rarity.displayName} ${item.set.displayName} ${item.slot.displayName} Level ${item.clampedLevel}"
            },
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
            // Procedural Slot Icon + Set Emblem in center
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                EquipmentSlotIcon(
                    slot = item.slot,
                    tint = rCol,
                    modifier = Modifier.size(26.dp),
                )
                EquipmentSetEmblem(
                    set = item.set,
                    modifier = Modifier.size(10.dp),
                )
            }

            // Top-Left: Level Badge Pill
            Surface(
                color = Color(0xFF0F172A).copy(alpha = 0.88f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(0.8.dp, rCol.copy(alpha = 0.5f)),
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                Text(
                    text = "${item.clampedLevel}",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }

            // Top-Right: Equipped Checkmark Badge
            if (isEquipped) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .align(Alignment.TopEnd)
                        .background(Color(0xFF10B981), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Equipped",
                        tint = Color.White,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }

            // Bottom-Right: Lock Icon
            if (item.isLocked) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Locked",
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier
                        .size(11.dp)
                        .align(Alignment.BottomEnd),
                )
            }
        }
    }
}

/**
 * Compact Set Bonus summary chips with set emblems and active tiers.
 */
@Composable
fun SetBonusSummaryCard(
    activeStatuses: List<SetBonusStatus>,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141820)),
        border = BorderStroke(1.dp, Color(0xFF2A323D)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "SET BONUSES",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Text(
                    text = "2pc / 3pc / 5pc",
                    color = Color(0xFF64748B),
                    fontSize = 9.sp,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (activeStatuses.isEmpty()) {
                Text(
                    text = "Equip 2+ matching set pieces to activate bonuses",
                    color = Color(0xFF64748B),
                    fontSize = 11.sp,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    activeStatuses.forEach { status ->
                        Surface(
                            color = setPrimaryColor(status.set).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, setPrimaryColor(status.set).copy(alpha = 0.7f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                EquipmentSetEmblem(set = status.set, modifier = Modifier.size(12.dp))
                                Column {
                                    Text(
                                        text = "${status.set.displayName.uppercase()} ${status.equippedCount}/5",
                                        color = setPrimaryColor(status.set),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = if (status.activeTiers.isNotEmpty()) status.activeTiers.last().summary else "Equip 2pc",
                                        color = Color(0xFF34D399),
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                    )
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
fun StatsComparisonPanel(
    comparison: EquipmentComparison,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF11151C)),
        border = BorderStroke(1.dp, Color(0xFFE36D24).copy(alpha = 0.5f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = "STAT COMPARISON",
                color = Color(0xFFF5A623),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Spacer(modifier = Modifier.height(6.dp))
            StatDeltaRow("Durability", comparison.current.maxDurability, comparison.candidate.maxDurability, comparison.delta.maxDurability)
            StatDeltaRow("Armor", comparison.current.armor, comparison.candidate.armor, comparison.delta.armor)
            StatDeltaRow("Mitigation", comparison.current.damageMitigationPct, comparison.candidate.damageMitigationPct, comparison.delta.damageMitigationPct, "%")
            StatDeltaRow("Speed", comparison.current.movementSpeedMps, comparison.candidate.movementSpeedMps, comparison.delta.movementSpeedMps, " m/s", decimals = 2)
            StatDeltaRow("Stability", comparison.current.mechanicalStability, comparison.candidate.mechanicalStability, comparison.delta.mechanicalStability)
        }
    }
}

@Composable
fun StatDeltaRow(
    label: String,
    currentVal: Float,
    candidateVal: Float,
    deltaVal: Float,
    suffix: String = "",
    decimals: Int = 0,
) {
    val deltaColor = when {
        deltaVal > 0.001f -> Color(0xFF34D399)
        deltaVal < -0.001f -> Color(0xFFFB7185)
        else -> Color(0xFF94A3B8)
    }
    val sign = if (deltaVal > 0f) "+" else ""
    val fmtDelta = if (decimals == 2) String.format("%.2f", deltaVal) else "${deltaVal.toInt()}"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = Color(0xFF94A3B8), fontSize = 11.sp)
        Row {
            val curFmt = if (decimals == 2) String.format("%.2f", currentVal) else "${currentVal.toInt()}"
            val candFmt = if (decimals == 2) String.format("%.2f", candidateVal) else "${candidateVal.toInt()}"
            Text(text = "$curFmt$suffix → $candFmt$suffix  ", color = Color.White, fontSize = 11.sp)
            Text(text = "($sign$fmtDelta$suffix)", color = deltaColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}
