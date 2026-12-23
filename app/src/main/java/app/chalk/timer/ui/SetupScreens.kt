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
import androidx.compose.foundation.layout.heightIn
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
import app.chalk.timer.model.AltEmomBlock
import app.chalk.timer.model.AmrapBlock
import app.chalk.timer.model.Block
import app.chalk.timer.model.CountdownBlock
import app.chalk.timer.model.DeathByBlock
import app.chalk.timer.model.Interval
import app.chalk.timer.model.IntervalsBlock
import app.chalk.timer.model.EmomBlock
import app.chalk.timer.model.ForTimeBlock
import app.chalk.timer.model.Mode
import app.chalk.timer.model.RestBlock
import app.chalk.timer.model.TabataBlock
import app.chalk.timer.model.Workout
import app.chalk.timer.model.describe
import app.chalk.timer.model.fmt
import app.chalk.timer.model.fmtMin
import app.chalk.timer.model.totalSec
import app.chalk.timer.video.LocalFilm

private fun Int.stepped(delta: Int, min: Int, max: Int) = (this + delta).coerceIn(min, max)

/** The last multi-part workout for this timer, and how to load it back. Null when there's nothing to offer. */
class LastWorkout(val workout: Workout, val load: () -> Unit)
val LocalLastWorkout = androidx.compose.runtime.compositionLocalOf<LastWorkout?> { null }

/** Shared frame: title bar, scrolling body, Ready button pinned to the bottom (it opens the timer; you start it there). */
@Composable
private fun SetupFrame(
    mode: Mode,
    onBack: () -> Unit,
    onStart: () -> Unit,
    startEnabled: Boolean = true,
    title: String = mode.title,
    offerLast: Boolean = false, // show "Last workout" (off once you're building one, so it can't replace your edits)
    body: @Composable ColumnScope.() -> Unit,
) {
    val film = LocalFilm.current.on
    var sheet by remember { mutableStateOf(false) }
    Screen {
        TopBar(title, mode.color(), onBack) { CameraButton(mode.color()) { sheet = true } }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = body,
        )
        Spacer(Modifier.height(12.dp))
        LocalLastWorkout.current?.takeIf { offerLast }?.let { last ->
            CardBox(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Row(
                    Modifier.fillMaxWidth().tap(RoundedCornerShape(16.dp), "Load last workout, ${last.workout.header}", last.load)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        T("Last workout", 12.sp, color = C.Faint)
                        T(last.workout.header, 15.sp, FontWeight.Medium, maxLines = 1)
                    }
                    T("Load", 15.sp, FontWeight.SemiBold, mode.color())
                }
            }
        }
        if (film != null) {
            T(
                "● Filming on · " + (if (film.front) "front" else "back") + " camera",
                14.sp, color = C.Muted, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                align = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1,
            )
        }
        PrimaryButton(if (film != null) "Ready to film" else "Ready", if (startEnabled) mode.color() else C.Chip, { if (startEnabled) onStart() }, icon = null)
    }
    if (sheet) FilmSheet(mode.color()) { sheet = false }
}

/** Seconds step for every time setting (minutes step by 1). Hold a button to repeat. */
private const val SEC_STEP = 5

/** Longest EMOM round: 99 minutes. */
private const val MAX_EVERY = 99 * 60

private fun Int.addTime(delta: Int, min: Int, max: Int) = (this + delta).coerceIn(min, max)

/** Big time setting (T1): the time, then separate minute and second − / + buttons. */
@Composable
private fun TimeCard(
    label: String, sec: Int, min: Int, max: Int, onChange: (Int) -> Unit,
    sub: String? = null, zeroText: String? = null, format: (Int) -> String = ::fmt,
) {
    CardBox(Modifier.fillMaxWidth(), radius = 20.dp) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Label(label)
            T(if (sec == 0 && zeroText != null) zeroText else format(sec), 64.sp, FontWeight.Normal, maxLines = 1)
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
    dot: Color? = null, zeroText: String? = null, format: (Int) -> String = ::fmt,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (dot != null) Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(dot))
            T(label, 16.sp, FontWeight.Medium, modifier = Modifier.weight(1f))
            T(if (sec == 0 && zeroText != null) zeroText else format(sec), 22.sp, FontWeight.Medium, maxLines = 1)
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

// ---------------- Repeats ("+ Add another AMRAP") ----------------

