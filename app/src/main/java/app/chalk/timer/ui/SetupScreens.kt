package app.chalk.timer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chalk.timer.data.Store
import app.chalk.timer.model.AmrapBlock
import app.chalk.timer.model.Block
import app.chalk.timer.model.EmomBlock
import app.chalk.timer.model.ForTimeBlock
import app.chalk.timer.model.Mode
import app.chalk.timer.model.RestBlock
import app.chalk.timer.model.TabataBlock
import app.chalk.timer.model.Workout
import app.chalk.timer.model.describe
import app.chalk.timer.model.fmt
import app.chalk.timer.model.totalSec

private fun Int.stepped(delta: Int, min: Int, max: Int) = (this + delta).coerceIn(min, max)

/** Shared frame: title bar, scrolling body, Start button pinned to the bottom. */
@Composable
private fun SetupFrame(
    mode: Mode,
    onBack: () -> Unit,
    onStart: () -> Unit,
    startEnabled: Boolean = true,
    body: @Composable ColumnScope.() -> Unit,
) {
    Screen {
        TopBar(mode.title, mode.color(), onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = body,
        )
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Start", if (startEnabled) mode.color() else C.Chip, { if (startEnabled) onStart() })
    }
}

/** Seconds step for every time setting (minutes step by 1). Hold a button to repeat. */
private const val SEC_STEP = 5

private fun Int.addTime(delta: Int, min: Int, max: Int) = (this + delta).coerceIn(min, max)

/** Big time setting (T1): the time, then separate minute and second − / + buttons. */
@Composable
private fun TimeCard(
    label: String, sec: Int, min: Int, max: Int, onChange: (Int) -> Unit,
    sub: String? = null, zeroText: String? = null,
) {
    CardBox(Modifier.fillMaxWidth(), radius = 20.dp) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Label(label)
            T(if (sec == 0 && zeroText != null) zeroText else fmt(sec), 64.sp, FontWeight.Normal, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                TimeButtons("Min", label, 60, sec, min, max, onChange, 52.dp)
                TimeButtons("Sec", label, SEC_STEP, sec, min, max, onChange, 52.dp)
            }
            if (sub != null) T(sub, 14.sp, color = C.Muted)
        }
    }
}

@Composable
private fun TimeButtons(unit: String, label: String, step: Int, sec: Int, min: Int, max: Int, onChange: (Int) -> Unit, size: androidx.compose.ui.unit.Dp) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T(unit.uppercase(), 11.sp, FontWeight.SemiBold, C.Faint, spacing = 1.5.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphButton("−", "Less $label, $unit", { onChange(sec.addTime(-step, min, max)) }, size)
            GlyphButton("+", "More $label, $unit", { onChange(sec.addTime(step, min, max)) }, size)
        }
    }
}

/** Compact time row for lists (Tabata, Mix blocks): label and time, then min / sec buttons beneath. */
@Composable
private fun SmallTimeStepper(
    label: String, sec: Int, min: Int, max: Int, onChange: (Int) -> Unit,
    dot: Color? = null, zeroText: String? = null,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (dot != null) Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(dot))
            T(label, 16.sp, FontWeight.Medium, modifier = Modifier.weight(1f))
            T(if (sec == 0 && zeroText != null) zeroText else fmt(sec), 22.sp, FontWeight.Medium, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TimeButtons("Min", label, 60, sec, min, max, onChange, 40.dp)
            Spacer(Modifier.width(20.dp))
            TimeButtons("Sec", label, SEC_STEP, sec, min, max, onChange, 40.dp)
        }
    }
}

@Composable
private fun TotalLine(text: String) =
    T(text, 14.sp, color = C.Muted, modifier = Modifier.padding(horizontal = 4.dp))

// ---------------- For Time ----------------

@Composable
fun SetupForTime(store: Store, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var b by remember { mutableStateOf(store.loadForTime()) }
    SetupFrame(Mode.FOR_TIME, onBack, {
        store.saveBlock(b); onStart(Workout(listOf(b), false))
    }) {
        val cap = b.capSec ?: 0
        TimeCard(
            "Time cap", cap, 0, 180 * 60, { b = b.copy(capSec = it.takeIf { s -> s > 0 }) },
            sub = if (cap == 0) "Clock runs until you tap Finish" else "Clock stops at the cap",
            zeroText = "None",
        )
    }
}

// ---------------- AMRAP ----------------

@Composable
fun SetupAmrap(store: Store, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var b by remember { mutableStateOf(store.loadAmrap()) }
    SetupFrame(Mode.AMRAP, onBack, {
        store.saveBlock(b); onStart(Workout(listOf(b), false))
    }) {
        TimeCard(
            "Time", b.capSec, SEC_STEP, 180 * 60, { b = b.copy(capSec = it) },
            sub = "Tap +1 round as you finish each one",
        )
    }
}

// ---------------- EMOM ----------------

@Composable
fun SetupEmom(store: Store, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var b by remember { mutableStateOf(store.loadEmom()) }
    SetupFrame(Mode.EMOM, onBack, {
        store.saveBlock(b); onStart(Workout(listOf(b), false))
    }) {
        TimeCard("Every", b.everySec, SEC_STEP, 10 * 60, { b = b.copy(everySec = it) })
        CardBox(Modifier.fillMaxWidth()) {
            SmallStepper(
                "Rounds", "${b.rounds}",
                { b = b.copy(rounds = b.rounds.stepped(-1, 1, 99)) },
                { b = b.copy(rounds = b.rounds.stepped(1, 1, 99)) },
            )
        }
        TotalLine("Total ${fmt(b.everySec * b.rounds)}")
    }
}

// ---------------- Tabata ----------------

