package kere.app.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import kere.app.ui.LocalCalm
import kere.app.ui.blot
import kere.app.ui.landing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.inputText
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import kere.app.KereModel
import kere.app.data.Gate
import kere.app.ui.Gap
import kere.app.ui.Hint
import kere.app.ui.Ink
import kere.app.ui.Label
import kere.app.ui.Lead
import kere.app.ui.LinkButton
import kere.app.ui.MainButton
import kere.app.ui.PageFrame
import kere.app.ui.Poured
import kere.app.ui.T
import kere.app.ui.Toggle
import kere.app.ui.Type
import kere.app.ui.goOnGround
import kere.app.ui.onGround
import kere.app.ui.press
import kere.app.ui.softOnGround
import kere.app.ui.wellOnGround
import kere.money.count
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A field for a password: dots, with a way to look at what was typed. What is typed cannot be copied or cut,
 * the keyboard does not suggest or remember it, and it is never saved with the screen.
 */
@Composable
internal fun PasswordField(state: TextFieldState, label: String, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    var shown by remember { mutableStateOf(false) }
    val style = Type.body.copy(fontSize = 18.sp, color = onGround())
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).background(wellOnGround(), Poured).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicSecureTextField(
            state = state,
            // A screen reader, or any other app that reads the screen, is given dots and never the password itself.
            modifier = Modifier.weight(1f).semantics {
                contentDescription = label
                if (!shown) AnnotatedString("\u2022".repeat(state.text.length)).let { editableText = it; inputText = it }
            },
            inputTransformation = InputTransformation.maxLengthReject(Gate.MAX_LENGTH),
            textStyle = style, cursorBrush = SolidColor(goOnGround()),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            onKeyboardAction = { onDone() },
            textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
            decorator = { inner ->
                Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) {
                    if (state.text.isEmpty()) T(label, style, color = softOnGround())
                    inner()
                }
            },
        )
        Box(Modifier.heightIn(min = 48.dp).press(if (shown) "Hide the password" else "Show the password") { shown = !shown }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            T(if (shown) "Hide" else "Show", Type.link, color = goOnGround())
        }
    }
}

private val TextFieldState.typed: String get() = text.toString()

/** "30 seconds", "1 minute", "5 minutes". */
private fun waitWords(millis: Long): String {
    val seconds = ((millis + 999) / 1000).toInt()
    return if (seconds < 60) count(seconds, "second") else count((seconds + 59) / 60, "minute")
}

/** Follows the wait after wrong tries, so a screen can count it down. 0 when a try can be made. */
@Composable
private fun waitOf(gate: Gate): Long {
    var left by remember { mutableLongStateOf(gate.waitLeft()) }
    LaunchedEffect(gate.state.wrong) {
        while (true) {
            left = gate.waitLeft()
            if (left <= 0) break
            delay(500)
        }
    }
    return left
}

/** A line that says what went wrong. It opens the space it needs and closes it again, so nothing under it jumps. */
@Composable
private fun Problem(text: String?) {
    var last by remember { mutableStateOf(text.orEmpty()) }
    if (text != null) last = text
    val calm = LocalCalm.current
    AnimatedVisibility(
        text != null,
        enter = if (calm) EnterTransition.None else expandVertically(spring(dampingRatio = 0.7f, stiffness = 420f)) + fadeIn(tween(160)),
        exit = if (calm) ExitTransition.None else shrinkVertically(tween(160)) + fadeOut(tween(120)),
    ) { T(last, Type.label, Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Ink.warn) }
}

/** The mark on the lock screen: a blot of ink with a keyhole. The ink turns slowly; it stands still with less movement. */
@Composable
private fun Seal(busy: Boolean) {
    val calm = LocalCalm.current
    val turn = remember { Animatable(0f) }
    LaunchedEffect(calm, busy) {
        if (calm) return@LaunchedEffect
        // It turns faster while the password is being checked.
        while (true) turn.animateTo(turn.value + 360f, tween(if (busy) 1400 else 26_000, easing = LinearEasing))
    }
    Canvas(Modifier.size(76.dp)) {
        blot(Ink.ink, 1f, turn.value)
        val c = center
        drawCircle(Ink.paper, size.minDimension * 0.105f, Offset(c.x, c.y - size.height * 0.07f))
        drawLine(Ink.paper, Offset(c.x, c.y - size.height * 0.02f), Offset(c.x, c.y + size.height * 0.17f), size.width * 0.085f, StrokeCap.Round)
    }
}

