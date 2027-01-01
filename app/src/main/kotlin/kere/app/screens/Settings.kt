package kere.app.screens

import androidx.compose.runtime.Composable
import kere.app.KereModel
import kere.app.Page
import kere.app.ui.PageFrame

@Composable fun SettingsPage(m: KereModel, page: Page) { PageFrame(m, page.id) {} }
