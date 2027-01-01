package kere.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kere.app.KereModel
import kere.app.Panel
import kere.app.Tab
import kere.app.screens.DailyPage
import kere.app.screens.MapScreen
import kere.app.screens.MonthlyPage
import kere.app.screens.PanelBody
import kere.app.screens.SettingsPage
import kere.app.screens.SetupPage
import kere.app.screens.TabBody
import kere.app.screens.head
import kere.app.screens.isDailyPage
import kere.app.screens.isMonthlyPage
import kere.app.screens.isSetupPage
import kere.money.grouped
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The number on top and the words under it. Every tab and panel has its own. */
data class Head(val paise: Long, val text: String)

private val systemBars @Composable get() = WindowInsets.statusBars.union(WindowInsets.navigationBars)

/** The whole app: the number on top, four tabs, the panel, the pages above them, and the message at the bottom. */
@Composable
fun KereApp(m: KereModel) {
    val calm = m.store.settings.lessMovement || reducedBySystem()
    CompositionLocalProvider(LocalCalm provides calm, LocalDark provides false) {
        Box(Modifier.fillMaxSize().background(Ink.paper)) {
            // What lies under a full screen is not read out or reached by a screen reader.
            val hidden = Modifier.clearAndSetSemantics { }
            Box(Modifier.fillMaxSize().then(if (m.locked) hidden else Modifier)) {
                Column(Modifier.fillMaxSize().then(if (m.pages.isNotEmpty() || m.map != null) hidden else Modifier)) {
                    Stage(m)
                    Box(Modifier.weight(1f)) {
                        Tabs(m)
                        PanelHost(m)
                    }
                }
                Box(if (m.pages.isNotEmpty()) hidden else Modifier) {
                    AnimatedVisibility(m.map != null, enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.96f), exit = fadeOut(tween(160))) { m.map?.let { MapScreen(m, it) } }
                }
                PageHost(m)
                ToastHost(m)
            }
            if (m.locked) LockScreen(m)
        }
    }
    BackHandler(enabled = m.panel != null || m.pages.size > (if (m.store.settings.setupDone) 0 else 1) || m.map != null || m.tab != Tab.HOME) { m.onBack() }
}

@Composable
private fun reducedBySystem(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/** The number on top. It rolls to each new value, and tapping it shows how it is worked out. */
@Composable
private fun Stage(m: KereModel) {
    val head = head(m)
    val shown = remember { Animatable(head.paise.toFloat()) }
    val calm = LocalCalm.current
    LaunchedEffect(head.paise) { if (calm) shown.snapTo(head.paise.toFloat()) else shown.animateTo(head.paise.toFloat(), spring(dampingRatio = 0.9f, stiffness = 90f)) }
    val rupees = "₹" + grouped(Math.round(abs(shown.value) / 100.0))
    val exact = "₹" + grouped(Math.round(abs(head.paise) / 100.0))
    // Sizes follow the phone's text size, up to a limit, so the number never pushes the lists off the screen.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val grow = density.fontScale.coerceIn(1f, 1.3f)
    val numberSize = with(density) { (58.dp * grow).toSp() }
    val underStyle = Type.under.copy(fontSize = with(density) { (18.dp * grow).toSp() }, lineHeight = with(density) { (22.dp * grow).toSp() })
    Box(Modifier.fillMaxWidth().background(Ink.paper).windowInsetsPadding(WindowInsets.statusBars).height(22.dp + 94.dp * grow)) {
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.dp, end = 64.dp, bottom = 4.dp)
                .press("$exact ${head.text}. How it is worked out") { m.open("working") }
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(70.dp * grow), contentAlignment = Alignment.BottomStart) {
                // A long number gets smaller instead of being cut off.
                // Baloo sets Latin figures low in its line, so the line is taller than the figures and the words below are pulled up.
                val style = Type.number.copy(fontSize = numberSize, lineHeight = numberSize * 1.22f)
                val wide = androidx.compose.ui.text.rememberTextMeasurer().measure(exact, style, maxLines = 1, softWrap = false).size.width
                val fit = (constraints.maxWidth / wide.toFloat().coerceAtLeast(1f)).coerceAtMost(1f)
                BasicText(rupees, style = style.copy(fontSize = numberSize * fit, lineHeight = numberSize * fit * 1.22f), maxLines = 1, softWrap = false)
            }
            AnimatedContent(head.text, Modifier.fillMaxWidth().height(22.dp * grow).graphicsLayer { translationY = -1.dp.toPx() }, transitionSpec = { (fadeIn(tween(220)) + slideInVertically { it / 3 }) togetherWith fadeOut(tween(90)) }, label = "under") { BasicText(it, style = underStyle, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(12.sp, underStyle.fontSize, 1.sp)) }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 34.dp).size(48.dp).press("Settings") { m.open("app-settings") }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(27.dp)) { gear(Ink.ink) }
        }
    }
}