/** What is on the lock screen comes up into place, the way a page does. */
@Composable
private fun Risen(content: @Composable ColumnScope.() -> Unit) {
    val calm = LocalCalm.current
    val up = remember { Animatable(if (calm) 1f else 0f) }
    val spring = landing<Float>()
    LaunchedEffect(Unit) { up.animateTo(1f, spring) }
    Column(Modifier.fillMaxWidth().graphicsLayer { translationY = (1f - up.value) * 26.dp.toPx(); alpha = up.value.coerceIn(0f, 1f) }, content = content)
}

/** Covers everything until the owner proves who they are. Shown only when there is a password. */
@Composable
internal fun LockScreen(m: KereModel) {
    val gate = m.gate
    var forgot by remember { mutableStateOf(false) }
    val cover = Modifier.fillMaxSize().background(Ink.paper).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
        .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime)).verticalScroll(rememberScrollState()).padding(20.dp)
    // With no password there is nothing to ask. The bare cover is only seen for a moment, as the lock screen leaves.
    if (!gate.on) return Column(cover, verticalArrangement = Arrangement.Center) { if (m.store.settings.lock) PhoneLock(m) }
    BackHandler(forgot) { forgot = false }

    val typed = remember { TextFieldState() }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val wait = waitOf(gate)
    val scope = rememberCoroutineScope()
    fun finger() = m.unlockByBiometric { problem = it }
    val shake = remember { Animatable(0f) }
    val calm = LocalCalm.current
    fun go() {
        if (busy || typed.text.isEmpty() || wait > 0) return
        busy = true
        // The field is emptied before the check, so nothing typed while it runs is lost or mixed in.
        val tried = typed.typed
        typed.clearText()
        scope.launch {
            val said = m.unlockWith(tried)
            problem = said
            busy = false
            if (m.locked) {
                // A wrong password is felt as well as read: the field shakes its head.
                if (m.store.settings.vibrate) m.device.buzz()
                if (!calm) shake.animateTo(0f, keyframes { durationMillis = 380; -11f at 45; 10f at 115; -7f at 190; 4f at 270; 0f at 380 })
            }
        }
    }
    // The phone's fingerprint sheet is offered by itself once each time Kere comes to the front, and never while
    // Kere is behind another app: the lock screen is put up the moment Kere leaves, long before anyone looks at it.
    var offered by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) { onStopOrDispose { offered = false } }
    LifecycleResumeEffect(Unit) {
        if (!offered && gate.state.biometric) { offered = true; finger() }
        onPauseOrDispose { }
    }
    // The line about a wrong password goes as soon as the next one is begun.
    LaunchedEffect(typed.text.isEmpty()) { if (typed.text.isNotEmpty()) problem = null }
    Column(cover, verticalArrangement = Arrangement.Center) {
        // The two faces of the lock screen change places the way pages do.
        AnimatedContent(forgot, transitionSpec = {
            if (calm) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else (fadeIn(tween(200)) + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 320f)) { it / 14 }) togetherWith fadeOut(tween(140))
        }, label = "lock") { lost ->
            if (lost) Column { Forgot(m) { forgot = false } }
            else Risen {
                Seal(busy)
                Gap(18.dp)
                T("Kere is locked", Type.title, Modifier.semantics { heading() })
                Hint(if (gate.state.biometric) "Type your password, or use your fingerprint or face." else "Type your password.")
                Gap(18.dp)
                PasswordField(typed, "Password", Modifier.graphicsLayer { translationX = shake.value.dp.toPx() }, onDone = ::go)
                Problem(if (wait > 0) "Too many wrong tries. Try again in ${waitWords(wait)}." else problem)
                Gap(16.dp)
                MainButton(if (busy) "Checking" else "Unlock", enabled = !busy && typed.text.isNotEmpty() && wait <= 0) { go() }
                Gap(6.dp)
                if (gate.state.biometric) LinkButton("Use fingerprint or face") { finger() }
                LinkButton("Forgot the password") { forgot = true }
            }
        }
    }
}

/** The way back in when the password is lost. There is only one, and it costs everything on the phone. */
@Composable
private fun Forgot(m: KereModel, back: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    T("Forgot the password", Type.title, Modifier.semantics { heading() })
    Lead("Kere cannot show your password or reset it. Nobody can.")
    Hint("The only way back in is to delete everything Kere holds on this phone and set it up again. If you saved a backup, you can restore it afterwards.")
    Label("Type DELETE to confirm")
    PlainField(typed, "DELETE", Modifier.fillMaxWidth(), label = "Type DELETE to confirm", max = 6, caps = KeyboardCapitalization.Characters) { typed = it }
    Gap(14.dp)
    MainButton("Delete everything", enabled = typed == "DELETE", danger = true) { m.deleteEverything() }
    Gap(6.dp)
    LinkButton("Go back") { back() }
}

