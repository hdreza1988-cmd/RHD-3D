package com.example.ui.garage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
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
import com.example.game.weapon.GunChartMode
import com.example.game.weapon.MechWeaponCatalog
import com.example.game.weapon.MechWeaponModel
import com.example.game.weapon.WeaponArchetype
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.RarityPipBadge
import com.example.ui.components.pulsingBorderGlow
import com.example.ui.components.tacticalAmberActionBrush
import com.example.ui.components.tacticalPanelBrush
import com.example.ui.components.topSpecularSheen
import com.example.ui.theme.CharcoalBase
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TerracottaAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Dedicated Guns armory tab displaying all 30 unique procedural gun models across 5 archetypes.
 * All 30 models are free to preview separately on the live 3D mech, then confirm via Equip.
 */
@Composable
fun GarageGunsTab(
    confirmedWeaponId: String,
    previewWeaponId: String?,
    onPreviewWeapon: (String) -> Unit,
    onClearPreview: () -> Unit,
    onConfirmSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var archetypeFilter by remember { mutableStateOf<WeaponArchetype?>(null) }
    var chartMode by remember { mutableStateOf(GunChartMode.RADAR) }
    var manualCompareArchetype by remember { mutableStateOf<WeaponArchetype?>(null) }
    val weapons = remember(archetypeFilter) {
        if (archetypeFilter == null) {
            MechWeaponCatalog.all
        } else {
            MechWeaponCatalog.all.filter { it.archetype == archetypeFilter }
        }
    }

    val confirmedWeapon = remember(confirmedWeaponId) { MechWeaponCatalog.findOrDefault(confirmedWeaponId) }
    val activePreviewId = previewWeaponId ?: confirmedWeaponId
    val activeWeapon = remember(activePreviewId) { MechWeaponCatalog.findOrDefault(activePreviewId) }
    val hasPendingPreview = previewWeaponId != null && previewWeaponId != confirmedWeaponId
    val comparedArchetype = manualCompareArchetype ?: activeWeapon.archetype

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("garage_guns_root"),
    ) {
        val compactPanel = maxHeight < 420.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
        // 1. Horizontal Scrollable Archetype Filter Strip + Count Badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                onClick = { archetypeFilter = null },
                shape = RoundedCornerShape(9.dp),
                color = if (archetypeFilter == null) IndustrialYellow.copy(alpha = 0.22f) else CharcoalElevated,
                border = BorderStroke(
                    width = if (archetypeFilter == null) 1.6.dp else 1.dp,
                    color = if (archetypeFilter == null) IndustrialYellow else CharcoalBorder,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("gun_filter_all")
                    .semantics { contentDescription = "All guns (30)" },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AllInclusive,
                        contentDescription = null,
                        tint = if (archetypeFilter == null) IndustrialYellowBright else TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "ALL",
                        color = if (archetypeFilter == null) IndustrialYellowBright else TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
            }

            WeaponArchetype.entries.forEach { arch ->
                val isSelected = archetypeFilter == arch
                val archCol = archetypeAccentColor(arch)
                Surface(
                    onClick = { archetypeFilter = if (isSelected) null else arch },
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSelected) archCol.copy(alpha = 0.22f) else CharcoalElevated,
                    border = BorderStroke(
                        width = if (isSelected) 1.6.dp else 1.dp,
                        color = if (isSelected) archCol else CharcoalBorder,
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gun_filter_${arch.name.lowercase()}")
                        .semantics { contentDescription = "${arch.displayName} (6)" },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(archCol, CircleShape),
                        )
                        Text(
                            text = arch.shortCode,
                            color = if (isSelected) TextPrimary else archCol,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CharcoalBase.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier
                    .padding(start = 2.dp)
                    .testTag("gun_filter_count")
                    .semantics { contentDescription = "${weapons.size} guns shown" },
            ) {
                Text(
                    text = "${weapons.size}",
                    color = IndustrialCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    maxLines = 1,
                )
            }
        }

        // 2. Independently Scrollable Adaptive Grid of 30 Gun Cards
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 84.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("guns_grid"),
            contentPadding = PaddingValues(1.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            items(weapons, key = { it.id }) { weapon ->
                GunArmoryCard(
                    weapon = weapon,
                    isEquipped = weapon.id == confirmedWeaponId,
                    isPreviewed = weapon.id == activePreviewId,
                    isPendingPreview = hasPendingPreview && weapon.id == previewWeaponId,
                    onClick = { onPreviewWeapon(weapon.id) },
                )
            }
        }

        // 3. Pinned Detail, Interactive Archetype Comparison Chart & Confirm / Equip Bar
        GunConfirmFooter(
            weapon = activeWeapon,
            equippedWeapon = confirmedWeapon,
            hasPendingPreview = hasPendingPreview,
            comparedArchetype = comparedArchetype,
            chartMode = chartMode,
            compactMode = compactPanel,
            onSelectComparedArchetype = { manualCompareArchetype = it },
            onToggleChartMode = {
                chartMode = if (chartMode == GunChartMode.RADAR) GunChartMode.BAR else GunChartMode.RADAR
            },
            onClearPreview = onClearPreview,
            onConfirmSelection = onConfirmSelection,
        )
        }
    }
}

