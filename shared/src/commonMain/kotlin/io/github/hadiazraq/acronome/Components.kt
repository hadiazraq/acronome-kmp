package io.github.hadiazraq.acronome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.roundToInt

val CardShape = RoundedCornerShape(14.dp)

/** 5489 → "5,489". */
fun formatCount(n: Int): String {
    val s = n.toString()
    return buildString { s.forEachIndexed { i, c -> if (i > 0 && (s.length - i) % 3 == 0) append(','); append(c) } }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.headlineLarge, modifier = modifier)

/** Quiet grey heading above a group of content ("28 meanings", "Text", "AI assistant"). */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(
        text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
    )

/** Solid content card: concentric corners, hairline edge instead of a shadow. */
@Composable
fun CardSurface(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(CardShape).background(MaterialTheme.colorScheme.card)
            .border(1.dp, MaterialTheme.colorScheme.hairline, CardShape).padding(padding),
        content = content,
    )
}

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.hairline))

@Composable
fun AppIcon(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, size: Dp = 22.dp, modifier: Modifier = Modifier) =
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier.size(size))

@Composable
fun IconAction(
    icon: ImageVector, description: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, size: Dp = 40.dp,
) {
    Box(modifier.size(size).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** Teal-tinted capsule for a field of research ("Neuroscience"). */
@Composable
fun FieldChip(text: String) =
    Text(
        text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.accentTint).padding(horizontal = 10.dp, vertical = 4.dp),
    )

/** "Checked", "MEDLINE", "Human gene" or, for AI answers, "AI · not verified" in orange. */
@Composable
fun SourceBadge(e: Entry) {
    val ai = e.aiGenerated
    Text(
        if (ai) "AI · not verified" else e.source.label,
        style = MaterialTheme.typography.labelSmall,
        color = if (ai) MaterialTheme.colorScheme.warning else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

/** How much of all MEDLINE definitions of this abbreviation use this meaning. */
@Composable
fun ShareBar(share: Double, count: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(96.dp).height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))) {
            Box(Modifier.width(max(6.0, 96.0 * share).dp).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
        Text("${(share * 100).roundToInt()} % of uses", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("· ${formatCount(count)}× in MEDLINE", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun GermanRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "DE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 6.dp, vertical = 2.dp),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Rounded search field with a magnifier and a clear button, like the Mac and iPhone search bar. */
@Composable
fun CapsuleSearchField(
    value: String, onValueChange: (String) -> Unit, placeholder: String,
    modifier: Modifier = Modifier, focusRequester: FocusRequester? = null,
    height: Dp = 50.dp, textSize: Int = 18,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.height(height).clip(CircleShape).background(cs.card).border(1.dp, cs.hairline, CircleShape).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(AppIcons.Search, cs.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = cs.outline, fontSize = textSize.sp, maxLines = 1)
            BasicTextField(
                value = value, onValueChange = onValueChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface, fontSize = textSize.sp),
                cursorBrush = SolidColor(cs.primary),
                modifier = Modifier.fillMaxWidth().then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            )
        }
        if (value.isNotEmpty()) IconAction(AppIcons.Close, "Clear", { onValueChange("") }, size = 36.dp, tint = cs.outline)
    }
}

/** Pill-shaped segmented control (Abbreviation | Term). */
@Composable
fun SegmentedCapsule(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.height(44.dp).clip(CircleShape).background(cs.card).border(1.dp, cs.hairline, CircleShape).padding(3.dp)) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                    .background(if (i == selected) cs.secondaryContainer else Color.Transparent).clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (i == selected) cs.onSurface else cs.onSurfaceVariant)
            }
        }
    }
}

enum class PillStyle { Filled, Tonal, Outline }

@Composable
fun PillButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    style: PillStyle = PillStyle.Tonal, icon: ImageVector? = null, enabled: Boolean = true, height: Dp = 40.dp,
) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when (style) {
        PillStyle.Filled -> cs.primary to cs.onPrimary
        PillStyle.Tonal -> cs.surfaceContainerHigh to cs.primary
        PillStyle.Outline -> Color.Transparent to cs.onSurface
    }
    Row(
        modifier.height(height).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).background(bg)
            .then(if (style == PillStyle.Outline) Modifier.border(1.dp, cs.outlineVariant, CircleShape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { AppIcon(icon, fg, 18.dp); Spacer(Modifier.width(7.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

/** A keyboard key in the footer hints ("Enter", "Ctrl+E"). */
@Composable
fun KeyCap(text: String) =
    Text(
        text, style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 7.dp, vertical = 3.dp),
    )

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    CardSurface(modifier, padding = 14.dp) {
        Text(value, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }

/** Corner shape for row [i] of [n] in a grouped list: only the first and last rows are rounded. */
fun groupShape(i: Int, n: Int, r: Dp = 14.dp) = RoundedCornerShape(
    topStart = if (i == 0) r else 0.dp, topEnd = if (i == 0) r else 0.dp,
    bottomStart = if (i == n - 1) r else 0.dp, bottomEnd = if (i == n - 1) r else 0.dp,
)

/** Tappable teal text for links ("MeSH", "PubMed"). */
@Composable
fun LinkText(text: String, onClick: () -> Unit) =
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
    )
