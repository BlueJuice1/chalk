package app.chalk.timer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------- Icons (simple stroke icons drawn from SVG path data) ----------------

private fun icon(vararg paths: String, filled: Boolean = false, stroke: Float = 2f): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    fill = if (filled) SolidColor(Color.White) else null,
                    stroke = if (filled) null else SolidColor(Color.White),
                    strokeLineWidth = stroke,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

object Icons {
    val Back = icon("M15 6l-6 6 6 6")
    val Close = icon("M6 6l12 12", "M18 6L6 18")
    val Chevron = icon("M9 6l6 6-6 6")
    val Plus = icon("M12 5v14", "M5 12h14")
    val Play = icon("M7 4v16l13-8z", filled = true)
    val Pause = icon("M6 5h4v14H6z", "M14 5h4v14h-4z", filled = true)
    val SoundOn = icon("M11 5L6 9H3v6h3l5 4z", "M15.5 8.5a5 5 0 0 1 0 7", "M18.5 5.5a9 9 0 0 1 0 13")
    val SoundOff = icon("M11 5L6 9H3v6h3l5 4z", "M16 9l6 6", "M22 9l-6 6")
    val List = icon("M8 6h13", "M8 12h13", "M8 18h13", "M3 6h.01", "M3 12h.01", "M3 18h.01")
    val More = icon("M12 4.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3z", "M12 10.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3z", "M12 16.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3z", filled = true)
    val Settings = icon(
        "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z",
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
        stroke = 1.8f,
    )
    val Shield = icon("M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z", "M9 12l2 2 4-4")
    val Stopwatch = icon("M12 6a7.5 7.5 0 1 0 0 15a7.5 7.5 0 1 0 0-15z", "M12 10v3.5l2 1.5", "M10 2.5h4", "M18.5 6l1.5-1.5", stroke = 2f)
    val Hourglass = icon("M6 3h12", "M6 21h12", "M7 3c0 5 10 5 10 9s-10 4-10 9", "M17 3c0 5-10 5-10 9s10 4 10 9", stroke = 2f)
    val ModeForTime = icon("M12 7v5l3 2", "M12 5a8 8 0 1 0 0 16a8 8 0 1 0 0-16z", "M10 2h4", stroke = 2.2f)
    val ModeAmrap = icon("M21 12a9 9 0 1 1-3-6.7", "M21 4v5h-5", stroke = 2.2f)
    // EMOM: clock with a repeat arrow. Tabata: heart-rate trace with even spikes and dips.
    val ModeEmom = icon("M20 12a8 8 0 1 1-2.3-5.6", "M20 4v4.5h-4.5", "M12 8v4l2.5 2", stroke = 2.1f)
    val ModeTabata = icon("M2 13h3l2-6 3 11 2-5h2l2-6 3 11 2-5h1", stroke = 2.1f)
    val ModeMix = icon("M4.5 4h15a1.5 1.5 0 0 1 1.5 1.5v2a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 7.5v-2A1.5 1.5 0 0 1 4.5 4z", "M4.5 15h15a1.5 1.5 0 0 1 1.5 1.5v2a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18.5v-2A1.5 1.5 0 0 1 4.5 15z", "M12 9v6", stroke = 2.2f)
    val Camera = icon("M3 8.5A1.5 1.5 0 0 1 4.5 7H7l1.5-2h7L17 7h2.5A1.5 1.5 0 0 1 21 8.5v9a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 17.5z", "M12 9.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z")
    val Up = icon("M6 15l6-6 6 6")
    val Down = icon("M6 9l6 6 6-6")
    val Trash = icon("M4 7h16", "M10 11v6", "M14 11v6", "M6 7l1 13h10l1-13", "M9 7V4h6v3")
}

// ---------------- Layout helpers ----------------

/** Tap once, or hold to keep repeating (for − / + buttons). */
fun Modifier.holdRepeat(label: String, onClick: () -> Unit): Modifier = composed {
    val latest by rememberUpdatedState(onClick)
    this
        .semantics {
            role = Role.Button
            contentDescription = label
            onClick(label) { latest(); true }
        }
        .pointerInput(Unit) {
            coroutineScope {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    latest()
                    val job = launch {
                        delay(400)
                        while (isActive) {
                            latest()
                            delay(70)
                        }
                    }
                    waitForUpOrCancellation()
                    job.cancel()
                }
            }
        }
}

@Composable
fun Screen(
    modifier: Modifier = Modifier,
    background: Color = C.Bg,
    padding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(background)
            .systemBarsPadding()
            .padding(horizontal = padding, vertical = 16.dp),
        content = content,
    )
}

@Composable
fun T(
    text: String,
    size: TextUnit = 15.sp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = C.Text,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    spacing: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) = Text(
    text, modifier, color = color, fontSize = size, fontWeight = weight, fontFamily = Poppins,
    textAlign = align, letterSpacing = spacing, lineHeight = lineHeight, maxLines = maxLines,
)

@Composable
fun Label(text: String, color: Color = C.Muted, modifier: Modifier = Modifier) =
    T(text.uppercase(), 13.sp, FontWeight.SemiBold, color, modifier, spacing = 1.sp)