/** What a timer shows in the numbered list once there are two or more. */
private fun itemText(b: Block): Pair<String, String> = when (b) {
    is ForTimeBlock -> (b.capSec?.let { fmt(it) } ?: "No cap") to (if (b.capSec != null) "cap" else "")
    is AmrapBlock -> fmt(b.capSec) to ""
    is EmomBlock -> fmtMin(b.everySec) to "× ${b.rounds} rounds"
    is AltEmomBlock -> fmtMin(b.everySec) to "× ${b.rounds} · " + b.names.indices.joinToString("/") { ('A' + it).toString() }
    is DeathByBlock -> fmtMin(b.everySec) to (b.movement.trim().ifEmpty { "Death by" } + " · ${b.startReps} +${b.stepReps}")
    else -> b.describe() to ""
}

/**
 * Setup for For Time, AMRAP and EMOM. One timer shows the normal [single] editor. "+ Add another"
 * turns it into a numbered list with a rest between each; removing back down to one shows the
 * normal editor again. Only the first timer is remembered for next time, so extras never pile up.
 */
@Composable
private fun RepeatSetup(
    store: Store,
    mode: Mode,
    first: Block,
    initial: Workout?,
    restDefault: Int,
    onBack: () -> Unit,
    onStart: (Workout) -> Unit,
    header: (@Composable ColumnScope.() -> Unit)? = null,
    single: @Composable ColumnScope.(Block, (Block) -> Unit) -> Unit,
) {
    // Coming back from the timer (Ready, then back): pick up exactly what was set, extras included.
    val items = remember { mutableStateListOf<Block>() }
    val rests = remember { mutableStateListOf<Int>() } // rests[i] comes after items[i]
    remember {
        val from = initial?.takeIf { w -> !w.isMix && w.mode == mode && w.workBlocks.all { it::class == first::class } }
        if (from == null) items.add(first) else {
            var pending = 0
            for (b in from.blocks) {
                if (b is RestBlock) pending = b.sec
                else { if (items.isNotEmpty()) rests.add(pending); pending = 0; items.add(b) }
            }
        }
        true
    }
    var open by remember { mutableStateOf<String?>(null) } // "i3" = timer 3 open, "r1" = rest 1 open
    val color = mode.color()

    fun workout() = Workout(
        buildList {
            items.forEachIndexed { i, b ->
                add(b)
                rests.getOrNull(i)?.let { r -> if (r > 0) add(RestBlock(r)) }
            }
        },
        false,
    )
    fun remove(i: Int) {
        items.removeAt(i)
        if (rests.isNotEmpty()) rests.removeAt(if (i == 0) 0 else i - 1)
        open = null
    }

    SetupFrame(
        mode, onBack, { store.saveBlock(items.first()); onStart(workout()) },
        title = if (items.size > 1) "${items.size} × ${mode.title}" else mode.title,
        offerLast = items.size == 1,
    ) {
        if (items.size == 1) {
            header?.invoke(this)
            single(items[0]) { items[0] = it }
        } else {
            CardBox(Modifier.fillMaxWidth()) {
                items.forEachIndexed { i, b ->
                    if (i > 0) {
                        Divider()
                        val key = "r${i - 1}"
                        val r = rests[i - 1]
                        Row(
                            Modifier.fillMaxWidth().tap(RoundedCornerShape(0.dp), "Rest ${fmt(r)}, tap to change") { open = if (open == key) null else key }
                                .padding(start = 52.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(C.Rest))
                            T("Rest", 14.sp, color = C.Muted)
                            T(if (r == 0) "None" else fmt(r), 14.sp, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            T(if (open == key) "Done" else "Change", 13.sp, color = C.Faint)
                        }
                        if (open == key) SmallTimeStepper("Rest", r, 0, 30 * 60, { rests[i - 1] = it }, dot = C.Rest, zeroText = "None")
                        Divider()
                    }
                    val key = "i$i"
                    val (main, sub) = itemText(b)
                    Row(
                        Modifier.fillMaxWidth().tap(RoundedCornerShape(0.dp), "${mode.title} ${i + 1}, tap to change") { open = if (open == key) null else key }
                            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(color), contentAlignment = Alignment.Center) {
                            T("${i + 1}", 14.sp, FontWeight.Bold, C.Bg)
                        }
                        T(main, 24.sp, FontWeight.Medium, maxLines = 1)
                        T(sub, 14.sp, color = C.Muted, modifier = Modifier.weight(1f), maxLines = 1)
                        SmallIcon(Icons.Close, "Remove ${mode.title} ${i + 1}") { remove(i) }
                    }
                    if (open == key) {
                        Divider()
                        BlockEditor(b) { items[i] = it }
                    }
                }
            }
            workout().totalSec?.let { TotalLine("Total ${fmt(it)}") }
        }
        Row(
            Modifier.fillMaxWidth().tap(RoundedCornerShape(16.dp), "Add another ${mode.title}") {
                items.add(items.last()); rests.add(rests.lastOrNull() ?: restDefault); open = null
            }.padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(26.dp).clip(RoundedCornerShape(13.dp)).background(C.Chip),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Plus, null, tint = C.Text, modifier = Modifier.size(16.dp)) }
            Spacer(Modifier.width(10.dp))
            T("Add another ${mode.title}", 16.sp, FontWeight.Medium, C.Muted)
        }
    }
}