/** A lock turned on before Kere had its own password used the phone's own check. It is asked once more, then replaced. */
@Composable
private fun PhoneLock(m: KereModel) {
    fun ask() = m.device.unlock { ok ->
        if (ok) {
            m.edit { withSettings { copy(lock = false) } }
            m.locked = false
            m.device.hideInRecents(m.store.settings.hideInRecents)
            m.open("password")
            m.say("Kere now locks with a password of its own. Set one here, or go back to leave Kere unlocked.")
        }
    }
    LaunchedEffect(Unit) { ask() }
    T("Kere is locked", Type.title, Modifier.semantics { heading() })
    Hint("Use your fingerprint, face or phone PIN.")
    Gap(20.dp)
    MainButton("Unlock") { ask() }
}

/** Sets a password, changes it, or turns it off. [mode] is "off" to turn it off; otherwise the page sets or changes. */
@Composable
internal fun PasswordPage(m: KereModel, mode: String) {
    val gate = m.gate
    // Decided once, when the page opens: setting a password must not turn the page into "change" under the owner's fingers.
    val had = remember { gate.on }
    val off = mode == "off" && had
    val currentField = remember { TextFieldState() }
    val freshField = remember { TextFieldState() }
    val againField = remember { TextFieldState() }
    val current = currentField.typed
    val fresh = freshField.typed
    val again = againField.typed
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val wait = waitOf(gate)
    val scope = rememberCoroutineScope()
    LaunchedEffect(current, fresh, again) { if (current.isNotEmpty() || !had) problem = null }
    val title = when { off -> "Turn off the password"; had -> "Change the password"; else -> "Set a password" }
    val ready = !busy && wait <= 0 && (!had || current.isNotEmpty()) && (off || (fresh.length >= Gate.MIN_LENGTH && fresh == again))
    fun go() {
        if (!ready) return
        busy = true
        scope.launch {
            val said = m.setPassword(current, if (off) null else fresh)
            busy = false
            currentField.clearText()
            if (said == null) {
                m.back()
                m.say(when { off -> "The password is off. Kere opens without asking."; had -> "The password was changed."; else -> "The password is set. Kere asks for it each time it opens." })
            } else problem = said.ifEmpty { null }
        }
    }
    PageFrame(m, title, foot = { MainButton(if (busy) "Checking" else title, enabled = ready, danger = off) { go() } }) {
        if (off) Lead("Kere will open without asking. Unlocking with a fingerprint or face is turned off with it.")
        else if (!had) Lead("Kere will ask for this password each time it opens.")
        if (had) {
            Label("Current password")
            PasswordField(currentField, "Current password")
        }
        if (!off) {
            Label(if (had) "New password" else "Password")
            PasswordField(freshField, if (had) "New password" else "Password")
            Hint("At least ${Gate.MIN_LENGTH} letters, numbers or signs.", Modifier.padding(top = 6.dp))
            Label("Type it again")
            PasswordField(againField, "Type it again", onDone = ::go)
            Problem("The two are not the same.".takeIf { again.isNotEmpty() && fresh.isNotEmpty() && again.length >= fresh.length && again != fresh })
        }
        Problem(if (wait > 0) "Too many wrong tries. Try again in ${waitWords(wait)}." else problem)
        if (!off) {
            Gap(18.dp)
            T("Kere cannot show this password or reset it.", Type.label)
            Hint("If you forget it, the only way back in is to delete everything on this phone and restore a backup. Save a backup now and then.")
        }
    }
}

/** The switch that lets a fingerprint or face stand in for the password. Shown once there is a password. */
@Composable
internal fun FingerprintSwitch(m: KereModel) {
    val on = m.gate.state.biometric
    if (on || m.device.canBiometric()) {
        Toggle("Unlock with fingerprint or face", on, "The password still works. If a fingerprint or face is added to the phone, Kere asks for the password again.") { want ->
            if (!want) m.turnOffBiometric()
            else m.turnOnBiometric { ok -> if (!ok) m.say("That was not turned on, because the phone could not check a fingerprint or face.") }
        }
    } else {
        T("Unlock with fingerprint or face", Type.label, Modifier.padding(top = 12.dp))
        Hint("This phone has no fingerprint or face set up that Android counts as strong. Add one in Android’s settings first.")
    }
}
