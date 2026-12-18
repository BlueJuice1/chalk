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
import app.chalk.timer.data.LogEntry
import app.chalk.timer.data.Settings
import app.chalk.timer.data.Store
import app.chalk.timer.model.Mode
import app.chalk.timer.model.fmt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------- Log ----------------

@Composable
fun LogScreen(store: Store, onBack: () -> Unit) {
    var entries by remember { mutableStateOf(store.loadLog()) }
    var confirm by remember { mutableStateOf<LogEntry?>(null) }
    val ctx = LocalContext.current

    val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
    val thisWeek = entries.count { it.timestamp >= weekAgo }
    val totalTime = entries.sumOf { it.durationSec }

    Screen {
        TopBar("Workout log", onBack = onBack) {
            if (entries.isNotEmpty()) {
                SecondaryButton("Export", {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_SUBJECT, "chalk. workout log")
                        putExtra(Intent.EXTRA_TEXT, toCsv(entries))
                    }
                    ctx.startActivity(Intent.createChooser(send, "Export log"))
                }, height = 40.dp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("This week", "$thisWeek", Modifier.weight(1f))
            Stat("All time", "${entries.size}", Modifier.weight(1f))
            Stat("Time", fmt(totalTime).let { if (totalTime >= 3600) it.substringBeforeLast(':') + "h" else it }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(18.dp))
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                T("Finished workouts you save show up here.", 15.sp, color = C.Muted, align = TextAlign.Center)
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(entries, key = { it.timestamp }) { e ->
                    val mode = runCatching { Mode.valueOf(e.mode) }.getOrDefault(Mode.MIX)
                    CardBox(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ModeTag(mode.tag, mode.color())
                                    T(dateLabel(e.timestamp), 13.sp, color = C.Muted)
                                }
                                T(e.result, 16.sp, FontWeight.Medium, maxLines = 2)
                                T(e.title, 13.sp, color = C.Faint, maxLines = 1)
                            }
                            val asking = confirm == e
                            Box(
                                Modifier.clip(RoundedCornerShape(20.dp)).tap(RoundedCornerShape(20.dp), if (asking) "Confirm delete" else "Delete") {
                                    if (asking) {
                                        store.deleteLog(e); entries = store.loadLog(); confirm = null
                                    } else confirm = e
                                }.padding(10.dp),
                            ) {
                                if (asking) T("Delete?", 13.sp, FontWeight.SemiBold, C.Danger)
                                else Icon(Icons.Trash, null, tint = C.Faint, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    CardBox(modifier) {
        Column(Modifier.padding(14.dp)) {
            T(value, 24.sp, FontWeight.SemiBold)
            T(label, 12.sp, color = C.Muted)
        }
    }
}

private fun dateLabel(ts: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = ts }
    val today = Calendar.getInstance()
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
    return when {
        c.get(Calendar.YEAR) == today.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today $time"
        else -> SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date(ts)) + " $time"
    }
}

private fun toCsv(entries: List<LogEntry>): String {
    val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT)
    fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    return "date,mode,workout,result,duration_sec\n" + entries.joinToString("\n") {
        listOf(q(f.format(Date(it.timestamp))), q(it.mode), q(it.title), q(it.result), it.durationSec.toString()).joinToString(",")
    }
}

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
