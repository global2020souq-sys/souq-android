package com.globalsouq.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ------------------------------------------------------------------------------------------------
 * GLOBAL SOUQ — premium component layer.
 *
 * Everything here is theme aware: no hard-coded ink colours, so the same components read correctly
 * in the light "bone & terracotta" theme and in the dark "espresso" theme.
 * ---------------------------------------------------------------------------------------------- */

/** The brand's signature deep-violet gradient used for hero surfaces (always dark, so white ink is always safe). */
internal val SouqBrandGradient = Brush.linearGradient(
    listOf(
        Color(0xFF1A1040),
        SouqPalette.PetrolDeep,
        SouqPalette.Petrol,
        SouqPalette.PetrolSoft
    )
)

/** Electric violet gradient used for primary calls to action. */
internal val SouqAccentGradient = Brush.linearGradient(
    listOf(Color(0xFFA78BFA), SouqPalette.Copper, Color(0xFF6D28D9))
)

/**
 * Full-bleed brand header: espresso gradient, soft light discs, optional back/settings actions,
 * a logo badge, title and subtitle. Used by every auth surface.
 */
@Composable
internal fun SouqGradientHero(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showLogo: Boolean = true,
    content: (@Composable ColumnScope.() -> Unit)? = null
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))
            .background(SouqBrandGradient)
    ) {
        // Diagonal light sheen: a soft band of light sweeping the gradient for depth.
        Box(
            Modifier.matchParentSize().graphicsLayer { rotationZ = -18f }
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.06f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            Modifier.align(Alignment.TopEnd).offset(x = 46.dp, y = (-52).dp).size(168.dp)
                .background(SouqPalette.Copper.copy(alpha = 0.24f), CircleShape)
        )
        Box(
            Modifier.align(Alignment.BottomStart).offset(x = (-38).dp, y = 34.dp).size(124.dp)
                .background(Color.White.copy(alpha = 0.06f), CircleShape)
        )
        Box(
            Modifier.align(Alignment.TopStart).offset(x = (-30).dp, y = (-20).dp).size(96.dp)
                .background(Color.White.copy(alpha = 0.05f), CircleShape)
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
            if (leading != null || trailing != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(44.dp)) { leading?.invoke() }
                    Box(Modifier.size(44.dp)) { trailing?.invoke() }
                }
            }
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (showLogo) {
                    // Copper glow disc behind the badge gives the mark a soft halo.
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(96.dp)
                                .background(SouqPalette.Copper.copy(alpha = 0.28f), CircleShape)
                        )
                        Box(
                            Modifier.size(84.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(26.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(26.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            SouqBrandMark(Modifier.fillMaxSize().padding(11.dp), showRing = true)
                        }
                    }
                }
                if (!eyebrow.isNullOrBlank()) {
                    Text(
                        eyebrow.uppercase(),
                        color = SouqPalette.Copper,
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 2.2.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    title,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
            content?.let {
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth(), content = it)
            }
        }
    }
}

/** Circular translucent icon button that sits on top of the dark brand gradient. */
@Composable
internal fun SouqHeroIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(21.dp))
    }
}

