package com.midotheeng.gambit.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.midotheeng.gambit.Course
import com.midotheeng.gambit.GameNote
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Openings
import com.midotheeng.gambit.Plan
import com.midotheeng.gambit.Reminders
import com.midotheeng.gambit.Source
import com.midotheeng.gambit.Step
import com.midotheeng.gambit.Store
import com.midotheeng.gambit.StudyTimer
import com.midotheeng.gambit.open
import com.midotheeng.gambit.t
import com.midotheeng.gambit.today
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

fun clock(min: Int): String = String.format(Locale.US, "%02d:%02d", min / 60, min % 60)

/** Today's timed session: tick, timer and what to study from, part by part. */
@Composable
fun PlanPanel(goTactics: (String) -> Unit, openLine: (String, Boolean) -> Unit) {
    val ctx = LocalContext.current
    Store.rev.intValue
    val day = today()
    val steps = Plan.steps(day)
    val doneMin = steps.filter { Plan.done(it.id, day) }.sumOf { it.minutes }
    val total = steps.sumOf { it.minutes }
    var logging by rememberSaveable { mutableStateOf(false) }

    // the clock only ticks while this screen is visible and a part is running
    var left by remember { mutableLongStateOf(StudyTimer.left()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(Store.timerKey, Store.timerEnd, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            left = StudyTimer.left()
            while (Store.timerEnd > 0) {
                left = StudyTimer.left()
                if (left <= 0) StudyTimer.finishIfOver(ctx)?.let { Reminders.partOver(ctx, it) }
                delay(1000)
            }
        }
    }

    Panel {
        RowSpaced {
            Column(Modifier.weight(1f)) {
                Small(t("خطة النهارده • الأسبوع ${Plan.week(day)}", "Today's plan • week ${Plan.week(day)}"), Gold)
                H2(Plan.dayTitle(day))
            }
            Text(t("$doneMin/$total د", "$doneMin/$total min"), color = if (doneMin >= total) Good else Gold, fontWeight = FontWeight.Bold)
        }
        Bar(doneMin / total.toFloat(), if (doneMin >= total) Good else Gold)
        steps.forEachIndexed { i, s ->
            if (i > 0) HorizontalDivider(color = com.midotheeng.gambit.Line, modifier = Modifier.padding(vertical = 4.dp))
            StepRow(s, day, left) {
                val lesson = Course.current()
                when (s.id) {
                    "tactics" -> GhostButton(t("ألغاز جوه التطبيق", "Puzzles in the app"), Modifier.fillMaxWidth()) { goTactics(lesson?.theme ?: "mix") }
                    "analysis" -> GhostButton(t("سجّل غلطة الدور", "Log the game's mistake"), Modifier.fillMaxWidth()) { logging = true }
                    "course" -> when (Plan.topic(day)) {
                        Plan.Topic.OPENING -> (Openings.dueLines().firstOrNull()?.let { it.id to true } ?: Openings.nextNew()?.let { it.id to false })?.let { (id, drill) ->
                            GhostButton(if (drill) t("سمّع خط من ريبرتوارك", "Drill a repertoire line") else t("اتعلّم خط جديد", "Learn a new line"), Modifier.fillMaxWidth()) { openLine(id, drill) }
                        }
                        Plan.Topic.ENDGAME -> GhostButton(t("ألغاز نهايات في التطبيق", "Endgame puzzles in the app"), Modifier.fillMaxWidth()) {
                            goTactics(Course.stages[2].lessons.firstOrNull { it.theme != null && !Course.done(it) }?.theme ?: "pawnEndgame")
                        }
                        else -> {}
                    }
                    else -> {}
                }
            }
        }
        if (doneMin >= total) Small(t("خلصت خطة النهارده. برافو!", "Today's plan is finished. Well done!"), Good)
        else Small(t("يوم زحمة؟ اعمل أول ١٥ دقيقة بس، وماتسيبش اليوم فاضي.", "Busy day? Do just the first 15 minutes. Don't leave the day empty."))
        ReminderLine()
    }
    if (logging) NoteDialog { logging = false }
}

@Composable
private fun StepRow(s: Step, day: Long, left: Long, action: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val key = Plan.key(s.id, day)
    val done = Plan.done(s.id, day)
    val mine = Store.timerKey == key
    var open by rememberSaveable(key) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Checkbox(
                checked = done,
                onCheckedChange = { on -> if (on && mine) StudyTimer.stop(ctx); Plan.setDone(key, on) },
                colors = CheckboxDefaults.colors(checkedColor = Good),
                modifier = Modifier.size(24.dp),
            )
            Text(s.title, color = if (done) Muted else com.midotheeng.gambit.Txt, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (mine) Text(String.format(Locale.US, "%d:%02d", (left + 999) / 60000, (left + 999) / 1000 % 60), color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            else Text(t("${s.minutes} د", "${s.minutes} min"), color = Muted)
        }
        if (!done) {
            Small(s.how)
            if (mine) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (Store.timerEnd > 0) GhostButton(t("وقّف مؤقتًا", "Pause"), Modifier.weight(1f)) { StudyTimer.pause(ctx) }
                else GoldButton(t("كمّل", "Resume"), Modifier.weight(1f)) { StudyTimer.resume(ctx) }
                GhostButton(t("خلصت", "Done"), Modifier.weight(1f)) { StudyTimer.stop(ctx); Plan.setDone(key, true) }
            } else GoldButton(t("ابدأ ${s.minutes} دقيقة", "Start ${s.minutes} minutes"), Modifier.fillMaxWidth(), enabled = !StudyTimer.active()) {
                StudyTimer.start(ctx, key, s.minutes)
            }
        }
        if (!done || s.id == "analysis") action()
        Text(
            if (open) t("ذاكر منين ▴", "Study from ▴") else t("ذاكر منين (${s.sources.size}) ▾", "Study from (${s.sources.size}) ▾"),
            color = Gold, fontSize = 14.sp,
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp),
        )
        if (open) s.sources.forEach { SourceRow(it) }
    }
}

