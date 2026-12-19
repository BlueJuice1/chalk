package app.chalk.timer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextAlign
import app.chalk.timer.model.Mode

private data class ModeCard(val mode: Mode, val icon: ImageVector, val line: String)

private val cards = listOf(
    ModeCard(Mode.FOR_TIME, Icons.ModeForTime, "Count up, as fast as you can"),
    ModeCard(Mode.AMRAP, Icons.ModeAmrap, "As many rounds as possible"),
    ModeCard(Mode.EMOM, Icons.ModeEmom, "Every minute, alternating, Death by"),
    ModeCard(Mode.TABATA, Icons.ModeTabata, "Tabata or your own intervals"),
    ModeCard(Mode.MIX, Icons.ModeMix, "Chain timers together"),
)

@Composable
fun Wordmark(size: Int = 34) {
    Text(
        buildAnnotatedString {
            append("chalk")
            withStyle(SpanStyle(color = C.Amrap)) { append(".") }
        },
        fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = size.sp, color = C.Text,
        letterSpacing = (-size / 40f).sp,
    )
}

@Composable
fun HomeScreen(onMode: (Mode) -> Unit, onStopwatch: () -> Unit, onSettings: () -> Unit) {
    Screen {
        Box(Modifier.fillMaxSize()) {
            // The timer buttons sit on the screen's midline; the logo floats just above them.
            Layout(
                content = {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Wordmark(84) }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModeList(onMode)
                        ToolRow(onStopwatch) { onMode(Mode.COUNTDOWN) }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) { measurables, c ->
                val loose = c.copy(minHeight = 0)
                val logo = measurables[0].measure(loose)
                val list = measurables[1].measure(loose)
                val gap = 18.dp.roundToPx()
                val topRoom = 56.dp.roundToPx() // keep clear of the settings button
                var listTop = (c.maxHeight - list.height) / 2
                listTop = maxOf(listTop, topRoom + logo.height + gap)
                layout(c.maxWidth, c.maxHeight) {
                    logo.place(0, listTop - gap - logo.height)
                    list.place(0, listTop)
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) { CircleButton(Icons.Settings, "Settings", onSettings) }
        }
    }
}

@Composable
private fun ModeList(onMode: (Mode) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cards.forEach { c ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Card)
                    .tap(RoundedCornerShape(18.dp)) { onMode(c.mode) }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(c.mode.color()),
                    contentAlignment = Alignment.Center,
                ) { Icon(c.icon, null, tint = C.Bg, modifier = Modifier.size(24.dp)) }
                Column(Modifier.weight(1f)) {
                    T(c.mode.title, 19.sp, FontWeight.SemiBold)
                    T(c.line, 13.sp, color = C.Muted)
                }
                Icon(Icons.Chevron, null, tint = C.Faint, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Two quick tools under the timers: Stopwatch (no setup) and Countdown. */
@Composable
private fun ToolRow(onStopwatch: () -> Unit, onCountdown: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ToolButton("Stopwatch", Icons.Stopwatch, Modifier.weight(1f), onStopwatch)
        ToolButton("Countdown", Icons.Hourglass, Modifier.weight(1f), onCountdown)
    }
}

@Composable
private fun ToolButton(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(18.dp)).background(C.Card)
            .tap(RoundedCornerShape(18.dp), label, onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = C.Mix, modifier = Modifier.size(22.dp))
        T(label, 16.sp, FontWeight.SemiBold, maxLines = 1)
    }
}