// ---------------- For Time ----------------

@Composable
fun SetupForTime(store: Store, initial: Workout?, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    RepeatSetup(store, Mode.FOR_TIME, store.loadForTime(), initial, 120, onBack, onStart) { blk, set ->
        val b = blk as ForTimeBlock
        val cap = b.capSec ?: 0
        TimeCard(
            "Time cap", cap, 0, 180 * 60, { set(b.copy(capSec = it.takeIf { s -> s > 0 })) },
            sub = if (cap == 0) "Clock runs until you tap Finish" else "Clock stops at the cap",
            zeroText = "None",
        )
    }
}

// ---------------- AMRAP ----------------

@Composable
fun SetupAmrap(store: Store, initial: Workout?, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    RepeatSetup(store, Mode.AMRAP, store.loadAmrap(), initial, 120, onBack, onStart) { blk, set ->
        val b = blk as AmrapBlock
        TimeCard(
            "Time", b.capSec, SEC_STEP, 180 * 60, { set(b.copy(capSec = it)) },
            sub = "Tap +1 round as you finish each one",
        )
    }
}

// ---------------- EMOM ----------------

private val emomTabs = listOf("standard" to "Standard", "alt" to "Alternating", "deathby" to "Death by")

@Composable
fun SetupEmom(store: Store, initial: Workout?, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var tab by remember {
        mutableStateOf(
            when (initial?.takeIf { !it.isMix }?.blocks?.firstOrNull()) {
                is AltEmomBlock -> "alt"
                is DeathByBlock -> "deathby"
                is EmomBlock -> "standard"
                else -> store.loadTab("emom", "standard")
            },
        )
    }
    val tabs: @Composable ColumnScope.() -> Unit = {
        Tabs(emomTabs, tab, C.Emom) { tab = it; store.saveTab("emom", it) }
    }
    when (tab) {
        "alt" -> SetupAltEmom(store, initial, tabs, onBack, onStart)
        "deathby" -> SetupDeathBy(store, initial, tabs, onBack, onStart)
        else -> SetupStandardEmom(store, initial, tabs, onBack, onStart)
    }
}

@Composable
private fun SetupStandardEmom(store: Store, initial: Workout?, tabs: @Composable ColumnScope.() -> Unit, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    RepeatSetup(store, Mode.EMOM, store.loadEmom(), initial, 60, onBack, onStart, header = tabs) { blk, set ->
        val b = blk as EmomBlock
        TimeCard("Every", b.everySec, SEC_STEP, MAX_EVERY, { set(b.copy(everySec = it)) }, format = ::fmtMin)
        CardBox(Modifier.fillMaxWidth()) {
            SmallStepper(
                "Rounds", "${b.rounds}",
                { set(b.copy(rounds = b.rounds.stepped(-1, 1, 99))) },
                { set(b.copy(rounds = b.rounds.stepped(1, 1, 99))) },
            )
        }
        TotalLine("Total ${fmt(b.everySec * b.rounds)}")
    }
}

// ---------------- Tabata ----------------

private val tabataTabs = listOf("tabata" to "Tabata", "custom" to "Custom")

@Composable
fun SetupTabata(store: Store, initial: Workout?, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var tab by remember {
        mutableStateOf(
            when (initial?.takeIf { !it.isMix }?.blocks?.firstOrNull()) {
                is IntervalsBlock -> "custom"
                is TabataBlock -> "tabata"
                else -> store.loadTab("tabata", "tabata")
            },
        )
    }
    val tabs: @Composable ColumnScope.() -> Unit = {
        Tabs(tabataTabs, tab, C.Tabata) { tab = it; store.saveTab("tabata", it) }
    }
    if (tab == "custom") SetupIntervals(store, initial, tabs, onBack, onStart)
    else SetupClassicTabata(store, tabs, onBack, onStart)
}

