package app.chalk.timer.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chalk.timer.BuildConfigInfo
import app.chalk.timer.data.Settings
import app.chalk.timer.model.Mode
import app.chalk.timer.model.fmt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------- Settings ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(settings: Settings, onChange: (Settings) -> Unit, onBack: () -> Unit) {
    val s = settings
    Screen {
        TopBar("Settings", onBack = onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Label("Sound")
            CardBox(Modifier.fillMaxWidth()) {
                SwitchRow("Beeps", s.beeps, { onChange(s.copy(beeps = it)) })
                Divider()
                SwitchRow("Voice", s.voice, { onChange(s.copy(voice = it)) })
                Divider()
                SwitchRow("Halfway and 1-minute calls", s.calls, { onChange(s.copy(calls = it)) })
                Divider()
                SwitchRow("Vibrate", s.vibrate, { onChange(s.copy(vibrate = it)) })
            }
            Spacer(Modifier.height(8.dp))
            Label("Timer")
            CardBox(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    T("Get-ready countdown", 15.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 5, 10, 15, 30).forEach { n ->
                            Chip(if (n == 0) "Off" else "${n}s", s.prepSec == n, C.Amrap) { onChange(s.copy(prepSec = n)) }
                        }
                    }
                }
                Divider()
                SwitchRow("Keep screen on", s.keepScreenOn, { onChange(s.copy(keepScreenOn = it)) })
                Divider()
                SwitchRow("Rotate with phone", s.rotate, { onChange(s.copy(rotate = it)) })
            }
            T(
                "Rotate with phone works during a workout even if auto-rotate is off.",
                12.sp, color = C.Faint, modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            Label("About")
            CardBox(Modifier.fillMaxWidth()) {
                ValueRow("Version", BuildConfigInfo.versionName)
                Divider()
                UpdateSection()
                Divider()
                val ctx = LocalContext.current
                ValueRow("Source code", "github.com/" + app.chalk.timer.BuildConfig.REPO) {
                    app.chalk.timer.update.Updater.openPage(ctx, "https://github.com/" + app.chalk.timer.BuildConfig.REPO)
                }
                Divider()
                ValueRow("Licence", "MIT")
            }
        }
    }
}
