package kere.app.screens

import androidx.compose.runtime.Composable
import kere.app.KereModel
import kere.app.Tab
import kere.app.ui.Head
import kere.app.ui.Hint

fun head(m: KereModel): Head = Head(m.month.roomPaise, "left")

@Composable fun TabBody(m: KereModel, tab: Tab) { Hint(tab.label) }
