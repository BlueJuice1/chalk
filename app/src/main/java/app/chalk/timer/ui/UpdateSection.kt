package app.chalk.timer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.chalk.timer.BuildConfigInfo
import app.chalk.timer.update.Release
import app.chalk.timer.update.UpdateCheck
import app.chalk.timer.update.Updater
import kotlinx.coroutines.launch
import java.io.File

private sealed interface UpState {
    data object Idle : UpState
    data object Checking : UpState
    data object UpToDate : UpState
    data class Failed(val why: String) : UpState
    data class Available(val r: Release) : UpState
    data class Downloading(val r: Release) : UpState
    data class Ready(val r: Release, val apk: File) : UpState
}

/** "Check for updates" row. Nothing goes online until it's tapped. */
@Composable
fun UpdateSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpState>(UpState.Idle) }
    var progress by remember { mutableFloatStateOf(0f) }
    var canInstall by remember { mutableStateOf(Updater.canInstall(ctx)) }

    // Re-check the "install unknown apps" switch when coming back from Android settings.
    val lifecycle = LocalLifecycleOwner.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { canInstall = Updater.canInstall(ctx) }
    }

    fun check() {
        state = UpState.Checking
        scope.launch {
            state = when (val r = Updater.check(BuildConfigInfo.versionName)) {
                UpdateCheck.UpToDate -> UpState.UpToDate
                is UpdateCheck.Available -> UpState.Available(r.release)
                is UpdateCheck.Failed -> UpState.Failed(r.reason)
            }
        }
    }

    fun download(r: Release) {
        state = UpState.Downloading(r)
        progress = 0f
        scope.launch {
            state = try {
                UpState.Ready(r, Updater.download(ctx, r) { progress = it })
            } catch (e: Exception) {
                UpState.Failed(e.message ?: "Download failed")
            }
        }
    }

    val status = when (val s = state) {
        UpState.Idle -> ""
        UpState.Checking -> "Checking…"
        UpState.UpToDate -> "Up to date"
        is UpState.Failed -> s.why
        is UpState.Available -> "${s.r.version} available"
        is UpState.Downloading -> "Downloading ${(progress * 100).toInt()}%"
        is UpState.Ready -> "${s.r.version} downloaded"
    }
    ValueRow("Check for updates", status) {
        if (state !is UpState.Checking && state !is UpState.Downloading) check()
    }

    when (val s = state) {
        is UpState.Available -> UpdateCard(s.r) {
            SecondaryButton("Release page", { Updater.openPage(ctx, s.r.pageUrl) }, Modifier.weight(1f), height = 44.dp, bg = C.Chip)
            SecondaryButton("Download", { download(s.r) }, Modifier.weight(1f), height = 44.dp, color = C.Bg, bg = C.Amrap)
        }
        is UpState.Ready -> UpdateCard(s.r) {
            if (canInstall) {
                SecondaryButton("Install ${s.r.version}", { Updater.install(ctx, s.apk) }, Modifier.weight(1f), height = 44.dp, color = C.Bg, bg = C.Amrap)
            } else {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    T(
                        "Android needs you to allow chalk. to install updates. If your phone has Advanced Protection on, this is blocked: install from your computer instead.",
                        13.sp, color = C.Muted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Allow", { Updater.openInstallPermission(ctx) }, Modifier.weight(1f), height = 44.dp, bg = C.Chip)
                        SecondaryButton("Release page", { Updater.openPage(ctx, s.r.pageUrl) }, Modifier.weight(1f), height = 44.dp, bg = C.Chip)
                    }
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun UpdateCard(r: Release, buttons: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        T("What's new in ${r.version}", 15.sp, FontWeight.SemiBold)
        if (r.notes.isNotBlank()) {
            T(r.notes.lines().take(12).joinToString("\n"), 13.sp, color = C.Muted, modifier = Modifier.heightIn(max = 220.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top, content = buttons)
    }
}