private fun DrawScope.gear(color: Color) {
    val w = 2.2.dp.toPx()
    for (i in 0..2) {
        val y = size.height * (0.22f + 0.28f * i)
        val x = size.width * listOf(0.68f, 0.32f, 0.58f)[i]
        drawLine(color, Offset(size.width * .08f, y), Offset(size.width * .92f, y), w, StrokeCap.Round)
        drawCircle(Ink.paper, 3.6.dp.toPx(), Offset(x, y))
        drawCircle(color, 3.6.dp.toPx(), Offset(x, y), style = Stroke(w))
    }
}

/** The four tabs. They can be swiped, and the bar below follows the finger. */
@Composable
private fun Tabs(m: KereModel) {
    val pager = rememberPagerState(m.tab.ordinal) { Tab.entries.size }
    val scope = rememberCoroutineScope()
    val calm = LocalCalm.current
    LaunchedEffect(m.tab) { if (pager.targetPage != m.tab.ordinal) { if (calm) pager.scrollToPage(m.tab.ordinal) else pager.animateScrollToPage(m.tab.ordinal, animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)) } }
    LaunchedEffect(pager.settledPage) { if (!pager.isScrollInProgress && m.tab.ordinal != pager.settledPage) m.go(Tab.entries[pager.settledPage]) }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = m.panel == null, beyondViewportPageCount = 0, key = { it }) { i ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 124.dp)) { TabBody(m, Tab.entries[i]) }
        }
        NavBar(Modifier.align(Alignment.BottomCenter), at = pager.currentPage + pager.currentPageOffsetFraction, current = m.tab, onTab = { scope.launch { m.go(it) } }, onAdd = { m.show(Panel.Add) })
    }
}

