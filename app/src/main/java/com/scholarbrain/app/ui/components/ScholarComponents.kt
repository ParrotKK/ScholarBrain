package com.scholarbrain.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.ui.theme.ScholarColors
import com.scholarbrain.app.ui.theme.ScholarRadius
import com.scholarbrain.app.ui.theme.ScholarType
import java.util.Calendar

/**
 * Borderless Editorial Top Bar (no ugly divider line, sits seamlessly on cool mist canvas).
 */
@Composable
fun ScholarTopBar(
    title: String,
    subtitle: String? = null,
    @DrawableRes leadingIcon: Int? = null,
    leadingTint: Color = ScholarColors.Obsidian,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ScholarColors.Background)
            .statusBarsPadding()
            .defaultMinSize(minHeight = 52.dp)
            .padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Surface(
                color = ScholarColors.Surface,
                shape = CircleShape,
                shadowElevation = 2.dp,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(leadingIcon),
                        contentDescription = null,
                        tint = leadingTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = ScholarType.NavTitle,
                color = ScholarColors.Ink,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = ScholarType.FinePrint,
                    color = ScholarColors.InkSecondary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = trailing
        )
    }
}

/**
 * Pure White Borderless Circular Action Button (Ref 1 & Ref 2 signature topbar/card control).
 */
@Composable
fun CircleIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    containerColor: Color = ScholarColors.Surface,
    iconTint: Color = ScholarColors.Ink,
    size: Dp = 40.dp,
    showBadgeDot: Boolean = false,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, tween(90), label = "circle_scale")

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .shadow(
                elevation = if (containerColor == ScholarColors.Surface) 4.dp else 0.dp,
                shape = CircleShape,
                ambientColor = ScholarColors.Shadow,
                spotColor = ScholarColors.Shadow
            )
            .clip(CircleShape)
            .background(containerColor)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(size * 0.46f)
        )
        if (showBadgeDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(ScholarColors.OrchidDeep)
            )
        }
    }
}

/**
 * High-Contrast Editorial Pill Button (Obsidian black by default, Ref 2 "JOIN NOW" style).
 * Zero chunky 3D lip; tactile smooth spring scale on press.
 */
@Composable
fun DuoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = ScholarColors.Obsidian,
    @Suppress("UNUSED_PARAMETER") lipColor: Color = ScholarColors.Obsidian,
    contentColor: Color = ScholarColors.OnColor,
    @Suppress("UNUSED_PARAMETER") borderColor: Color? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    @DrawableRes iconRes: Int? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "pill_btn_scale"
    )
    val effectiveFace = if (enabled) containerColor else ScholarColors.SurfaceSoft
    val effectiveFg = if (enabled) contentColor else ScholarColors.InkMuted

    Surface(
        color = effectiveFace,
        shape = CircleShape,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .scale(scale)
            .clip(CircleShape)
            .clickable(
                enabled = enabled && !loading,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = effectiveFg
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = effectiveFg,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
            }
            Text(
                text = text,
                style = ScholarType.CaptionBold,
                color = effectiveFg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DuoSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes iconRes: Int? = null
) {
    DuoButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        containerColor = ScholarColors.InputWell,
        contentColor = ScholarColors.Ink,
        enabled = enabled,
        iconRes = iconRes
    )
}

/**
 * Borderless Editorial Card: pure flat surface or saturated pastel block with large 24dp radius.
 * ZERO heavy borders, ZERO 3D chunky bottom lips.
 */