@Composable
fun SourceRow(s: Source) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clickable { ctx.open(s.url) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.title, color = com.midotheeng.gambit.Txt, fontSize = 15.sp)
            Small(s.by)
        }
        Text(t("افتح ↗", "Open ↗"), color = Gold, fontSize = 13.sp)
    }
}

/** Shows when the reminder rings; asks for the notification permission if it's missing. */
@Composable
private fun ReminderLine() {
    val ctx = LocalContext.current
    fun openSettings() {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        Store.bump()
        if (!ok) openSettings()
    }
    if (!Store.reminderOn) Small(t("التنبيه اليومي مقفول. افتحه من الإعدادات.", "The daily reminder is off. Turn it on in Settings."))
    else if (Reminders.allowed(ctx)) Small(t("التنبيه كل يوم الساعة ${clock(Store.reminderMin)}. غيّره من الإعدادات.", "Daily reminder at ${clock(Store.reminderMin)}. Change it in Settings."))
    else {
        Small(t("التنبيه مش هيوصلك لحد ما تسمح بالإشعارات.", "The reminder can't reach you until you allow notifications."))
        GhostButton(t("اسمح بالإشعارات", "Allow notifications"), Modifier.fillMaxWidth()) {
            if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else openSettings()
        }
    }
}

// ======================= my own analysis =======================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteDialog(onClose: () -> Unit) {
    var turning by rememberSaveable { mutableStateOf("") }
    var thinking by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf("tactic") }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = com.midotheeng.gambit.Card,
        title = { Text(t("حلّل الدور بنفسك", "Your own analysis")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(turning, { turning = it }, label = { Text(t("فين اتقلب الدور؟", "Where did the game turn?")) })
                OutlinedTextField(thinking, { thinking = it }, label = { Text(t("كنت بفكر في إيه؟", "What was I thinking?")) })
                Small(t("نوع الغلطة", "Kind of mistake"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Plan.noteTypes.forEach { (k, n) ->
                        FilterChip(type == k, { type = k }, { Text(n) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = com.midotheeng.gambit.OnGold))
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                val now = System.currentTimeMillis()
                synchronized(Store) { Store.notes += GameNote(java.util.UUID.randomUUID().toString(), today(), turning.trim(), thinking.trim(), type, now) }
                Store.save()
                onClose()
            }, enabled = turning.isNotBlank() || thinking.isNotBlank()) { Text(t("حفظ", "Save"), color = if (turning.isNotBlank() || thinking.isNotBlank()) Gold else Muted) }
        },
        dismissButton = { TextButton(onClose) { Text(t("إلغاء", "Cancel"), color = Muted) } },
    )
}