fun Modifier.tap(shape: Shape = RoundedCornerShape(16.dp), label: String? = null, onClick: () -> Unit): Modifier =
    this.clip(shape)
        .clickable(role = Role.Button, onClick = onClick)
        .let { m -> if (label != null) m.semantics { contentDescription = label } else m }

@Composable
fun CircleButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    bg: Color = C.Card,
    tint: Color = C.Text,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).tap(CircleShape, label, onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize)) }
}

@Composable
fun TopBar(
    title: String,
    titleColor: Color = C.Text,
    onBack: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircleButton(Icons.Back, "Back", onBack)
        T(title, 26.sp, FontWeight.Bold, titleColor, Modifier.weight(1f), maxLines = 1)
        trailing()
    }
}

@Composable
fun CardBox(
    modifier: Modifier = Modifier,
    radius: Dp = 16.dp,
    color: Color = C.Card,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.clip(RoundedCornerShape(radius)).background(color), content = content)
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))

@Composable
fun PrimaryButton(
    text: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = Icons.Play,
    height: Dp = 60.dp,
    textColor: Color = C.Bg,
) {
    Row(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(18.dp)).background(color)
            .tap(RoundedCornerShape(18.dp), onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = textColor, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        T(text, 19.sp, FontWeight.SemiBold, textColor)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    color: Color = C.Text,
    bg: Color = C.Card,
) {
    Box(
        modifier.height(height).clip(RoundedCornerShape(16.dp)).background(bg)
            .tap(RoundedCornerShape(16.dp), onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, 15.sp, FontWeight.SemiBold, color, maxLines = 1) }
}

@Composable
fun Switch(on: Boolean, onChange: (Boolean) -> Unit, label: String, accent: Color = C.Tabata) {
    Box(
        Modifier.width(48.dp).height(28.dp).clip(RoundedCornerShape(14.dp))
            .background(if (on) accent else Color(0xFF3A3F46))
            .clickable(role = Role.Switch) { onChange(!on) }
            .semantics { contentDescription = label + if (on) ", on" else ", off" },
    ) {
        Box(
            Modifier.offset(x = if (on) 23.dp else 3.dp, y = 3.dp).size(22.dp).clip(CircleShape).background(C.Text),
        )
    }
}

/** Big centred − value + control. */
@Composable
fun BigStepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, what: String, valueSize: TextUnit = 56.sp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        GlyphButton("−", "Less $what", onMinus, 56.dp)
        T(value, valueSize, FontWeight.Normal, modifier = Modifier.widthIn(min = 150.dp), align = TextAlign.Center, maxLines = 1)
        GlyphButton("+", "More $what", onPlus, 56.dp)
    }
}

@Composable
fun GlyphButton(glyph: String, label: String, onClick: () -> Unit, size: Dp = 44.dp, bg: Color = C.Chip) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg).holdRepeat(label, onClick),
        contentAlignment = Alignment.Center,
    ) { T(glyph, if (size > 50.dp) 28.sp else 22.sp, FontWeight.Normal) }
}

@Composable
fun SmallStepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, dot: Color? = null, sub: String? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (dot != null) Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Column(Modifier.weight(1f)) {
            T(label, 16.sp, FontWeight.Medium)
            if (sub != null) T(sub, 12.sp, color = C.Muted)
        }
        GlyphButton("−", "Less $label", onMinus)
        T(value, 22.sp, FontWeight.Medium, modifier = Modifier.width(74.dp), align = TextAlign.Center, maxLines = 1)
        GlyphButton("+", "More $label", onPlus)
    }
}

@Composable
fun ValueRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(label, 15.sp, modifier = Modifier.weight(1f))
        T(value, 15.sp, color = C.Muted)
    }
}

@Composable
fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit, accent: Color = C.Tabata) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Switch) { onChange(!on) }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(label, 15.sp, modifier = Modifier.weight(1f))
        Switch(on, onChange, label, accent)
    }
}

/** The timer ring. [progress] is the coloured fraction, 0..1, drawn clockwise from 12 o'clock. */
@Composable
fun Ring(
    progress: Float,
    color: Color,
    track: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    stroke: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val inset = sw / 2 + 2.dp.toPx()
            val arcSize = Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(sw))
            val p = progress.coerceIn(0f, 1f)
            // Always fills clockwise from 12 o'clock.
            if (p > 0f) drawArc(color, -90f, 360f * p, false, topLeft, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(contentAlignment = Alignment.Center, content = content)
        }
    }
}

@Composable
fun SegmentBar(count: Int, done: Int, color: Color, rest: Color = C.Chip, current: Color = C.Text) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in 0 until count) {
            Box(
                Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (i < done) color else if (i == done) current else rest),
            )
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, color: Color, track: Color = Color(0xFF22262B)) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
    }
}

@Composable
fun ModeTag(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.width(64.dp).clip(RoundedCornerShape(6.dp)).background(color).padding(vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, 10.sp, FontWeight.Bold, C.Bg, spacing = 0.6.sp, maxLines = 1) }
}

@Composable
fun Chip(text: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(if (selected) color else C.Chip)
            .tap(RoundedCornerShape(18.dp), onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { T(text, 14.sp, if (selected) FontWeight.SemiBold else FontWeight.Normal, if (selected) C.Bg else C.Text) }
}
