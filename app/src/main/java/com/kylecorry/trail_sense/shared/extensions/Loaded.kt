package com.kylecorry.trail_sense.shared.extensions

import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import kotlinx.coroutines.CoroutineScope

sealed interface Loaded<out T> {
    data object Loading : Loaded<Nothing>

    /**
     * @param isOutdated true if the inputs changed and the new value is still loading
     */
    data class Ready<T>(val value: T, val isOutdated: Boolean = false) : Loaded<T>
}

fun <T> ReactiveComponent.useLoaded(
    vararg values: Any?,
    load: suspend CoroutineScope.() -> T
): Loaded<T> {
    val inputs = values.toList()
    val loaded = useBackgroundMemo(*values, cancelWhenRerun = true) { inputs to load() }
        ?: return Loaded.Loading
    return Loaded.Ready(loaded.second, isOutdated = loaded.first != inputs)
}