@Composable
fun NotesPanel() {
    Store.rev.intValue
    val all = synchronized(Store) { Store.notes.filter { !it.deleted } }.sortedByDescending { it.updated }
    val names = Plan.noteTypes.toMap()
    Panel {
        H2(t("سجل أغلاطي", "My mistake log"), Gold)
        if (all.isEmpty()) Small(t("بعد كل دور سجّل غلطتك من خطة النهارده. من الأسبوع الرابع الكورس هيتحدد على أكتر نوع بيتكرر.", "After each game, log your mistake from today's plan. From week 4, your study topic follows the kind you repeat most."))
        else Small(all.groupingBy { it.type }.eachCount().entries.sortedByDescending { it.value }.joinToString(" • ") { "${names[it.key]}: ${it.value}" }, com.midotheeng.gambit.Txt)
        all.take(10).forEach { n ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val d = LocalDate.ofEpochDay(n.day)
                    Small("${d.dayOfMonth}/${d.monthValue} • ${names[n.type]}", Gold)
                    if (n.turning.isNotBlank()) Body(n.turning)
                    if (n.thinking.isNotBlank()) Small(n.thinking)
                }
                TextButton({
                    synchronized(Store) {
                        val i = Store.notes.indexOfFirst { it.id == n.id }
                        if (i >= 0) Store.notes[i] = n.copy(turning = "", thinking = "", deleted = true, updated = System.currentTimeMillis())
                    }
                    Store.save()
                }) { Text(t("امسح", "Delete"), color = Muted) }
            }
        }
    }
}

// ======================= week and sources (Course screen) =======================

@Composable
fun WeekPanel() {
    Store.rev.intValue
    val now = LocalDate.now()
    val locale = if (Store.lang == "en") Locale.ENGLISH else Locale("ar")
    Panel {
        H2(t("جدول الأسبوع", "The week"), Gold)
        val order = listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
        val sat = now.minusDays(order.indexOf(now.dayOfWeek).toLong())
        order.indices.forEach { i ->
            val d = sat.plusDays(i.toLong())
            val isToday = d == now
            Column(Modifier.padding(vertical = 4.dp)) {
                RowSpaced {
                    Text(
                        d.dayOfWeek.getDisplayName(TextStyle.FULL, locale) + if (Plan.allDone(d.toEpochDay())) "  ✓" else "",
                        color = if (isToday) Gold else com.midotheeng.gambit.Txt, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    )
                    Small(t("${Plan.minutes(d.toEpochDay())} دقيقة", "${Plan.minutes(d.toEpochDay())} min"))
                }
                Small(Plan.steps(d.toEpochDay()).joinToString(" + ") { t("${it.title} ${it.minutes} د", "${it.title} ${it.minutes} min") })
            }
        }
        Small(t("الكورس: أسبوع ١ تكتيك، أسبوع ٢ نهايات، أسبوع ٣ الافتتاح الإيطالي، وبعدها أكتر حاجة بتغلط فيها.", "Study: week 1 tactics, week 2 endgames, week 3 the Italian, then whatever you get wrong most."))
        SourceRow(Plan.scheduleVideo)
    }
}

@Composable
fun SourcesPanel() {
    Panel {
        H2(t("ذاكر منين", "Study from"), Gold)
        val parts = listOf(t("تكتيك وحساب", "Tactics and calculation") to Plan.tacticsSources) +
            Plan.Topic.entries.map { t("كورس: ${Plan.topicName(it)}", "Study: ${Plan.topicName(it)}") to Plan.topicSources(it) } +
            listOf(t("اللعب", "Play") to Plan.playSources, t("تحليل أدوارك", "Analysing your games") to Plan.analysisSources)
        parts.forEach { (name, list) ->
            Text(name, color = com.midotheeng.gambit.Txt, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            list.forEach { SourceRow(it) }
        }
    }
}
