package kere.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun KereApp(model: MoneyModel) {
    BackHandler(enabled = model.sheet != null || model.tab != Tab.HOME) {
        if (model.sheet != null) model.sheet = null else model.tab = Tab.HOME
    }
    val colours = LocalColours.current
    Box(Modifier.fillMaxSize().background(colours.ground)) {
        // A screen reader must not reach behind an open sheet.
        Column(Modifier.fillMaxSize().then(if (model.sheet != null) Modifier.clearAndSetSemantics { } else Modifier)) {
            val top by animateColorAsState(if (model.tab == Tab.HOME) model.month.standing.ground else colours.ground, tween(200), label = "top")
            StatusBarGround(top)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                Crossfade(model.tab, Modifier.fillMaxSize(), tween(160), label = "tab") { tab ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                            when (tab) {
                                Tab.HOME -> HomeScreen(model)
                                Tab.SPENDING -> SpendingScreen(model)
                                Tab.BILLS -> BillsScreen(model)
                                Tab.PAYMENTS -> PaymentsScreen(model)
                            }
                        }
                    }
                }
                NoticeBar(model)
            }
            TabBar(model)
        }
        SheetLayer(model)
    }
}

@Composable
private fun TabBar(model: MoneyModel) {
    val colours = LocalColours.current
    Column(Modifier.fillMaxWidth().background(colours.ground)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colours.line))
        // Labels here stop growing at 130%, as they do in Android's own tab bars.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().height(68.dp), verticalAlignment = Alignment.CenterVertically) {
                TabButton(Tab.HOME, Glyph.HOME, model, Modifier.weight(1f))
                TabButton(Tab.SPENDING, Glyph.SPENDING, model, Modifier.weight(1f))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(colours.ink)
                            .clickable(role = Role.Button) { model.sheet = Sheet.AddPayment }
                            .semantics { contentDescription = "Add a payment" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Glyph.PLUS, colours.onInk, weight = 2.4f) }
                }
                TabButton(Tab.BILLS, Glyph.BILLS, model, Modifier.weight(1f))
                TabButton(Tab.PAYMENTS, Glyph.PAYMENTS, model, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TabButton(tab: Tab, glyph: Glyph, model: MoneyModel, modifier: Modifier) {
    val current = model.tab == tab
    val colour = if (current) LocalColours.current.ink else LocalColours.current.soft
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).selectable(current, role = Role.Tab) { model.tab = tab }.heightIn(min = 60.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(glyph, colour, weight = if (current) 2.6f else 1.8f)
        Words(tab.label, Type.tiny, Modifier.padding(top = 3.dp), colour, maxLines = 1)
    }
}

/** Says what just changed and offers to undo it. */
@Composable
private fun NoticeBar(model: MoneyModel) {
    val notice = model.notice
    var shown by remember { mutableStateOf(notice) }
    if (notice != null) shown = notice
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(6_000)
            model.notice = null
        }
    }
    AnimatedVisibility(notice != null, enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { it / 2 }, exit = fadeOut(tween(160))) {
        val now = shown ?: return@AnimatedVisibility
        val colours = LocalColours.current
        Row(
            Modifier.padding(12.dp).widthIn(max = 560.dp).fillMaxWidth().background(colours.ink, RoundedCornerShape(16.dp))
                .padding(start = 18.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Words(now.text, Type.small, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, colours.onInk)
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { now.undo() }.heightIn(min = 48.dp).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Words("Undo", Type.strong, colour = colours.onInk) }
        }
    }
}