@Composable
private fun SetupClassicTabata(store: Store, tabs: @Composable ColumnScope.() -> Unit, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var b by remember { mutableStateOf(store.loadTabata()) }
    SetupFrame(Mode.TABATA, onBack, {
        store.saveBlock(b); onStart(Workout(listOf(b), false))
    }) {
        tabs()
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
fun MixBuilder(store: Store, initial: Workout?, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    // Starts empty, but coming back from the timer keeps the mix you just built.
    val blocks = remember { mutableStateListOf<Block>().also { l -> initial?.takeIf { it.isMix }?.let { l.addAll(it.blocks) } } }
    var open by remember { mutableStateOf<Int?>(null) }
    val total = Workout(blocks.toList().ifEmpty { listOf(RestBlock(0)) }, true).totalSec

    SetupFrame(Mode.MIX, onBack, {
        onStart(Workout(blocks.toList(), true))
    }, startEnabled = blocks.any { it !is RestBlock }, offerLast = blocks.isEmpty()) {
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
                "For Time" to ForTimeBlock(5 * 60, 1), "AMRAP" to AmrapBlock(10 * 60), "EMOM" to EmomBlock(60, 10),
                "Alternating" to AltEmomBlock(60, 12, listOf("", "", "")),
                "Death by" to DeathByBlock(60, 1, 1, ""),
                "Tabata" to TabataBlock(20, 10, 8, 1, 60), "Rest" to RestBlock(120),
            ).forEach { (name, nb) ->
                Chip("+ $name", false, nb.mode.color()) {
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
            SmallTimeStepper("Every", b.everySec, SEC_STEP, MAX_EVERY, { set(b.copy(everySec = it)) }, format = ::fmtMin)
            Divider()
            SmallStepper("Rounds", "${b.rounds}", { set(b.copy(rounds = b.rounds.stepped(-1, 1, 99))) }, { set(b.copy(rounds = b.rounds.stepped(1, 1, 99))) })
        }
        is TabataBlock -> Box(Modifier.background(C.Card)) { Column { TabataFieldsInline(b) { set(it) } } }
        is RestBlock -> SmallTimeStepper("Rest", b.sec, SEC_STEP, 30 * 60, { set(b.copy(sec = it)) })
        is AltEmomBlock -> {
            SmallTimeStepper("Every", b.everySec, SEC_STEP, MAX_EVERY, { set(b.copy(everySec = it)) }, format = ::fmtMin)
            Divider()
            SmallStepper("Rounds", "${b.rounds}", { set(b.copy(rounds = b.rounds.stepped(-1, 1, 99))) }, { set(b.copy(rounds = b.rounds.stepped(1, 1, 99))) })
            Divider()
            AltNames(b, set)
            if (b.names.size < MAX_ALT) {
                Divider()
                AddRow("Add ${'A' + b.names.size}") { set(b.copy(names = b.names + "")) }
            }
        }
        is DeathByBlock -> {
            DeathByMovement(b, set)
            Divider()
            DeathByFields(b, set)
        }
        else -> {} // not offered in Mix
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

// ---------------- Tabs (EMOM: Standard / Alternating / Death by; Tabata: Tabata / Custom) ----------------

@Composable
private fun Tabs(options: List<Pair<String, String>>, selected: String, color: Color, onPick: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Card).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (key, label) ->
            val on = key == selected
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(11.dp))
                    .background(if (on) color else Color.Transparent)
                    .tap(RoundedCornerShape(11.dp), label) { onPick(key) },
                contentAlignment = Alignment.Center,
            ) { T(label, 15.sp, FontWeight.SemiBold, if (on) C.Bg else C.Muted, maxLines = 1) }
        }
    }
}

/** One-line text box in the card style, with grey placeholder text. */
@Composable
private fun NameField(value: String, placeholder: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(40)) },
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = Poppins, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = C.Text),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(C.Text),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
        ),
        modifier = modifier.heightIn(min = 48.dp),
        decorationBox = { inner ->
            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) T(placeholder, 17.sp, color = C.Faint, maxLines = 1)
                inner()
            }
        },
    )
}

@Composable
private fun AddRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().tap(RoundedCornerShape(16.dp), label, onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(13.dp)).background(C.Chip), contentAlignment = Alignment.Center) {
            Icon(Icons.Plus, null, tint = C.Text, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        T(label, 16.sp, FontWeight.Medium, C.Muted)
    }
}