@Composable
fun SetupTabata(store: Store, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var b by remember { mutableStateOf(store.loadTabata()) }
    SetupFrame(Mode.TABATA, onBack, {
        store.saveBlock(b); onStart(Workout(listOf(b), false))
    }) {
        CardBox(Modifier.fillMaxWidth(), radius = 20.dp) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label("Total")
                T(fmt(b.totalSec() ?: 0), 58.sp)
            }
        }
        TabataFields(b) { b = it }
    }
}

@Composable
private fun TabataFields(b: TabataBlock, set: (TabataBlock) -> Unit) {
    CardBox(Modifier.fillMaxWidth()) {
        SmallTimeStepper("Work", b.workSec, SEC_STEP, 600, { set(b.copy(workSec = it)) }, dot = C.Tabata)
        Divider()
        SmallTimeStepper("Rest", b.restSec, 0, 600, { set(b.copy(restSec = it)) }, dot = C.Rest)
        Divider()
        SmallStepper("Rounds", "${b.rounds}", { set(b.copy(rounds = b.rounds.stepped(-1, 1, 99))) }, { set(b.copy(rounds = b.rounds.stepped(1, 1, 99))) })
        Divider()
        SmallStepper("Sets", "${b.sets}", { set(b.copy(sets = b.sets.stepped(-1, 1, 20))) }, { set(b.copy(sets = b.sets.stepped(1, 1, 20))) })
        if (b.sets > 1) {
            Divider()
            SmallTimeStepper("Rest between sets", b.setRestSec, 0, 600, { set(b.copy(setRestSec = it)) })
        }
    }
}

// ---------------- Mix ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MixBuilder(store: Store, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    val blocks = remember { mutableStateListOf<Block>() }
    var open by remember { mutableStateOf<Int?>(null) }
    val total = Workout(blocks.toList().ifEmpty { listOf(RestBlock(0)) }, true).totalSec

    SetupFrame(Mode.MIX, onBack, {
        onStart(Workout(blocks.toList(), true))
    }, startEnabled = blocks.any { it !is RestBlock }) {
        TotalLine(
            "${blocks.size} block" + (if (blocks.size == 1) "" else "s") + " · " +
                (total?.let { "Total ${fmt(it)}" } ?: "open-ended"),
        )
        blocks.forEachIndexed { i, b ->
            CardBox(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().tap(RoundedCornerShape(16.dp)) { open = if (open == i) null else i }
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ModeTag(b.mode.tag, b.mode.color())
                    Column(Modifier.weight(1f)) {
                        T(if (b is RestBlock) fmt(b.sec) else b.describe(), 15.sp, FontWeight.Medium, maxLines = 1)
                    }
                    SmallIcon(Icons.Up, "Move up", enabled = i > 0) { blocks.add(i - 1, blocks.removeAt(i)); open = null }
                    SmallIcon(Icons.Down, "Move down", enabled = i < blocks.lastIndex) { blocks.add(i + 1, blocks.removeAt(i)); open = null }
                    SmallIcon(Icons.Trash, "Remove", tint = C.Danger) { blocks.removeAt(i); open = null }
                }
                if (open == i) {
                    Divider()
                    BlockEditor(b) { blocks[i] = it }
                }
            }
        }
        Label("Add a block", modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                ForTimeBlock(5 * 60, 1), AmrapBlock(10 * 60), EmomBlock(60, 10),
                TabataBlock(20, 10, 8, 1, 60), RestBlock(120),
            ).forEach { nb ->
                Chip("+ " + nb.mode.title, false, nb.mode.color()) {
                    blocks.add(nb); open = blocks.lastIndex
                }
            }
        }
    }
}

@Composable
private fun SmallIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    tint: Color = C.Muted,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).let { if (enabled) it.tap(RoundedCornerShape(20.dp), label, onClick) else it },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) tint else C.Chip, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun BlockEditor(b: Block, set: (Block) -> Unit) {
    when (b) {
        is ForTimeBlock -> {
            val cap = b.capSec ?: 0
            SmallTimeStepper("Time cap", cap, 0, 180 * 60, { set(b.copy(capSec = it.takeIf { s -> s > 0 })) }, zeroText = "None")
        }
        is AmrapBlock -> SmallTimeStepper("Time", b.capSec, SEC_STEP, 180 * 60, { set(b.copy(capSec = it)) })
        is EmomBlock -> {
            SmallTimeStepper("Every", b.everySec, SEC_STEP, 600, { set(b.copy(everySec = it)) })
            Divider()
            SmallStepper("Rounds", "${b.rounds}", { set(b.copy(rounds = b.rounds.stepped(-1, 1, 99))) }, { set(b.copy(rounds = b.rounds.stepped(1, 1, 99))) })
        }
        is TabataBlock -> Box(Modifier.background(C.Card)) { Column { TabataFieldsInline(b) { set(it) } } }
        is RestBlock -> SmallTimeStepper("Rest", b.sec, SEC_STEP, 30 * 60, { set(b.copy(sec = it)) })
    }
}

@Composable
private fun TabataFieldsInline(b: TabataBlock, set: (TabataBlock) -> Unit) {
    SmallTimeStepper("Work", b.workSec, SEC_STEP, 600, { set(b.copy(workSec = it)) }, dot = C.Tabata)
    Divider()
    SmallTimeStepper("Rest", b.restSec, 0, 600, { set(b.copy(restSec = it)) }, dot = C.Rest)
    Divider()
    SmallStepper("Rounds", "${b.rounds}", { set(b.copy(rounds = b.rounds.stepped(-1, 1, 99))) }, { set(b.copy(rounds = b.rounds.stepped(1, 1, 99))) })
}
