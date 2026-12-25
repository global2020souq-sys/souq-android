package com.globalsouq.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import kotlinx.coroutines.delay

/** Shared visual language for every GLOBAL SOUQ Android surface. */
internal object SouqPalette {
    // GLOBAL SOUQ — royal violet identity (deep night purple + electric violet, like the new brand look)
    val Petrol = Color(0xFF2A1B54)       // deep violet
    val PetrolDeep = Color(0xFF160D33)  // near-black violet
    val PetrolSoft = Color(0xFF4A3390)  // soft violet
    val Copper = Color(0xFF8B5CF6)      // electric violet accent
    val CopperBright = Color(0xFFA78BFA) // light violet for gradients
    val Ivory = Color(0xFFF3EFFA)       // lavender white
    val WarmWhite = Color(0xFFFEFDFE)
    val Charcoal = Color(0xFF0D0718)
    val Muted = Color(0xFF7D7794)
    val LightStone = Color(0xFFE9E4F4)
}

internal val SouqShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

internal val SouqTypography = Typography().copy(
    displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.35).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold),
    headlineSmall = TextStyle(fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
)

@Composable
internal fun SouqPageHeader(title: String, subtitle: String, modifier: Modifier = Modifier, eyebrow: String? = null) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (!eyebrow.isNullOrBlank()) Text(eyebrow.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, letterSpacing = 1.1.sp)
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SouqSectionHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SouqBrandHero(title: String, subtitle: String, actionLabel: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth(), shape = SouqShapes.large, colors = CardDefaults.cardColors(containerColor = SouqPalette.PetrolDeep), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(SouqPalette.PetrolDeep, SouqPalette.Petrol, SouqPalette.PetrolSoft))).padding(22.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(32.dp).background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = SouqPalette.Copper, modifier = Modifier.size(19.dp))
                    }
                    Text("GLOBAL SOUQ", color = SouqPalette.Ivory, style = MaterialTheme.typography.labelLarge, letterSpacing = 1.2.sp)
                }
                Spacer(Modifier.height(2.dp))
                Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall)
                Text(subtitle, color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onAction, colors = ButtonDefaults.buttonColors(containerColor = SouqPalette.Ivory, contentColor = SouqPalette.PetrolDeep), shape = RoundedCornerShape(14.dp)) {
                    Text(actionLabel, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun SouqInfoCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = modifier.fillMaxWidth(), shape = SouqShapes.medium, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

internal class SouqNavItem(val label: String, val icon: ImageVector, val selected: Boolean, val onClick: () -> Unit)

/** Bottom navigation: rounded sheet, selected tab gets a petrol pill behind its icon.
 *  An optional raised center action (the "+" create button) sits in the middle of the row. */
@Composable
internal fun SouqBottomBar(items: List<SouqNavItem>, centerAction: (() -> Unit)? = null, centerLabel: String = "") {
    val haptic = LocalHapticFeedback.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        shadowElevation = 14.dp,
        tonalElevation = 0.dp
    ) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (centerAction != null && items.size >= 4) {
                items.forEachIndexed { index, item ->
                    val pill by animateColorAsState(if (item.selected) MaterialTheme.colorScheme.primary else Color.Transparent, label = "souq-nav-pill")
                    val ink by animateColorAsState(if (item.selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, label = "souq-nav-ink")
                    val iconScale by animateFloatAsState(if (item.selected) 1.16f else 1f, label = "souq-nav-scale")
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); item.onClick() }.padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(Modifier.width(54.dp).height(30.dp).background(pill, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                            Icon(item.icon, contentDescription = item.label, tint = ink, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                        }
                        Text(
                            item.label,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                    // Drop the raised create button in the visual middle of the row.
                    if (index == (items.size / 2) - 1) Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(SouqAccentGradient).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                .clickable { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); centerAction() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, contentDescription = centerLabel.ifBlank { "Create" }, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            } else {
                items.forEach { item ->
                    val pill by animateColorAsState(if (item.selected) MaterialTheme.colorScheme.primary else Color.Transparent, label = "souq-nav-pill")
                    val ink by animateColorAsState(if (item.selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, label = "souq-nav-ink")
                    val iconScale by animateFloatAsState(if (item.selected) 1.16f else 1f, label = "souq-nav-scale")
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); item.onClick() }.padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Box(Modifier.width(54.dp).height(30.dp).background(pill, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                            Icon(item.icon, contentDescription = item.label, tint = ink, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                        }
                        Text(
                            item.label,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/** Round glass button used on the video rail (like, comment, save, share...). */
@Composable
internal fun SouqReelAction(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = Color.White) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(Modifier.size(46.dp).background(Color(0x66000000), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(24.dp))
        }
        if (label.isNotBlank()) Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

/** Round avatar showing the first letter of a name (stores, chats). */
@Composable
internal fun SouqAvatarInitial(name: String, size: androidx.compose.ui.unit.Dp) {
    // Warm petrol-to-copper gradient keeps avatars on-brand in light and dark.
    Box(
        Modifier.size(size)
            .background(
                Brush.linearGradient(listOf(SouqPalette.Petrol, SouqPalette.PetrolSoft, SouqPalette.Copper.copy(alpha = 0.85f))),
                CircleShape
            )
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(name.trim().take(1).uppercase().ifBlank { "S" }, color = SouqPalette.Ivory, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

/** Small copper counter bubble (unread messages, notifications). */
@Composable
internal fun SouqBadge(count: Int) {
    Box(Modifier.defaultMinSize(minWidth = 22.dp, minHeight = 22.dp).background(SouqPalette.Copper, CircleShape).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(if (count > 99) "99+" else count.toString(), color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

/** Home hero: dark gradient, soft gold/white discs and an embedded search pill. */
@Composable
internal fun SouqHomeHero(title: String, subtitle: String, searchLabel: String, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Brush.linearGradient(listOf(SouqPalette.PetrolDeep, SouqPalette.Petrol, SouqPalette.PetrolSoft)))) {
        // Diagonal light sheen for depth, matching the auth hero.
        Box(
            Modifier.matchParentSize().graphicsLayer { rotationZ = -18f }
                .background(
                    Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.06f), Color.Transparent)
                    )
                )
        )
        Box(Modifier.align(Alignment.TopEnd).offset(x = 40.dp, y = (-40).dp).size(150.dp).background(SouqPalette.Copper.copy(alpha = 0.22f), CircleShape))
        Box(Modifier.align(Alignment.BottomStart).offset(x = (-30).dp, y = 30.dp).size(110.dp).background(Color.White.copy(alpha = 0.07f), CircleShape))
        // Small copper ring accent, echoing the brand mark's halo.
        Box(
            Modifier.align(Alignment.BottomEnd).offset(x = 26.dp, y = (-18).dp).size(56.dp)
                .border(3.dp, SouqPalette.Copper.copy(alpha = 0.35f), CircleShape)
        )
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("GLOBAL SOUQ", color = SouqPalette.Copper, style = MaterialTheme.typography.labelLarge, letterSpacing = 2.sp)
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Text(subtitle, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            val searchPress = remember { MutableInteractionSource() }
            Row(
                Modifier.souqPressScale(searchPress, pressedScale = 0.98f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).clickable(interactionSource = searchPress, indication = ripple(), onClick = onSearch).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Search icon sits on a copper disc instead of floating bare.
                Box(Modifier.size(30.dp).background(SouqPalette.Copper.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(SouqIcons.Search, contentDescription = null, tint = SouqPalette.Copper, modifier = Modifier.size(19.dp))
                }
                Text(searchLabel, color = SouqPalette.Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Category tile: tinted icon badge, bold title, soft outline. */
@Composable
internal fun SouqTile(title: String, subtitle: String, icon: ImageVector, accent: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    Column(
        modifier.souqPressScale(press).heightIn(min = 138.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, SouqPalette.Copper.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
            .clickable(interactionSource = press, indication = ripple(), onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(48.dp).background(accent.copy(alpha = 0.16f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(26.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Tap-to-pick date field (calendar dialog) that still produces YYYY-MM-DD for the API. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SouqDateField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    readOnly: Boolean = false,
    yearRange: IntRange = 1920..2100,
    initialYearMillis: Long? = null
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            supportingText = if (supportingText != null) ({ Text(supportingText) }) else null,
            leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        )
        if (!readOnly) Box(Modifier.matchParentSize().clickable { open = true })
    }
    if (open) {
        val state = rememberDatePickerState(initialDisplayedMonthMillis = initialYearMillis, yearRange = yearRange)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) onValueChange(java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString())
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("✕") } }
        ) { DatePicker(state = state) }
    }
}

/** Wide action banner: tinted icon badge + title + one-line subtitle. */
@Composable
internal fun SouqBanner(title: String, subtitle: String, icon: ImageVector, container: Color, ink: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val press = remember { MutableInteractionSource() }
    Row(
        modifier.souqPressScale(press).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(container).clickable(interactionSource = press, indication = ripple(), onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(52.dp).background(ink.copy(alpha = 0.14f), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.8f))
        }
    }
}

/** Small pill shortcut (icon + label) for horizontally scrolling quick-access rows. */
@Composable
internal fun SouqShortcut(label: String, icon: ImageVector, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier.souqPressScale(press).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, SouqPalette.Copper.copy(alpha = 0.28f), RoundedCornerShape(50))
            .clickable(interactionSource = press, indication = ripple(), onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Friendly empty/placeholder state: tinted icon disc, title and one-line hint. */
@Composable
internal fun SouqEmptyState(icon: ImageVector, title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(72.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Six separate digit boxes backed by one invisible text field (keyboard opens automatically). */
@Composable
internal fun SouqOtpInput(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit, length: Int = 6) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(length)) },
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
        decorationBox = { innerTextField ->
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.size(1.dp).alpha(0f)) { innerTextField() }
                Row(
                    Modifier.fillMaxWidth().clickable { runCatching { focusRequester.requestFocus() } },
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    repeat(length) { index ->
                        val digit = value.getOrNull(index)?.toString().orEmpty()
                        val active = index == value.length
                        Box(
                            Modifier.size(width = 46.dp, height = 58.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (digit.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .border(if (active) 2.dp else 1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) { Text(digit, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }
        }
    )
}

/** Press micro-interaction: gently scales the element down while pressed.
 *  Pair it with clickable(interactionSource = ..., indication = ripple(), onClick = ...). */
@Composable
internal fun Modifier.souqPressScale(interactionSource: MutableInteractionSource, pressedScale: Float = 0.965f): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, label = "souq-press-scale")
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/** One-shot entrance: content fades in and rises when it first appears, keeping its layout space. */
@Composable
internal fun SouqEntrance(modifier: Modifier = Modifier, delayMillis: Int = 0, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (delayMillis > 0) delay(delayMillis.toLong()); shown = true }
    val progress by animateFloatAsState(if (shown) 1f else 0f, animationSpec = tween(340), label = "souq-entrance")
    Box(modifier.graphicsLayer { alpha = progress; translationY = (1f - progress) * 36f }) { content() }
}

/** Shimmering placeholder block shown while content loads. */
@Composable
internal fun SouqSkeleton(modifier: Modifier = Modifier, cornerRadius: Int = 16) {
    val pulse = rememberInfiniteTransition(label = "souq-skeleton")
    val alpha by pulse.animateFloat(initialValue = 0.4f, targetValue = 0.85f, animationSpec = infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "souq-skeleton-alpha")
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha), RoundedCornerShape(cornerRadius.dp)))
}

/** Skeleton list shown instead of a bare spinner while a screen loads its rows. */
@Composable
internal fun SouqSkeletonList(rows: Int = 4, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(rows) { index ->
            SouqEntrance(delayMillis = index * 70) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SouqSkeleton(Modifier.size(62.dp), cornerRadius = 18)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        SouqSkeleton(Modifier.fillMaxWidth(0.72f).height(16.dp), cornerRadius = 8)
                        SouqSkeleton(Modifier.fillMaxWidth(0.48f).height(13.dp), cornerRadius = 7)
                        SouqSkeleton(Modifier.fillMaxWidth(0.3f).height(13.dp), cornerRadius = 7)
                    }
                }
            }
        }
    }
}
