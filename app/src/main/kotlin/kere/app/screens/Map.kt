package kere.app.screens

import androidx.compose.runtime.Composable
import kere.app.KereModel
import kere.app.MapAt
import kere.app.ui.PageFrame

@Composable fun MapScreen(m: KereModel, at: MapAt) { PageFrame(m, "Where you paid") {} }