/** Animated two-option segmented control with a sliding espresso pill. */
@Composable
internal fun SouqSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = options.size.coerceAtLeast(1)
    val trackShape = RoundedCornerShape(50)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, trackShape)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / count
        val offset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, count - 1),
            animationSpec = tween(260),
            label = "souq-segmented-offset"
        )
        Box(
            Modifier.offset(x = offset).width(segmentWidth).fillMaxHeight()
                .clip(trackShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Row(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, label ->
                val active = index == selectedIndex
                val ink by animateColorAsState(
                    if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "souq-segmented-ink"
                )
                Box(
                    Modifier.weight(1f).clip(trackShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { if (!active) onSelect(index) }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = ink,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Numbered step rail with animated connector fill and captions underneath. */
@Composable
internal fun SouqStepRail(
    labels: List<String>,
    currentStep: Int,
    modifier: Modifier = Modifier
) {
    if (labels.isEmpty()) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { index, _ ->
                val done = index < currentStep
                val active = index == currentStep
                val fill by animateColorAsState(
                    when {
                        done || active -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "souq-step-fill"
                )
                val scale by animateFloatAsState(if (active) 1.1f else 1f, label = "souq-step-scale")
                Box(
                    Modifier.size(30.dp)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                        .background(fill, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Icon(
                            Icons.Default.Check, null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    } else {
                        Text(
                            "${index + 1}",
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (index < labels.lastIndex) {
                    val lineColor by animateColorAsState(
                        if (index < currentStep) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        label = "souq-step-line"
                    )
                    Box(
                        Modifier.weight(1f).padding(horizontal = 5.dp).height(3.dp)
                            .background(lineColor, RoundedCornerShape(2.dp))
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEachIndexed { index, label ->
                Text(
                    label,
                    fontSize = 11.sp,
                    maxLines = 1,
                    fontWeight = if (index == currentStep) FontWeight.Bold else FontWeight.Normal,
                    color = if (index == currentStep) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Rounded filled text field with a leading icon and an inline validation glyph.
 * `state` is null (neutral), true (valid) or false (invalid).
 */
@Composable
internal fun SouqTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    state: Boolean? = null,
    supportingText: String? = null,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onDone: (() -> Unit)? = null,
    prefix: String? = null,
    maxLines: Int = 1
) {
    val shape = RoundedCornerShape(18.dp)
    val accent = when (state) {
        true -> Color(0xFF2E7D32)
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.primary
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = maxLines == 1,
            maxLines = maxLines,
            shape = shape,
            textStyle = MaterialTheme.typography.bodyLarge,
            prefix = prefix?.let { { Text(it, fontWeight = FontWeight.SemiBold, color = accent) } },
            leadingIcon = leadingIcon?.let {
                {
                    Icon(it, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
                }
            },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailing?.invoke()
                    when (state) {
                        true -> Icon(
                            Icons.Default.CheckCircle, null, tint = Color(0xFF2E7D32),
                            modifier = Modifier.size(20.dp)
                        )
                        false -> Icon(
                            Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        null -> Unit
                    }
                }
            },
            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
            visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (isPassword) KeyboardType.Password else keyboardType,
                imeAction = imeAction
            ),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                focusedIndicatorColor = accent,
                unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
                disabledIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
                focusedLabelColor = accent,
                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                cursorColor = accent
            )
        )
        if (!supportingText.isNullOrBlank()) {
            Text(
                supportingText,
                style = MaterialTheme.typography.labelSmall,
                color = when (state) {
                    false -> MaterialTheme.colorScheme.error
                    true -> Color(0xFF2E7D32)
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

/** Terracotta gradient primary button with an inline loading spinner. */
@Composable
internal fun SouqPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null
) {
    val shape = RoundedCornerShape(18.dp)
    val active = enabled && !loading
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .shadow(if (active) 10.dp else 0.dp, shape, spotColor = Color(0x66000000))
            .clip(shape)
            .then(
                if (active) Modifier.background(SouqAccentGradient)
                else Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
            )
            .clickable(enabled = active, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // Top highlight band: a sliver of light along the button's upper edge.
        if (active) {
            Box(
                Modifier.fillMaxWidth().height(24.dp).align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.20f), Color.Transparent)
                        )
                    )
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(19.dp),
                    strokeWidth = 2.2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else if (icon != null) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
            }
            Text(
                label,
                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall
            )
        }
    }
}

/** Quiet secondary action rendered as an outlined pill. */
@Composable
internal fun SouqGhostButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .border(1.2.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/** Four animated bars + a caption describing password strength. */
@Composable
internal fun SouqPasswordMeter(score: Int, caption: String, modifier: Modifier = Modifier) {
    val clamped = score.coerceIn(0, 4)
    val color = when (clamped) {
        0, 1 -> MaterialTheme.colorScheme.error
        2 -> Color(0xFFB45309)
        3 -> Color(0xFF0F766E)
        else -> Color(0xFF2E7D32)
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val idle = MaterialTheme.colorScheme.surfaceVariant
            repeat(4) { index ->
                val on = index < clamped
                val barColor by animateColorAsState(
                    targetValue = if (on) color else idle,
                    animationSpec = tween(220),
                    label = "souq-pw-bar"
                )
                Box(
                    Modifier.weight(1f).height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor)
                )
            }
        }
        if (caption.isNotBlank()) {
            Text(caption, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Three small trust chips shown under the auth card ("encrypted", "verified sellers", ...). */
@Composable
internal fun SouqTrustRow(items: List<String>, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        items.forEach { item ->
            Row(
                Modifier.clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    Icons.Default.VerifiedUser, null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    item,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/** Section header with an optional trailing "see all" action. */
@Composable
internal fun SouqSectionBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(width = 4.dp, height = 34.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SouqAccentGradient)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Product card used on the home carousels and grids: image with soft scrim, title, store, price
 * and rating. `imageUrl` may be blank — a tinted placeholder is drawn instead.
 */
@Composable
internal fun SouqProductCard(
    title: String,
    storeName: String,
    priceText: String,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    rating: String? = null,
    badge: String? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), shape)
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier.fillMaxWidth().height(132.dp)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                )
        ) {
            if (!imageUrl.isNullOrBlank()) {
                coil.compose.AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    SouqIcons.Bag, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.align(Alignment.Center).size(38.dp)
                )
            }
            if (!badge.isNullOrBlank()) {
                Box(
                    Modifier.align(Alignment.TopStart).padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(SouqPalette.Copper)
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        badge,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                minLines = 2
            )
            if (storeName.isNotBlank()) {
                Text(
                    storeName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    priceText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                if (!rating.isNullOrBlank() && rating != "0" && rating != "0.0") {
                    Icon(
                        Icons.Default.Star, null,
                        tint = SouqPalette.Copper,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        rating,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/** Compact square shortcut used in the home quick-action grid. */
@Composable
internal fun SouqQuickAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int = 0
) {
    Column(
        modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                Modifier.size(54.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        RoundedCornerShape(19.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon, null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(25.dp)
                )
            }
            if (badge > 0) {
                Box(Modifier.offset(x = 4.dp, y = (-4).dp)) { SouqBadge(badge) }
            }
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/** Rounded category chip with icon + label, used in the horizontal category rail. */
@Composable
internal fun SouqCategoryChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    val bg by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        label = "souq-cat-bg"
    )
    val ink by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        label = "souq-cat-ink"
    )
    Column(
        modifier.width(78.dp).clip(shape).background(bg)
            .border(1.dp, if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(24.dp))
        Text(
            label,
            color = ink,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Thin status strip: tinted row with icon + message. */
@Composable
internal fun SouqStatusStrip(
    message: String,
    success: Boolean,
    modifier: Modifier = Modifier
) {
    if (message.isBlank()) return
    val bg = if (success) Color(0xFFE8F5E9) else MaterialTheme.colorScheme.errorContainer
    val ink = if (success) Color(0xFF1B5E20) else MaterialTheme.colorScheme.onErrorContainer
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Icon(
            if (success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(19.dp)
        )
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = ink,
            fontWeight = FontWeight.Medium
        )
    }
}

/** Small outlined "info" card used for hints and reassurance copy. */
@Composable
internal fun SouqHintCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
            .padding(13.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier.size(32.dp).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(17.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
            )
        }
    }
}
