package app.chalk.timer.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.chalk.timer.R
import app.chalk.timer.model.Mode

object C {
    val Bg = Color(0xFF0F1113)
    val Card = Color(0xFF1A1D21)
    val Chip = Color(0xFF2A2E34)
    val Line = Color(0xFF262A2F)
    val Track = Color(0xFF1F2327)
    val Text = Color(0xFFF2F2EE)
    val Muted = Color(0xFFA3A7AE)
    val Faint = Color(0xFF8B9097)
    val Danger = Color(0xFFFF8A80)

    val ForTime = Color(0xFF4C9AFF)
    val Amrap = Color(0xFFFF9F43)
    val Emom = Color(0xFFC39BFF)
    val Tabata = Color(0xFF3DDC97)
    val Mix = Color(0xFFE4E6E9)
    val Rest = Color(0xFF8B9097)

    val TabataBg = Color(0xFF0C2218)
    val TabataChip = Color(0xFF163828)
    val TabataTrack = Color(0xFF24493A)
    val TabataText = Color(0xFFCFE9DC)
    val RestBg = Color(0xFF15171A)
}

fun Mode.color(): Color = when (this) {
    Mode.FOR_TIME -> C.ForTime
    Mode.AMRAP -> C.Amrap
    Mode.EMOM -> C.Emom
    Mode.TABATA -> C.Tabata
    Mode.MIX -> C.Mix
    Mode.REST -> C.Rest
    Mode.STOPWATCH, Mode.COUNTDOWN -> C.Mix
}

val Poppins = FontFamily(
    Font(R.font.poppins_light, FontWeight.Light),
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_semibold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
)

@Composable
fun ChalkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = C.Bg,
            surface = C.Card,
            primary = C.Amrap,
            onPrimary = C.Bg,
            onBackground = C.Text,
            onSurface = C.Text,
        ),
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontFamily = Poppins, color = C.Text),
            content = content,
        )
    }
}