@Composable
private fun GunArmoryCard(
    weapon: MechWeaponModel,
    isEquipped: Boolean,
    isPreviewed: Boolean,
    isPendingPreview: Boolean,
    onClick: () -> Unit,
) {
    val rCol = rarityColor(weapon.rarity)
    val borderColor = when {
        isPendingPreview -> IndustrialYellowBright
        isPreviewed && isEquipped -> StatusSuccess
        isEquipped -> StatusSuccess
        else -> rCol.copy(alpha = 0.72f)
    }
    val borderWidth = if (isPendingPreview || isEquipped) 2.dp else 1.2.dp
    val glowMod = if (isPendingPreview) Modifier.pulsingBorderGlow(color = IndustrialYellow) else Modifier
    val stateLabel = when {
        isEquipped -> "equipped"
        isPendingPreview -> "previewing"
        else -> "free to preview"
    }

    val archCol = archetypeAccentColor(weapon.archetype)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(borderWidth, borderColor),
        modifier = glowMod
            .fillMaxWidth()
            .testTag("gun_card_${weapon.id}")
            .semantics(mergeDescendants = true) {
                contentDescription = "${weapon.code} ${weapon.name}, ${weapon.archetype.displayName}, ${weapon.trait.shortLabel}, ${weapon.rarity.displayName}, $stateLabel"
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            (if (isPendingPreview) IndustrialYellow else archCol).copy(alpha = 0.16f),
                            CharcoalElevated.copy(alpha = 0.85f),
                            CharcoalBase,
                        ),
                    ),
                )
                .topSpecularSheen(color = borderColor.copy(alpha = 0.32f))
                .padding(horizontal = 5.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            // Top micro-row: Rarity pip + code on left, state badge on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    RarityPipBadge(rarity = weapon.rarity)
                    Text(
                        text = weapon.code,
                        color = if (isPendingPreview) IndustrialYellowBright else TextMuted,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                when {
                    isEquipped -> Box(
                        modifier = Modifier
                            .size(14.dp)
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
                    isPendingPreview -> Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(IndustrialYellow, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = SlateObsidian,
                            modifier = Modifier.size(9.dp),
                        )
                    }
                    else -> Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(archetypeAccentColor(weapon.archetype).copy(alpha = 0.85f), CircleShape),
                    )
                }
            }

            // Procedural gun thumbnail in its actual color scheme
            WeaponThumbnail(
                weapon = weapon,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp),
            )

            // Short readable name
            Text(
                text = weapon.shortName,
                color = TextPrimary,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GunConfirmFooter(
    weapon: MechWeaponModel,
    equippedWeapon: MechWeaponModel,
    hasPendingPreview: Boolean,
    comparedArchetype: WeaponArchetype,
    chartMode: GunChartMode,
    compactMode: Boolean,
    onSelectComparedArchetype: (WeaponArchetype) -> Unit,
    onToggleChartMode: () -> Unit,
    onClearPreview: () -> Unit,
    onConfirmSelection: () -> Unit,
) {
    val rCol = rarityColor(weapon.rarity)
    val archCol = archetypeAccentColor(weapon.archetype)
    val p = weapon.palette

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = 1.4.dp,
            color = if (hasPendingPreview) IndustrialYellow else CharcoalBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("gun_confirm_bar"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(tacticalPanelBrush(0.95f))
                .topSpecularSheen(color = (if (hasPendingPreview) IndustrialYellow else archCol).copy(alpha = 0.35f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            // Top row: Thumbnail + Title/Meta + Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CharcoalElevated,
                    border = BorderStroke(1.dp, rCol.copy(alpha = 0.7f)),
                    modifier = Modifier.size(width = 54.dp, height = 34.dp),
                ) {
                    WeaponThumbnail(
                        weapon = weapon,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = weapon.shortName,
                            color = TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        RarityPipBadge(rarity = weapon.rarity, showShortCode = true)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "${weapon.code} • ${weapon.trait.shortLabel.uppercase()}",
                            color = archCol,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // 3-chip color scheme swatch (Primary / Accent / Bolt Glow)
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box(Modifier.size(7.dp).background(Color(p.primary), CircleShape))
                            Box(Modifier.size(7.dp).background(Color(p.accent), CircleShape))
                            Box(Modifier.size(7.dp).background(Color(p.projectileGlow), CircleShape))
                        }
                    }
                }

                // Revert (only when previewing unconfirmed weapon) + Equip / Equipped
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (hasPendingPreview) {
                        IndustrialIconButton(
                            onClick = onClearPreview,
                            label = "Revert Preview",
                            icon = Icons.Filled.Close,
                            containerColor = CharcoalElevated,
                            contentColor = TextSecondary,
                            borderColor = CharcoalBorder,
                            touchSize = 48.dp,
                            iconSize = 18.dp,
                            tag = "gun_revert_button",
                        )
                    }
                    Surface(
                        onClick = { if (hasPendingPreview) onConfirmSelection() },
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (hasPendingPreview) IndustrialYellowBright else StatusSuccess.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("gun_confirm_button")
                            .semantics {
                                contentDescription = if (hasPendingPreview) {
                                    "Equip ${weapon.name}"
                                } else {
                                    "${weapon.name} equipped"
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .background(
                                    if (hasPendingPreview) {
                                        tacticalAmberActionBrush()
                                    } else {
                                        Brush.verticalGradient(
                                            listOf(StatusSuccess.copy(alpha = 0.22f), StatusSuccess.copy(alpha = 0.12f)),
                                        )
                                    },
                                )
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = if (hasPendingPreview) SlateObsidian else StatusSuccess,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (hasPendingPreview) "EQUIP" else "ON",
                                color = if (hasPendingPreview) SlateObsidian else StatusSuccess,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Interactive Damage / Fire Rate / Range Chart across Weapon Archetypes
            WeaponArchetypeChartSection(
                activeWeapon = weapon,
                comparedArchetype = comparedArchetype,
                onSelectComparedArchetype = onSelectComparedArchetype,
                chartMode = chartMode,
                onToggleChartMode = onToggleChartMode,
                compactMode = compactMode,
            )

            // Bottom compact scrollable stat comparison row (shown when height allows >= 310dp)
            if (!compactMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GunStatChip(
                        label = "MAG",
                        value = "${weapon.magazineCapacity}",
                        delta = (weapon.magazineCapacity - equippedWeapon.magazineCapacity).toFloat(),
                        higherIsBetter = true,
                    )
                    GunStatChip(
                        label = "SPD",
                        value = "${weapon.projectileSpeedMps.toInt()}",
                        delta = weapon.projectileSpeedMps - equippedWeapon.projectileSpeedMps,
                        higherIsBetter = true,
                    )
                    GunStatChip(
                        label = "SHOT",
                        value = "x${weapon.pelletsPerShot}",
                        delta = (weapon.pelletsPerShot - equippedWeapon.pelletsPerShot).toFloat(),
                        higherIsBetter = true,
                    )
                    GunStatChip(
                        label = "RLD",
                        value = String.format("%.1fs", weapon.reloadDurationSec),
                        delta = weapon.reloadDurationSec - equippedWeapon.reloadDurationSec,
                        higherIsBetter = false,
                    )
                    GunStatChip(
                        label = "CD",
                        value = String.format("%.2fs", weapon.fireCooldownSec),
                        delta = weapon.fireCooldownSec - equippedWeapon.fireCooldownSec,
                        higherIsBetter = false,
                    )
                    if (weapon.spreadDeg > 0f) {
                        GunStatChip(
                            label = "FAN",
                            value = "${weapon.spreadDeg.toInt()}°",
                            delta = 0f,
                            higherIsBetter = false,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GunStatChip(
    label: String,
    value: String,
    delta: Float,
    higherIsBetter: Boolean,
) {
    val valColor = when {
        kotlin.math.abs(delta) < 0.01f -> TextPrimary
        (delta > 0f && higherIsBetter) || (delta < 0f && !higherIsBetter) -> StatusSuccess
        else -> TerracottaAccent
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = CharcoalElevated.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, CharcoalBorder.copy(alpha = 0.8f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                color = TextMuted,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = value,
                color = valColor,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
    }
}