/** The ink bar at the bottom. A swell of ink sits under the tab that is open and flows to the next one. */
@Composable
private fun NavBar(modifier: Modifier, at: Float, current: Tab, onTab: (Tab) -> Unit, onAdd: () -> Unit) {
    val slots = listOf(Tab.HOME, Tab.SPENDING, null, Tab.BILLS, Tab.PAYMENTS)
    fun slot(tabIndex: Float) = if (tabIndex <= 1f) tabIndex else if (tabIndex >= 2f) tabIndex + 1f else 1f + (tabIndex - 1f) * 2f
    Box(modifier.fillMaxWidth()) {
        Canvas(Modifier.matchParentSize()) {
            val top = 20.dp.toPx()
            val cell = size.width / 5
            val cx = cell * (slot(at) + 0.5f)
            val rise = 15.dp.toPx()
            val half = cell * 0.62f
            val p = Path().apply {
                moveTo(0f, top); lineTo(cx - half, top)
                cubicTo(cx - half * 0.45f, top, cx - half * 0.5f, top - rise, cx, top - rise)
                cubicTo(cx + half * 0.5f, top - rise, cx + half * 0.45f, top, cx + half, top)
                lineTo(size.width, top); lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(p, Ink.ink)
        }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp).windowInsetsPadding(WindowInsets.navigationBars).height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            for (tab in slots) {
                if (tab == null) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(60.dp, 56.dp).press("Add a payment", onClick = onAdd).background(Ink.red, RoundedCornerShape(52, 48, 54, 46)), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(24.dp)) {
                                val w = 2.8.dp.toPx()
                                drawLine(Ink.ink, Offset(size.width / 2, 2f), Offset(size.width / 2, size.height - 2f), w, StrokeCap.Round)
                                drawLine(Ink.ink, Offset(2f, size.height / 2), Offset(size.width - 2f, size.height / 2), w, StrokeCap.Round)
                            }
                        }
                    }
                } else {
                    val on = tab == current
                    val lift by animateFloatAsState(if (on) 1f else 0f, landing(), label = "lift")
                    Column(
                        Modifier.weight(1f).height(60.dp).press(tab.label, role = androidx.compose.ui.semantics.Role.Tab) { onTab(tab) }.semantics { selected = on },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Canvas(Modifier.size(25.dp).graphicsLayer { translationY = -7.dp.toPx() * lift; scaleX = 1f + 0.14f * lift; scaleY = 1f + 0.14f * lift }) { tabIcon(tab) }
                        // The bar has a fixed width for each name, so the names grow only a little with the phone's text size.
                        val navSize = with(androidx.compose.ui.platform.LocalDensity.current) { (Type.nav.fontSize.value.dp * fontScale.coerceAtMost(1.12f)).toSp() }
                        BasicText(tab.label, style = Type.nav.copy(fontSize = navSize), maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

private fun DrawScope.tabIcon(tab: Tab) {
    val s = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val u = size.width / 24f
    val c = Color.White
    when (tab) {
        Tab.HOME -> drawPath(Path().apply { moveTo(12 * u, 3 * u); cubicTo(16 * u, 8 * u, 18.5f * u, 11 * u, 18.5f * u, 14.5f * u); cubicTo(18.5f * u, 18.2f * u, 15.6f * u, 21 * u, 12 * u, 21 * u); cubicTo(8.4f * u, 21 * u, 5.5f * u, 18.2f * u, 5.5f * u, 14.5f * u); cubicTo(5.5f * u, 11 * u, 8 * u, 8 * u, 12 * u, 3 * u); close() }, c, style = s)
        Tab.SPENDING -> { drawCircle(c, 4.2f * u, Offset(8 * u, 15 * u), style = s); drawCircle(c, 2.8f * u, Offset(16.5f * u, 8 * u), style = s); drawCircle(c, 1.6f * u, Offset(17 * u, 17.5f * u), style = s) }
        Tab.BILLS -> { drawRoundRect(c, Offset(6 * u, 3.5f * u), androidx.compose.ui.geometry.Size(12 * u, 17 * u), androidx.compose.ui.geometry.CornerRadius(2.5f * u), style = s); drawLine(c, Offset(9.5f * u, 9 * u), Offset(14.5f * u, 9 * u), s.width, StrokeCap.Round); drawLine(c, Offset(9.5f * u, 13.5f * u), Offset(14.5f * u, 13.5f * u), s.width, StrokeCap.Round) }
        Tab.PAYMENTS -> for (i in 0..2) { val y = (6.5f + 5.5f * i) * u; drawCircle(c, 1.3f * u, Offset(5 * u, y)); drawLine(c, Offset(9.5f * u, y), Offset(20 * u, y), s.width, StrokeCap.Round) }
    }
}

/** The dark panel. It rises with a spring, and can be pulled down to close. */
@Composable
private fun PanelHost(m: KereModel) {
    val open = m.panel != null
    val rise by animateFloatAsState(if (open) 1f else 0f, if (LocalCalm.current) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.78f, stiffness = 260f), label = "panel")
    var last by remember { mutableStateOf<Panel?>(null) }
    if (m.panel != null) last = m.panel
    val pulled = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(open) { if (open) pulled.snapTo(0f) }
    if (rise <= 0.001f) return
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.001f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
    val panel = last ?: return
    Column(
        Modifier.fillMaxSize()
            .graphicsLayer { translationY = size.height * (1f - rise) + pulled.value }
            .background(Ink.ink, RoundedCornerShape(topStart = 30.dp, topEnd = 24.dp))
            .semantics { paneTitle = "Panel" }
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
    ) {
        OnInk {
            Box(
                Modifier.fillMaxWidth().height(22.dp).draggable(
                    rememberDraggableState { d -> scope.launch { pulled.snapTo((pulled.value + d).coerceAtLeast(0f)) } }, Orientation.Vertical,
                    onDragStopped = { v -> if (pulled.value > 120f || v > 900f) m.closePanel() else pulled.animateTo(0f, spring(dampingRatio = 0.7f)) },
                ),
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(42.dp, 5.dp).background(Color(0x66FFFFFF), RoundedCornerShape(3.dp))) }
            key(panel) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) { PanelBody(m, panel) } }
        }
    }
}

/** The heading of a panel, with Close at the right. */
@Composable
fun PanelTop(m: KereModel, title: String, close: String = "Close") {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        T(title, Type.title, Modifier.weight(1f).semantics { heading() }, maxLines = 2)
        LinkButton(close) { m.closePanel() }
    }
}

