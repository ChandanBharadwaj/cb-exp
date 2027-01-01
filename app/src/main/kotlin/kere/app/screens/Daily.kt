package kere.app.screens

import androidx.compose.runtime.Composable
import kere.app.KereModel
import kere.app.Page
import kere.app.ui.PageFrame

fun isDailyPage(id: String): Boolean = false

@Composable fun DailyPage(m: KereModel, page: Page) { PageFrame(m, page.id) {} }