@Composable
fun DuoCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = ScholarColors.Surface,
    @Suppress("UNUSED_PARAMETER") borderColor: Color = Color.Transparent,
    @Suppress("UNUSED_PARAMETER") lipColor: Color = Color.Transparent,
    @Suppress("UNUSED_PARAMETER") showLip: Boolean = false,
    cornerRadius: Dp = ScholarRadius.Lg,
    padding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = tween(90),
        label = "card_scale"
    )

    Surface(
        color = backgroundColor,
        shape = shape,
        shadowElevation = if (backgroundColor == ScholarColors.Surface) 2.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(shape)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onClick
                        )
                } else {
                    Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/**
 * Solid Editorial Bento Action Tile (Ref 1 Orchid Pink + Deep Petrol Teal & Ref 2 Vivid Cards).
 */
@Composable
fun EditorialBentoTile(
    title: String,
    subtitle: String,
    @DrawableRes iconRes: Int,
    backgroundColor: Color,
    contentColor: Color,
    badgeBgColor: Color,
    arrowBgColor: Color,
    topRightTag: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(26.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(90), label = "bento_scale")

    Surface(
        color = backgroundColor,
        shape = shape,
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(badgeBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(19.dp)
                    )
                }
                if (!topRightTag.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBgColor)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = topRightTag,
                            style = ScholarType.FinePrint,
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = ScholarType.CardTitle,
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = ScholarType.FinePrint,
                        color = contentColor.copy(alpha = 0.72f),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(arrowBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

/**
 * Ref 1 Screen 1 "Stress indicator" inspired live pastel mini bar-chart pulse card.
 */
@Composable
fun StudyPulseMiniChartCard(
    title: String,
    badgeLabel: String,
    summaryText: String,
    barHeights: List<Float>,
    modifier: Modifier = Modifier
) {
    DuoCard(
        backgroundColor = ScholarColors.Surface,
        cornerRadius = 24.dp,
        padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(ScholarColors.PeriwinkleTint),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(ScholarColors.PeriwinkleDeep)
                    )
                }
                Column {
                    Text(
                        text = title,
                        style = ScholarType.CaptionBold,
                        color = ScholarColors.Ink,
                        maxLines = 1
                    )
                    Text(
                        text = summaryText,
                        style = ScholarType.FinePrint,
                        color = ScholarColors.InkMuted,
                        maxLines = 1
                    )
                }
            }
            PastelBadge(
                text = badgeLabel,
                bgColor = ScholarColors.InputWell,
                fgColor = ScholarColors.Ink
            )
        }

        val bars = if (barHeights.isEmpty()) listOf(0.4f, 0.25f, 0.5f, 0.65f, 0.55f, 0.85f, 0.7f, 0.45f, 0.6f, 0.5f) else barHeights
        val maxVal = bars.maxOrNull() ?: 1f
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
        ) {
            val count = bars.size
            val gap = 6.dp.toPx()
            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(6.dp.toPx())
            val radius = barW / 2f
            bars.forEachIndexed { idx, ratio ->
                val frac = ratio.coerceIn(0.18f, 1f)
                val bh = size.height * frac
                val x = idx * (barW + gap)
                // Monochromatic French Periwinkle tonal gradient with Velvet Midnight peak highlight
                val color = when {
                    ratio >= maxVal - 0.01f -> ScholarColors.ObsidianCard
                    frac >= 0.68f -> ScholarColors.Periwinkle
                    frac >= 0.48f -> ScholarColors.PeriwinkleLight
                    else -> ScholarColors.PeriwinkleSoft
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, size.height - bh),
                    size = Size(barW, bh),
                    cornerRadius = CornerRadius(radius, radius)
                )
            }
        }
    }
}

/**
 * Ref 1 Screen 3 7-Day Real Calendar Pill Strip with Deep Teal highlight on today.
 */
@Composable
fun WeekCalendarStrip(modifier: Modifier = Modifier) {
    val days = remember {
        val cal = Calendar.getInstance()
        val todayDom = cal.get(Calendar.DAY_OF_MONTH)
        val weekLabels = listOf("日", "一", "二", "三", "四", "五", "六")
        cal.add(Calendar.DAY_OF_MONTH, -3)
        (0..6).map { offset ->
            val dom = cal.get(Calendar.DAY_OF_MONTH)
            val dow = weekLabels[cal.get(Calendar.DAY_OF_WEEK) - 1]
            val isToday = offset == 3 && dom == todayDom
            cal.add(Calendar.DAY_OF_MONTH, 1)
            Triple(dow, dom.toString(), isToday)
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        days.forEach { (dow, dom, isToday) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = dow,
                    style = ScholarType.FinePrint,
                    color = if (isToday) ScholarColors.PeriwinkleDeep else ScholarColors.InkMuted
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isToday) ScholarColors.ObsidianCard else ScholarColors.Surface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = dom,
                        style = ScholarType.CaptionBold,
                        color = if (isToday) ScholarColors.OnColor else ScholarColors.Ink
                    )
                }
            }
        }
    }
}

/**
 * Borderless Editorial Companion Banner (used on Knowledge / Study / Settings).
 */
