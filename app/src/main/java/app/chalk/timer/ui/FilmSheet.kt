package app.chalk.timer.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.chalk.timer.video.FilmMode
import app.chalk.timer.video.LocalFilm
import app.chalk.timer.video.VideoSetup

/** The camera icon in a setup screen's title bar: grey when off, orange with a red dot when filming is on. */
@Composable
fun CameraButton(color: Color, onClick: () -> Unit) {
    val on = LocalFilm.current.on != null
    Box {
        CircleButton(Icons.Camera, if (on) "Filming on. Change or turn off" else "Film this workout", onClick, bg = if (on) color else C.Card, tint = if (on) C.Bg else C.Text)
        if (on) Box(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp).size(12.dp).clip(CircleShape).background(C.Bg).padding(2.dp).clip(CircleShape).background(C.Danger))
    }
}

private fun Context.has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

private fun freeGb(): Double = runCatching {
    StatFs(Environment.getExternalStorageDirectory().path).availableBytes / 1e9
}.getOrDefault(0.0)

private fun Context.batteryPct(): Int =
    (getSystemService(Context.BATTERY_SERVICE) as BatteryManager).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

/** Recording options. "Film it" asks for the camera (and microphone) the first time only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilmSheet(color: Color, onClose: () -> Unit) {
    val film = LocalFilm.current
    val ctx = LocalContext.current
    var v by remember { mutableStateOf(film.on ?: film.last()) }
    var note by remember { mutableStateOf<String?>(null) }

    val needs = buildList {
        add(Manifest.permission.CAMERA)
        add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT < 29) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
    fun turnOn() {
        val set = v.copy(audio = ctx.has(Manifest.permission.RECORD_AUDIO))
        film.remember(set); film.on = set; onClose()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ctx.has(Manifest.permission.CAMERA)) turnOn()
        else note = "chalk. needs the camera to film. You can allow it in Android settings › Apps › chalk."
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.Card) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            T("Film this workout", 22.sp, FontWeight.SemiBold)
            ModeOption("For me", "Pause works as normal", v.mode == FilmMode.FOR_ME, color) { v = v.copy(mode = FilmMode.FOR_ME) }
            ModeOption("Competition", "Clock can't be paused, only stopped", v.mode == FilmMode.COMPETITION, color) { v = v.copy(mode = FilmMode.COMPETITION) }

            Column(Modifier.clip(RoundedCornerShape(16.dp)).background(C.Chip)) {
                ChoiceRow("Camera", listOf("Back", "Front"), if (v.front) 1 else 0, color) { v = v.copy(front = it == 1) }
                Divider()
                FieldRow("Athlete", v.athlete) { v = v.copy(athlete = it) }
                Divider()
                FieldRow("Event", v.event) { v = v.copy(event = it) }
                Divider()
                ChoiceRow("Quality", listOf("720p", "1080p"), if (v.hd1080) 1 else 0, color) { v = v.copy(hd1080 = it == 1) }
            }
            T("Name and event are optional and only appear in the video. The date and time are always shown.", 13.sp, color = C.Faint)

            val perTen = if (v.hd1080) 1.4 else 0.7 // measured on a Pixel: ~19 Mbps at 1080p
            val free = freeGb()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Check(if (free > perTen * 3) C.Tabata else C.Danger, "About %.1f GB per 10 min · %.0f GB free".format(perTen, free))
                val b = ctx.batteryPct()
                Check(if (b >= 30) C.Tabata else C.Danger, "Battery $b%")
                Check(color, "Turn on Do Not Disturb: a call would stop the recording")
                Check(C.Faint, "Prop the phone where it can see you, then tap to start")
            }
            note?.let { T(it, 14.sp, color = C.Danger) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)) {
                SecondaryButton(if (film.on != null) "Turn off" else "Don't film", { film.on = null; onClose() }, Modifier.weight(1f), height = 56.dp, bg = C.Chip)
                PrimaryButton("Film it", color, {
                    film.remember(v)
                    // Ask only for what isn't allowed yet. A refused microphone just means a silent video.
                    val missing = needs.filterNot { ctx.has(it) }
                    if (missing.isEmpty()) turnOn() else ask.launch(missing.toTypedArray())
                }, Modifier.weight(1f), icon = null, height = 56.dp)
            }
        }
    }
}

@Composable
private fun ModeOption(title: String, sub: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Chip)
            .border(2.dp, if (selected) color else Color.Transparent, RoundedCornerShape(16.dp))
            .tap(RoundedCornerShape(16.dp), "$title. $sub", onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (selected) color else C.Faint, CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        }
        Column {
            T(title, 17.sp, FontWeight.SemiBold)
            T(sub, 14.sp, color = C.Muted)
        }
    }
}

@Composable
private fun ChoiceRow(label: String, options: List<String>, selected: Int, color: Color, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        T(label, 16.sp, FontWeight.Medium, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, o -> Chip(o, i == selected, color) { onPick(i) } }
        }
    }
}

@Composable
private fun FieldRow(label: String, value: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        T(label, 16.sp, FontWeight.Medium, modifier = Modifier.weight(1f))
        Box(Modifier.weight(1.4f), contentAlignment = Alignment.CenterEnd) {
            if (value.isEmpty()) T("optional", 16.sp, color = C.Faint)
            BasicTextField(
                value, { onChange(it.take(40)) }, singleLine = true,
                textStyle = TextStyle(fontFamily = Poppins, fontSize = 16.sp, color = C.Text, textAlign = TextAlign.End),
                cursorBrush = SolidColor(C.Text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Check(dot: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        T(text, 14.sp, color = C.Muted)
    }
}
