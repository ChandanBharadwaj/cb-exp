package kere.app.screens

import androidx.compose.runtime.Composable
import kere.app.KereModel
import kere.app.Page
import kere.app.ui.PageFrame

fun isMonthlyPage(id: String): Boolean = false

@Composable fun MonthlyPage(m: KereModel, page: Page) { PageFrame(m, page.id) {} }
