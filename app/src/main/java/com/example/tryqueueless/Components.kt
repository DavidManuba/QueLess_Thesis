package com.example.tryqueueless

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.tryqueueless.ui.theme.LocalExtendedColors

/* Reusable, accessible building blocks used by every screen.
 * They read LocalA11y so big-button mode and high contrast apply everywhere. */

/** Screen/section heading. TalkBack users can jump between headings. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, large: Boolean = false) {
    Text(
        text = text,
        style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.semantics { heading() }
    )
}

/** Card with a soft surface. In High contrast it gets a bright border. */
@Composable
fun QCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalExtendedColors.current
    val border = when {
        selected -> BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
        ext.cardBorder != null -> BorderStroke(2.dp, ext.cardBorder)
        else -> null
    }
    val colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor)
    // A soft shadow lifts white cards off the cream background (none in High contrast: it uses borders).
    val elevation = CardDefaults.cardElevation(defaultElevation = if (ext.cardBorder == null) 1.dp else 0.dp)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = MaterialTheme.shapes.large, colors = colors, border = border, elevation = elevation, content = content)
    } else {
        Card(modifier = modifier, shape = MaterialTheme.shapes.large, colors = colors, border = border, elevation = elevation, content = content)
    }
}

enum class ButtonTone { PRIMARY, SECONDARY, DANGER }

/** Full-width button that grows with text size and big-button mode. */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    tone: ButtonTone = ButtonTone.PRIMARY
) {
    val a11y = LocalA11y.current
    val mod = modifier.fillMaxWidth().heightIn(min = a11y.buttonHeight)
    val padding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    val inner: @Composable RowScope.() -> Unit = {
        if (loading) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = LocalContentColor.current)
            Spacer(Modifier.width(12.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
    when (tone) {
        ButtonTone.PRIMARY -> Button(
            onClick = onClick, modifier = mod, enabled = enabled && !loading,
            shape = MaterialTheme.shapes.medium, contentPadding = padding, content = inner
        )
        ButtonTone.SECONDARY -> OutlinedButton(
            onClick = onClick, modifier = mod, enabled = enabled && !loading,
            shape = MaterialTheme.shapes.medium, contentPadding = padding,
            border = BorderStroke(if (a11y.isHighContrast) 2.5.dp else 1.5.dp, MaterialTheme.colorScheme.primary),
            content = inner
        )
        ButtonTone.DANGER -> OutlinedButton(
            onClick = onClick, modifier = mod, enabled = enabled && !loading,
            shape = MaterialTheme.shapes.medium, contentPadding = padding,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.error),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            content = inner
        )
    }
}

/** A whole row that toggles a switch. The full row is the touch target. */
@Composable
fun SettingSwitchRow(
    title: String,
    description: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null
) {
    val a11y = LocalA11y.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = a11y.minTouch + 8.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left-handed mode: the switch moves to the left, where the thumb is.
        if (a11y.leftHanded) {
            Switch(checked = checked, onCheckedChange = null)
            Spacer(Modifier.width(16.dp))
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (description != null) {
                Spacer(Modifier.height(2.dp))
                Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!a11y.leftHanded) {
            Spacer(Modifier.width(12.dp))
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

/**
 * A whole card that is ONE toggle button (no checkbox at the side).
 * ON  = filled color + thick border + check badge (shape AND color, so it
 *       doesn't depend on color vision). TalkBack says "on" / "off".
 */
@Composable
fun ToggleCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    leading: @Composable (() -> Unit)? = null
) {
    val a11y = LocalA11y.current
    val ext = LocalExtendedColors.current
    val shape = MaterialTheme.shapes.large
    val container = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val content = if (checked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val border = when {
        checked -> BorderStroke(if (a11y.isHighContrast) 4.dp else 2.5.dp, MaterialTheme.colorScheme.primary)
        ext.cardBorder != null -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    CompositionLocalProvider(LocalContentColor provides content) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = a11y.minTouch + 12.dp)
                .clip(shape)
                .background(container)
                .border(border, shape)
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                    if (checked) {
                        // Word + color, so the state never depends on color alone.
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "ON",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                .clearAndSetSemantics { }
                        )
                    }
                }
                if (description != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(description, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Checkbox row, the whole row is tappable. */
@Composable
fun CheckRow(text: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, supporting: String? = null) {
    val a11y = LocalA11y.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = a11y.minTouch)
            .clip(MaterialTheme.shapes.medium)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Radio-style option card (used for payment method and theme). */
@Composable
fun ChoiceCard(
    title: String,
    description: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null
) {
    val a11y = LocalA11y.current
    QCard(
        modifier = modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        selected = selected
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = a11y.minTouch).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(12.dp))
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** − 2 + stepper with clear spoken labels. */
@Composable
fun QuantityStepper(
    quantity: Int,
    itemName: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    minQuantity: Int = 0
) {
    val a11y = LocalA11y.current
    val removes = quantity <= 1 && minQuantity == 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(
            onClick = onDecrease,
            enabled = quantity > minQuantity,
            modifier = Modifier.size(a11y.minTouch)
        ) {
            Icon(
                if (removes) Icons.Filled.Delete else Icons.Filled.Remove,
                contentDescription = if (removes) "Remove $itemName from cart" else "One less $itemName"
            )
        }
        Text(
            text = "$quantity",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(min = 44.dp)
                .semantics {
                    contentDescription = "Quantity $quantity"
                    liveRegion = LiveRegionMode.Polite
                }
        )
        FilledIconButton(onClick = onIncrease, modifier = Modifier.size(a11y.minTouch)) {
            Icon(Icons.Filled.Add, contentDescription = "One more $itemName")
        }
    }
}

/** Small rounded label like "Best Seller" or "PRIORITY". */
@Composable
fun StatusPill(text: String, container: Color, content: Color, icon: ImageVector? = null) {
    val ext = LocalExtendedColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(container)
            .then(if (ext.cardBorder != null) Modifier.border(1.5.dp, ext.cardBorder, CircleShape) else Modifier)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = content, style = MaterialTheme.typography.labelLarge)
    }
}

/** Colored message box. */
@Composable
fun InfoBanner(
    text: String,
    icon: ImageVector = Icons.Filled.Info,
    container: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    title: String? = null,
    live: Boolean = false,
    working: Boolean = false
) {
    val reduceMotion = LocalA11y.current.reduceMotion
    QCard(containerColor = container, contentColor = content, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .padding(16.dp)
                .semantics(mergeDescendants = true) { if (live) liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.Top
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium)
                if (working) {
                    Spacer(Modifier.height(10.dp))
                    // "Still working" bar. With Reduce Motion it stays still.
                    if (reduceMotion) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(content.copy(alpha = 0.2f))
                                .clearAndSetSemantics { }
                        ) {
                            Box(Modifier.fillMaxWidth(0.5f).fillMaxHeight().background(content))
                        }
                    } else {
                        LinearProgressIndicator(
                            color = content,
                            trackColor = content.copy(alpha = 0.2f),
                            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }
                        )
                    }
                }
            }
        }
    }
}

