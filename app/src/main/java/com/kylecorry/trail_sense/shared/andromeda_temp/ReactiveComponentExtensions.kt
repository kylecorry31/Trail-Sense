package com.kylecorry.trail_sense.shared.andromeda_temp

import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import kotlinx.coroutines.CoroutineScope

/**
 * A background memo which never returns a stale value
 * @return the value for the current [values], or null while it is loading
 */
fun <T> ReactiveComponent.useFreshBackgroundMemo(
    vararg values: Any?,
    block: suspend CoroutineScope.() -> T
): T? {
    val currentValues = values.toList()
    val loaded = useBackgroundMemo(*values, cancelWhenRerun = true) {
        currentValues to block()
    }
    return loaded?.takeIf { it.first == currentValues }?.second
}