@Composable
private fun LetterBadge(letter: String, color: Color, size: androidx.compose.ui.unit.Dp = 32.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(color), contentAlignment = Alignment.Center) {
        T(letter, 15.sp, FontWeight.Bold, C.Bg)
    }
}

// ---------------- EMOM › Alternating ----------------

private const val MAX_ALT = 6

@Composable
private fun SetupAltEmom(store: Store, initial: Workout?, tabs: @Composable ColumnScope.() -> Unit, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    RepeatSetup(store, Mode.EMOM, store.loadAltEmom(), initial, 60, onBack, onStart, header = tabs) { blk, set ->
        val b = blk as AltEmomBlock
        CardBox(Modifier.fillMaxWidth()) {
            SmallTimeStepper("Every", b.everySec, SEC_STEP, MAX_EVERY, { set(b.copy(everySec = it)) }, format = ::fmtMin)
            Divider()
            SmallStepper("Rounds", "${b.rounds}", { set(b.copy(rounds = b.rounds.stepped(-1, 1, 99))) }, { set(b.copy(rounds = b.rounds.stepped(1, 1, 99))) })
        }
        Label("Each round in turn", modifier = Modifier.padding(top = 4.dp))
        CardBox(Modifier.fillMaxWidth()) { AltNames(b, set) }
        if (b.names.size < MAX_ALT) AddRow("Add ${'A' + b.names.size}") { set(b.copy(names = b.names + "")) }
        val letters = b.names.indices.joinToString(" · ") { ('A' + it).toString() }
        TotalLine("$letters in turn · ${b.rounds} rounds · Total ${fmt(b.everySec * b.rounds)}")
    }
}

/** The A, B, C… name rows of an alternating EMOM, each with a remove button while there are more than two. */
@Composable
private fun AltNames(b: AltEmomBlock, set: (Block) -> Unit) {
    b.names.forEachIndexed { i, name ->
        if (i > 0) Divider()
        val letter = ('A' + i).toString()
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LetterBadge(letter, C.Emom)
            NameField(name, "Name it (optional)", { v -> set(b.copy(names = b.names.toMutableList().also { it[i] = v })) }, Modifier.weight(1f))
            if (b.names.size > 2) SmallIcon(Icons.Close, "Remove $letter") {
                set(b.copy(names = b.names.toMutableList().also { it.removeAt(i) }))
            } else Spacer(Modifier.width(40.dp))
        }
    }
}

