package com.example.ui.garage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Texture
import androidx.compose.material.icons.filled.Visibility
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.cosmetic.MechCosmeticDesign
import com.example.game.equipment.EquipmentRarity
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.RarityPipBadge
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
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Icon-first Cosmetic Customization Gallery showcasing all 30 original procedural mech designs.
 * Every design is 100% free to preview and select, keeps preview selection strictly separate
 * from confirmed selection, and uses real procedural thumbnails with rarity borders & minimal text.
 */
@Composable
fun GarageCosmeticsTab(
    confirmedCosmeticId: String,
    previewCosmeticId: String?,
    onPreviewCosmetic: (String) -> Unit,
    onClearPreview: () -> Unit,
    onConfirmSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var rarityFilter by remember { mutableStateOf<EquipmentRarity?>(null) }
    val designs = remember(rarityFilter) {
        if (rarityFilter == null) {
            MechCosmeticCatalog.all
        } else {
            MechCosmeticCatalog.all.filter { it.rarity == rarityFilter }
        }
    }

    val activePreviewId = previewCosmeticId ?: confirmedCosmeticId
    val activeDesign = remember(activePreviewId) { MechCosmeticCatalog.findOrDefault(activePreviewId) }
    val hasPendingPreview = previewCosmeticId != null && previewCosmeticId != confirmedCosmeticId

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("garage_cosmetics_root"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // 1. Compact Icon-First Rarity Filter Strip + Numeric Count
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IndustrialIconButton(
                onClick = { rarityFilter = null },
                label = "All Designs (30)",
                icon = Icons.Filled.AllInclusive,
                selected = rarityFilter == null,
                containerColor = if (rarityFilter == null) IndustrialYellow.copy(alpha = 0.22f) else CharcoalElevated,
                contentColor = if (rarityFilter == null) IndustrialYellowBright else TextSecondary,
                borderColor = if (rarityFilter == null) IndustrialYellow else CharcoalBorder,
                touchSize = 48.dp,
                iconSize = 18.dp,
                tag = "cosmetic_filter_all",
            )
            EquipmentRarity.entries.forEach { rarity ->
                val isSelected = rarityFilter == rarity
                val rCol = rarityColor(rarity)
                IndustrialIconButton(
                    onClick = { rarityFilter = if (isSelected) null else rarity },
                    label = "${rarity.displayName} (5)",
                    selected = isSelected,
                    containerColor = if (isSelected) rCol.copy(alpha = 0.24f) else CharcoalElevated,
                    borderColor = if (isSelected) rCol else rCol.copy(alpha = 0.45f),
                    borderWidth = if (isSelected) 1.8.dp else 1.dp,
                    touchSize = 48.dp,
                    tag = "cosmetic_filter_${rarity.name.lowercase()}",
                    customContent = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .background(rCol, CircleShape),
                            )
                            Text(
                                text = rarity.shortCode,
                                color = if (isSelected) TextPrimary else rCol,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    },
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = CharcoalBase.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier
                    .padding(start = 2.dp)
                    .semantics { contentDescription = "${designs.size} designs shown" },
            ) {
                Text(
                    text = "${designs.size}",
                    color = IndustrialCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    maxLines = 1,
                )
            }
        }

        // 2. Scrollable Adaptive Grid of 30 Procedural Cosmetic Cards
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 68.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("cosmetics_grid"),
            contentPadding = PaddingValues(2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(designs, key = { it.id }) { design ->
                CosmeticGalleryCard(
                    design = design,
                    isConfirmed = design.id == confirmedCosmeticId,
                    isPreviewed = design.id == activePreviewId,
                    isPendingPreview = hasPendingPreview && design.id == previewCosmeticId,
                    onClick = { onPreviewCosmetic(design.id) },
                )
            }
        }

        // 3. Compact Preview / Confirm Footer Bar (keeps preview separate from confirmed)
        CosmeticConfirmFooter(
            design = activeDesign,
            hasPendingPreview = hasPendingPreview,
            onClearPreview = onClearPreview,
            onConfirmSelection = onConfirmSelection,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CosmeticGalleryCard(
    design: MechCosmeticDesign,
    isConfirmed: Boolean,
    isPreviewed: Boolean,
    isPendingPreview: Boolean,
    onClick: () -> Unit,
) {
    val rCol = rarityColor(design.rarity)
    val borderColor = when {
        isPendingPreview -> IndustrialCyan
        isPreviewed -> IndustrialYellowBright
        isConfirmed -> StatusSuccess
        else -> rCol.copy(alpha = 0.72f)
    }
    val borderWidth = if (isPendingPreview || isPreviewed || isConfirmed) 2.dp else 1.2.dp
    val glowMod = if (isPendingPreview) {
        Modifier.pulsingBorderGlow(color = IndustrialCyan)
    } else {
        Modifier
    }
    val stateLabel = when {
        isConfirmed && isPreviewed -> "active, selected"
        isConfirmed -> "active"
        isPendingPreview -> "previewing"
        else -> "free to preview"
    }

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip(containerColor = CharcoalElevated, contentColor = TextPrimary) {
                Text(
                    text = "${design.code} • ${design.name}",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        state = rememberTooltipState(),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = CharcoalBase.copy(alpha = 0.90f),
            border = BorderStroke(borderWidth, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.92f)
                .then(glowMod)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onClick)
                .testTag("cosmetic_card_${design.id}")
                .semantics {
                    contentDescription = "${design.code} ${design.name}, ${design.rarity.displayName}, ${design.silhouette.displayName}, ${design.material.displayName}, $stateLabel"
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                rCol.copy(alpha = 0.16f),
                                CharcoalPanel.copy(alpha = 0.65f),
                                CharcoalBase,
                            ),
                        ),
                    ),
            ) {
                // Live-cached procedural 3D mech thumbnail
                CosmeticMechThumbnail(
                    design = design,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 14.dp),
                )

                // Top-left color swatch triad dots
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(Color(design.palette.primary), CircleShape),
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .background(Color(design.palette.accent), CircleShape),
                    )
                }

                // Top-right confirmed / preview status icon badge
                if (isConfirmed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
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
                } else if (isPendingPreview) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(15.dp)
                            .background(IndustrialCyan, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = SlateObsidian,
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }

                // Bottom code pill (ultra-minimal numeric label) + rarity bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(CharcoalBase.copy(alpha = 0.85f))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = design.code,
                        color = TextPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 10.dp, height = 3.dp)
                            .background(rCol, RoundedCornerShape(1.5.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun CosmeticConfirmFooter(
    design: MechCosmeticDesign,
    hasPendingPreview: Boolean,
    onClearPreview: () -> Unit,
    onConfirmSelection: () -> Unit,
) {
    val rCol = rarityColor(design.rarity)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (hasPendingPreview) 1.4.dp else 1.dp,
            color = if (hasPendingPreview) IndustrialCyan.copy(alpha = 0.85f) else CharcoalBorder,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cosmetic_confirm_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tacticalElevatedBrush(0.92f))
                .topSpecularSheen(color = (if (hasPendingPreview) IndustrialCyan else rCol).copy(alpha = 0.35f))
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Miniature live palette swatch stack + design code + rarity badge
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = design.code,
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                    RarityPipBadge(rarity = design.rarity, showShortCode = true)
                    // 3-chip color palette preview
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(design.palette.primary, design.palette.chassis, design.palette.accent).forEach { colInt ->
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(Color(colInt), RoundedCornerShape(2.dp))
                                    .border(0.6.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                }
                // Compact icon+short-code metadata chips (silhouette / panel / material)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MetaIconPill(
                        icon = Icons.Filled.GridView,
                        code = design.silhouette.shortCode,
                        fullLabel = design.silhouette.displayName,
                        tint = rCol,
                    )
                    MetaIconPill(
                        icon = Icons.Filled.Layers,
                        code = design.panelLayout.shortCode,
                        fullLabel = design.panelLayout.displayName,
                        tint = TextSecondary,
                    )
                    MetaIconPill(
                        icon = Icons.Filled.Texture,
                        code = design.material.shortCode,
                        fullLabel = design.material.displayName,
                        tint = IndustrialCyan,
                    )
                }
            }

            if (hasPendingPreview) {
                IndustrialIconButton(
                    onClick = onClearPreview,
                    label = "Revert Preview",
                    icon = Icons.Filled.Close,
                    containerColor = CharcoalPanel,
                    contentColor = TextSecondary,
                    borderColor = CharcoalBorder,
                    touchSize = 48.dp,
                    iconSize = 18.dp,
                    tag = "cosmetic_revert_button",
                )
            }

            Surface(
                onClick = onConfirmSelection,
                enabled = hasPendingPreview,
                shape = RoundedCornerShape(10.dp),
                color = Color.Transparent,
                border = BorderStroke(
                    1.2.dp,
                    if (hasPendingPreview) IndustrialYellowBright else StatusSuccess.copy(alpha = 0.65f),
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("cosmetic_confirm_button")
                    .semantics {
                        contentDescription = if (hasPendingPreview) {
                            "Confirm cosmetic ${design.code} ${design.name}"
                        } else {
                            "Cosmetic ${design.code} ${design.name} active"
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
                                    listOf(StatusSuccess.copy(alpha = 0.24f), StatusSuccess.copy(alpha = 0.14f)),
                                )
                            },
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = if (hasPendingPreview) SlateObsidian else StatusSuccess,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (hasPendingPreview) "APPLY" else "ON",
                        color = if (hasPendingPreview) SlateObsidian else StatusSuccess,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetaIconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    code: String,
    fullLabel: String,
    tint: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = fullLabel },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(11.dp),
        )
        Text(
            text = code,
            color = TextMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
