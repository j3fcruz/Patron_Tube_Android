package com.patronhubdevs.tube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.patronhubdevs.tube.AppContainer

val LocalAppContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

/** Picture-in-picture bridge between MainActivity and the independent player screen. */
class PipController {
    /** True only while the INDEPENDENT (Media3) player is visible with video. Never for YouTube. */
    @Volatile var eligible: Boolean = false
    val inPip: MutableState<Boolean> = mutableStateOf(false)
    var enterNow: (() -> Unit)? = null
}

val LocalPip = staticCompositionLocalOf { PipController() }

@Composable
inline fun <reified VM : ViewModel> tubeViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = LocalAppContainer.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}
