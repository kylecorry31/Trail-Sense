package com.kylecorry.trail_sense.shared.extensions

import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

sealed interface Loaded<out T> {
    data object Loading : Loaded<Nothing>

    /**
     * @param isOutdated true if the inputs changed and the new value is still loading
     */
    data class Ready<T>(val value: T, val isOutdated: Boolean = false) : Loaded<T>
}

fun <T> Loaded<T>.freshValueOrNull(): T? {
    return (this as? Loaded.Ready)?.takeUnless { it.isOutdated }?.value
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

/**
 * Like [useLoaded], but finishes loading and then skips to the latest [values] instead of cancelling. Use it when they
 * change faster than they load, such as while dragging.
 */
fun <T> ReactiveComponent.useConflatedLoaded(
    vararg values: Any?,
    load: suspend CoroutineScope.() -> T
): Loaded<T> {
    val inputs = values.toList()
    val (loaded, setLoaded) = useState<Pair<List<Any?>, T>?>(null)
    val loadedInputs = useRef<List<Any?>?>(null)
    val requests = useMemo { MutableStateFlow(inputs to load) }

    useEffect(requests, *values) { requests.value = inputs to load }
    useBackgroundEffect(requests) {
        requests.collect { (inputs, load) ->
            // WHY: Collecting starts over with the last request when the screen resumes
            if (inputs != loadedInputs.current) {
                setLoaded(inputs to load())
                loadedInputs.current = inputs
            }
        }
    }

    loaded ?: return Loaded.Loading
    return Loaded.Ready(loaded.second, isOutdated = loaded.first != inputs)
}