@Composable
fun MascotSpeechCard(
    mood: MascotMood,
    headline: String,
    subtitle: String,
    accentColor: Color = ScholarColors.PeriwinkleTint,
    @Suppress("UNUSED_PARAMETER") borderColor: Color = Color.Transparent,
    researchMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    DuoCard(
        backgroundColor = accentColor,
        cornerRadius = 26.dp,
        padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                ScholarMascot(
                    mood = mood,
                    size = 48.dp,
                    showParticles = false,
                    researchMode = researchMode
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = headline,
                    style = ScholarType.CardTitle,
                    color = ScholarColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = ScholarType.FinePrint,
                    color = ScholarColors.Ink.copy(alpha = 0.72f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Ref 1 & Ref 2 Borderless Pill Chip:
 * Selected = solid Obsidian black with crisp white text (or custom pastel fill);
 * Unselected = pure crisp white or pastel pill with zero border.
 */
@Composable
fun DuoChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accentColor: Color = ScholarColors.Obsidian,
    unselectedBg: Color = ScholarColors.Surface,
    @Suppress("UNUSED_PARAMETER") accentTint: Color = ScholarColors.Obsidian,
    accentText: Color = ScholarColors.OnColor,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(
        targetValue = if (selected) accentColor else unselectedBg,
        animationSpec = tween(160),
        label = "chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) accentText else ScholarColors.Ink,
        animationSpec = tween(160),
        label = "chip_fg"
    )

    Surface(
        color = bg,
        shape = CircleShape,
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp)
        ) {
            Text(
                text = label,
                style = if (selected) ScholarType.CaptionBold else ScholarType.Caption,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Ref 1 Screen 3 Borderless Pill Segmented Switcher (Day / Week / Month feel).
 */
@Composable
fun DuoSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    activeColor: Color = ScholarColors.Obsidian,
    activeTextColor: Color = ScholarColors.OnColor,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(ScholarColors.Surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(
                targetValue = if (selected) activeColor else Color.Transparent,
                animationSpec = tween(180),
                label = "seg_bg"
            )
            val fg by animateColorAsState(
                targetValue = if (selected) activeTextColor else ScholarColors.InkSecondary,
                animationSpec = tween(180),
                label = "seg_fg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { onSelect(index) }
                    .padding(vertical = 10.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = if (selected) ScholarType.CaptionBold else ScholarType.Caption,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Borderless Pure White Search / Chat Pill Input (Ref 1 Screen 2 & Ref 2 Screen 2).
 */
@Composable
fun DuoPillInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    containerColor: Color = ScholarColors.Surface,
    @DrawableRes leadingIcon: Int? = null,
    trailingContent: @Composable (() -> Unit)? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(24.dp),
        shadowElevation = if (containerColor == ScholarColors.Surface) 2.dp else 0.dp,
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    painter = painterResource(leadingIcon),
                    contentDescription = null,
                    tint = ScholarColors.InkMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = ScholarType.Caption,
                        color = ScholarColors.InkMuted,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = ScholarType.Caption.copy(color = ScholarColors.Ink),
                    singleLine = singleLine,
                    maxLines = maxLines,
                    cursorBrush = SolidColor(ScholarColors.Obsidian),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailingContent != null) {
                trailingContent()
            }
        }
    }
}

@Composable
fun DuoTextAction(
    text: String,
    onClick: () -> Unit,
    color: Color = ScholarColors.Ink,
    @DrawableRes iconRes: Int? = null,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = text,
            style = ScholarType.CaptionBold,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PastelBadge(
    text: String,
    bgColor: Color = ScholarColors.PeriwinkleTint,
    fgColor: Color = ScholarColors.PeriwinkleDeep
) {
    Surface(
        color = bgColor,
        shape = CircleShape
    ) {
        Text(
            text = text,
            style = ScholarType.FinePrint,
            color = fgColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/**
 * Sleek High-Contrast Course <-> Research Mode Pill Switcher (Obsidian / DeepTeal on pure white).
 */
@Composable
fun ModeSwitchPill(
    currentMode: AppMode,
    onSelect: (AppMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ScholarColors.Surface,
        shape = CircleShape,
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppMode.entries.forEach { mode ->
                val selected = mode == currentMode
                val activeBg = if (mode == AppMode.COURSE) ScholarColors.Obsidian else ScholarColors.PeriwinkleDeep
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) activeBg else Color.Transparent)
                        .clickable { onSelect(mode) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.shortLabel,
                        style = ScholarType.FinePrint.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp),
                        color = if (selected) ScholarColors.OnColor else ScholarColors.InkSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