// ---------------- EMOM › Death by ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupDeathBy(store: Store, initial: Workout?, tabs: @Composable ColumnScope.() -> Unit, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    RepeatSetup(store, Mode.EMOM, store.loadDeathBy(), initial, 120, onBack, onStart, header = tabs) { blk, set ->
        val b = blk as DeathByBlock
        CardBox(Modifier.fillMaxWidth()) { DeathByMovement(b, set) }
        CardBox(Modifier.fillMaxWidth()) { DeathByFields(b, set) }
        Label("How it goes", modifier = Modifier.padding(top = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (r in 1..8) {
                Column(
                    Modifier.clip(RoundedCornerShape(10.dp)).background(C.Card).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    T("R$r", 10.sp, FontWeight.SemiBold, C.Faint, spacing = 1.sp)
                    T("${b.reps(r)}", 16.sp, FontWeight.SemiBold, C.Emom)
                }
            }
            Box(Modifier.height(44.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { T("…", 16.sp, color = C.Faint) }
        }
        T(
            "Runs until you can't finish the reps in time. Slide when you fail: your score is the last full round.",
            14.sp, color = C.Muted, modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun DeathByMovement(b: DeathByBlock, set: (Block) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        T("DEATH BY", 13.sp, FontWeight.SemiBold, C.Muted, spacing = 1.sp)
        Spacer(Modifier.width(12.dp))
        NameField(b.movement, "Movement (optional)", { set(b.copy(movement = it)) }, Modifier.weight(1f))
    }
}

@Composable
private fun DeathByFields(b: DeathByBlock, set: (Block) -> Unit) {
    SmallTimeStepper("Every", b.everySec, SEC_STEP, MAX_EVERY, { set(b.copy(everySec = it)) }, format = ::fmtMin)
    Divider()
    SmallStepper(
        "Start at", "${b.startReps}",
        { set(b.copy(startReps = b.startReps.stepped(-1, 1, 50))) }, { set(b.copy(startReps = b.startReps.stepped(1, 1, 50))) },
        sub = "Reps in round 1",
    )
    Divider()
    SmallStepper(
        "Add each round", "+${b.stepReps}",
        { set(b.copy(stepReps = b.stepReps.stepped(-1, 1, 20))) }, { set(b.copy(stepReps = b.stepReps.stepped(1, 1, 20))) },
        sub = "Reps added every round",
    )
}

// ---------------- Tabata › Custom intervals ----------------

private const val MAX_INTERVALS = 20

@Composable
private fun SetupIntervals(store: Store, initial: Workout?, tabs: @Composable ColumnScope.() -> Unit, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var b by remember { mutableStateOf(initial?.blocks?.firstOrNull() as? IntervalsBlock ?: store.loadIntervals()) }
    var open by remember { mutableStateOf<Int?>(null) }
    fun setItem(i: Int, v: Interval) { b = b.copy(items = b.items.toMutableList().also { it[i] = v }) }
    SetupFrame(Mode.TABATA, onBack, { store.saveBlock(b); onStart(Workout(listOf(b), false)) }) {
        tabs()
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
            Label("Intervals", modifier = Modifier.weight(1f))
            Label("Work · Rest")
        }
        CardBox(Modifier.fillMaxWidth()) {
            b.items.forEachIndexed { i, it ->
                if (i > 0) Divider()
                Row(
                    Modifier.fillMaxWidth().tap(RoundedCornerShape(0.dp), "Interval ${i + 1}, tap to change") { open = if (open == i) null else i }
                        .padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(28.dp).clip(RoundedCornerShape(14.dp)).background(if (open == i) C.Tabata else C.Chip),
                        contentAlignment = Alignment.Center,
                    ) { T("${i + 1}", 14.sp, FontWeight.Bold, if (open == i) C.Bg else C.Muted) }
                    Spacer(Modifier.weight(1f))
                    T(fmt(it.workSec), 22.sp, FontWeight.Medium, C.Tabata, maxLines = 1)
                    T("·", 18.sp, color = C.Faint)
                    T(if (it.restSec == 0) "None" else fmt(it.restSec), 22.sp, FontWeight.Medium, C.Muted, maxLines = 1,
                        modifier = Modifier.width(64.dp), align = androidx.compose.ui.text.style.TextAlign.End)
                }
                if (open == i) {
                    Divider()
                    SmallTimeStepper("Work", it.workSec, SEC_STEP, 600, { v -> setItem(i, it.copy(workSec = v)) }, dot = C.Tabata)
                    Divider()
                    SmallTimeStepper("Rest", it.restSec, 0, 600, { v -> setItem(i, it.copy(restSec = v)) }, dot = C.Rest, zeroText = "None")
                    if (b.items.size > 1) {
                        Divider()
                        Row(
                            Modifier.fillMaxWidth().tap(RoundedCornerShape(0.dp), "Remove interval ${i + 1}") {
                                b = b.copy(items = b.items.toMutableList().also { l -> l.removeAt(i) }); open = null
                            }.padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) { T("Remove interval ${i + 1}", 15.sp, FontWeight.SemiBold, C.Danger) }
                    }
                }
            }
        }
        if (b.items.size < MAX_INTERVALS) AddRow("Add interval") {
            b = b.copy(items = b.items + b.items.last()); open = b.items.lastIndex
        }
        CardBox(Modifier.fillMaxWidth()) {
            SmallStepper(
                "Repeat the list", "× ${b.repeats}",
                { b = b.copy(repeats = b.repeats.stepped(-1, 1, 20)) }, { b = b.copy(repeats = b.repeats.stepped(1, 1, 20)) },
            )
        }
        val n = b.items.size * b.repeats
        TotalLine("$n interval" + (if (n == 1) "" else "s") + " · Total ${fmt(b.totalSec() ?: 0)}")
    }
}

// ---------------- Countdown ----------------

@Composable
fun SetupCountdown(store: Store, initial: Workout?, onBack: () -> Unit, onStart: (Workout) -> Unit) {
    var b by remember { mutableStateOf(initial?.blocks?.firstOrNull() as? CountdownBlock ?: store.loadCountdown()) }
    SetupFrame(Mode.COUNTDOWN, onBack, { store.saveBlock(b); onStart(Workout(listOf(b), false)) }) {
        TimeCard("Count down from", b.sec, SEC_STEP, 180 * 60, { b = b.copy(sec = it) })
        T(
            "Beeps at 3-2-1 and at zero, like the other timers. Good for a rest between pieces, a lift window or a row test.",
            14.sp, color = C.Muted, modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
