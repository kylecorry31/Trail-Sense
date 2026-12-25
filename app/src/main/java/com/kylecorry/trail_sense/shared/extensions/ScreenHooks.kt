package com.kylecorry.trail_sense.shared.extensions

import android.view.View
import androidx.viewbinding.ViewBinding
import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.andromeda.fragments.useClickCallback
import com.kylecorry.luna.hooks.Ref
import com.kylecorry.luna.topics.ITopic
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import kotlinx.coroutines.flow.onStart

fun <T : ViewBinding> ReactiveComponent.useBinding(bind: (View) -> T): T {
    val root = useRootView()
    return useMemo(root) { bind(root) }
}

/**
 * @param render draws [state]. A listener set here can only read [state], setters, and refs, so use [useClick] for clicks.
 */
fun <T> ReactiveComponent.useRender(state: T, render: (T) -> Unit) {
    useEffect(useRootView(), state) { render(state) }
}

/**
 * @return a ref to the value from the most recent update, for listeners that are only set once
 */
fun <T> ReactiveComponent.useLatest(value: T): Ref<T> {
    val latest = useRef(value)
    latest.current = value
    return latest
}

/**
 * @param onClick can read any value in update() without listing it, since the newest version always runs
 */
fun ReactiveComponent.useClick(view: View, onClick: () -> Unit) {
    val latest = useLatest(onClick)
    useClickCallback(view) { latest.current() }
}

/**
 * @param value passed to [onClick]. Clicks are ignored while it is null, such as when it is still loading.
 */
fun <T : Any> ReactiveComponent.useClick(view: View, value: T?, onClick: (T) -> Unit) {
    useClick(view) { value?.let(onClick) }
}

/**
 * Renders each reading of a fast sensor without updating the rest of the screen
 */
fun <T : ITopic> ReactiveComponent.useRenderTopic(topic: T, render: (T) -> Unit) {
    useBackgroundEffect(useRootView(), topic, repeat = true, cancelWhenRerun = true) {
        render(topic)
        topic.flow.collect { render(topic) }
    }
}

/**
 * Reads the settings again when any setting changes and when the screen resumes
 */
fun <T> ReactiveComponent.useSettings(read: UserPreferences.() -> T): T {
    val prefs = useService<UserPreferences>()
    val preferences = useService<PreferencesSubsystem>().preferences
    val (settings, setSettings) = useState(useMemo(prefs) { prefs.read() })
    useBackgroundEffect(prefs, preferences, repeat = true) {
        preferences.onChange.flow
            .onStart { setSettings(prefs.read()) }
            .collect { setSettings(prefs.read()) }
    }
    return settings
}
