package app.chalk.timer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    ModeCard(Mode.EMOM, Icons.ModeEmom, "Every minute on the minute"),
    ModeCard(Mode.TABATA, Icons.ModeTabata, "Work and rest intervals"),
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
fun HomeScreen(onMode: (Mode) -> Unit, onSettings: () -> Unit) {
    Screen {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Wordmark() }
            CircleButton(Icons.Settings, "Settings", onSettings)
        }
        // Timer buttons sit in the middle of the space below the logo.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
    }
}