/** Emoji picture in a circle. Decorative: hidden from TalkBack. Size never changes with text size. */
@Composable
fun Pictogram(emoji: String, size: Dp, background: Color = MaterialTheme.colorScheme.secondaryContainer) {
    val fontSize = with(LocalDensity.current) { (size * 0.52f).toSp() }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        Text(emoji, fontSize = fontSize)
    }
}

/** Limits how big text may get inside fixed-height bars (bottom nav, badges). */
@Composable
fun CappedFontScale(max: Float, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(max)), content = content)
}

/** Label + value row for prices. */
@Composable
fun PriceRow(label: String, value: String, bold: Boolean = false, valueColor: Color = Color.Unspecified) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = if (bold) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = valueColor
        )
    }
}

/** Empty-state message with picture and one clear action. */
@Composable
fun EmptyState(emoji: String, title: String, message: String, actionText: String?, onAction: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Pictogram(emoji, 96.dp)
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(8.dp))
            BigButton(actionText, onAction)
        }
    }
}

/* ============================ Cafe-style pieces ============================ */

/** Small spaced-out heading like "MY ACCOUNT". TalkBack treats it as a heading. */
@Composable
fun CapsHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.semantics { heading() }
    )
}

/**
 * Promo-style banner: cocoa gradient, serif title, short text and one pill button.
 * The WHOLE banner is the button (big target). The decoration is hidden from TalkBack.
 */
@Composable
fun BrandBanner(
    title: String,
    text: String,
    buttonText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    decoration: String? = null,
    navy: Boolean = false            // navy "member" colors instead of cocoa
) {
    val ext = LocalExtendedColors.current
    val shape = MaterialTheme.shapes.large
    val top = if (navy) ext.memberTop else ext.bannerTop
    val bottom = if (navy) ext.memberBottom else ext.bannerBottom
    val onColor = if (navy) ext.onMember else ext.onBanner
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .then(if (ext.cardBorder != null) Modifier.border(2.dp, ext.cardBorder, shape) else Modifier)
            .clickable(role = Role.Button, onClickLabel = buttonText, onClick = onClick)
            .semantics(mergeDescendants = true) { }
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (eyebrow != null) {
                    Text(
                        eyebrow.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        letterSpacing = 1.5.sp,
                        color = onColor.copy(alpha = 0.85f)
                    )
                }
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = onColor,
                    modifier = Modifier.semantics { heading() }
                )
                Text(text, style = MaterialTheme.typography.bodyMedium, color = onColor)
                Spacer(Modifier.height(6.dp))
                Text(
                    buttonText.uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    letterSpacing = 1.sp,
                    color = ext.onBannerButton,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ext.bannerButton)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
            if (decoration != null) {
                Spacer(Modifier.width(12.dp))
                Text(
                    decoration,
                    fontSize = 44.sp,
                    lineHeight = 52.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.clearAndSetSemantics { }
                )
            }
        }
    }
}

/** One icon + label button in the quick-action row on Home. */
@Composable
fun QuickAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spokenLabel: String = label
) {
    val a11y = LocalA11y.current
    Column(
        modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = a11y.minTouch + 24.dp)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = spokenLabel },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier
                .size(if (a11y.bigButtons) 56.dp else 48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(26.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A tappable list row with an icon and a chevron (like "FAQ  >"). */
@Composable
fun MenuListRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    val a11y = LocalA11y.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = a11y.minTouch + 12.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