@Composable
private fun PageHost(m: KereModel) {
    val page = m.pages.lastOrNull()
    AnimatedContent(
        page, Modifier.fillMaxSize(),
        transitionSpec = {
            if (LocalCalmNow.calm) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else (fadeIn(tween(200)) + slideInVertically(spring(dampingRatio = 0.82f, stiffness = 320f)) { it / 14 }) togetherWith fadeOut(tween(140))
        },
        label = "page",
    ) { p ->
        if (p != null) Box(Modifier.fillMaxSize().background(Ink.paper).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }) {
            when {
                isSetupPage(p.id) -> SetupPage(m, p)
                isDailyPage(p.id) -> DailyPage(m, p)
                isMonthlyPage(p.id) -> MonthlyPage(m, p)
                else -> SettingsPage(m, p)
            }
        }
    }
    LocalCalmNow.calm = LocalCalm.current
}

/** The calm setting, readable from places that are not composable. */
internal object LocalCalmNow { var calm = false }

/**
 * The frame of a full page: Back, a title, a line under it, the scrolling body, and buttons that stay at the bottom.
 * [progress] from 0 to 1 draws the bar used by the steps of setup and upload.
 */
@Composable
fun PageFrame(
    m: KereModel, title: String, sub: String = "", progress: Float? = null, back: Boolean = true,
    foot: (@Composable ColumnScope.() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Ink.paper).windowInsetsPadding(systemBars.union(WindowInsets.ime))) {
        Box(Modifier.fillMaxWidth().heightIn(min = 76.dp)) {
            Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (back) Box(Modifier.size(48.dp).press("Back") { m.onBack() }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(27.dp)) {
                        val w = 2.4.dp.toPx()
                        drawLine(Ink.ink, Offset(size.width * .62f, size.height * .2f), Offset(size.width * .32f, size.height * .5f), w, StrokeCap.Round)
                        drawLine(Ink.ink, Offset(size.width * .32f, size.height * .5f), Offset(size.width * .62f, size.height * .8f), w, StrokeCap.Round)
                    }
                } else Box(Modifier.size(12.dp, 48.dp))
                Column(Modifier.weight(1f)) {
                    T(title, Type.title, Modifier.semantics { heading() })
                    if (sub.isNotEmpty()) T(sub, Type.label, color = Ink.soft)
                }
            }
            if (progress != null) {
                val w by animateFloatAsState(progress.coerceIn(0f, 1f), landing(), label = "progress")
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(w).height(4.dp).background(Ink.ink, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 36.dp), content = body)
        if (foot != null) Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = foot)
    }
}

/** The message at the bottom after a change, with Undo. It leaves after six seconds. */
@Composable
private fun ToastHost(m: KereModel) {
    val toast = m.toast
    LaunchedEffect(toast) { if (toast != null) { delay(6000); if (m.toast === toast) m.hideToast() } }
    val lift: Dp = if (m.panel != null || m.pages.isNotEmpty() || m.map != null) 14.dp else 98.dp
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            toast != null,
            enter = if (LocalCalm.current) fadeIn(tween(0)) else scaleIn(spring(dampingRatio = 0.55f, stiffness = 380f), initialScale = 0.6f) + fadeIn(tween(120)) + slideInVertically { it },
            exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.8f),
        ) {
            var last by remember { mutableStateOf(toast) }
            if (toast != null) last = toast
            val t = last ?: return@AnimatedVisibility
            Row(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = lift).fillMaxWidth().heightIn(min = 54.dp).background(Ink.toast, Poured).padding(start = 20.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BasicText(t.text, Modifier.weight(1f), Type.label.copy(color = Color.White, fontWeight = Type.under.fontWeight, lineHeight = 20.sp))
                if (t.before != null) Box(Modifier.press("Undo") { m.undo() }.heightIn(min = 48.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { BasicText("Undo", style = Type.link.copy(color = Ink.undo)) }
            }
        }
    }
}

/** Covers everything until the owner proves who they are. Shown only when the lock is turned on. */
@Composable
private fun LockScreen(m: KereModel) {
    fun ask() = m.device.unlock { ok -> if (ok) m.locked = false }
    LaunchedEffect(Unit) { ask() }
    Column(Modifier.fillMaxSize().background(Ink.paper).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }.windowInsetsPadding(systemBars).padding(20.dp), verticalArrangement = Arrangement.Center) {
        T("Kere is locked", Type.title)
        Hint("Use your fingerprint, face or phone PIN.")
        Gap(20.dp)
        MainButton("Unlock") { ask() }
    }
}

