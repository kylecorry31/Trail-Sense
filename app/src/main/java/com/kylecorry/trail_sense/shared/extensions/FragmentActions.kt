package com.kylecorry.trail_sense.shared.extensions

import android.view.View
import androidx.fragment.app.Fragment
import com.kylecorry.andromeda.alerts.CoroutineAlerts
import com.kylecorry.andromeda.core.coroutines.BackgroundMinimumState
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.pickers.CoroutinePickers
import com.kylecorry.andromeda.pickers.MenuItem
import com.kylecorry.andromeda.pickers.Pickers
import kotlinx.coroutines.CoroutineScope

/**
 * Runs an action that keeps going if the user leaves the app and is only cancelled when the fragment is destroyed.
 * Navigation is ignored while the app is in the background, so wrap it in withResumed.
 */
fun Fragment.launchAction(action: suspend CoroutineScope.() -> Unit) {
    inBackground(BackgroundMinimumState.Created, block = action)
}

suspend fun Fragment.confirm(title: String, message: String? = null): Boolean {
    val cancelled = CoroutineAlerts.dialog(requireContext(), title, message)
    return !cancelled
}

/**
 * @return the text, or null if the user cancelled
 */
suspend fun Fragment.askForText(title: String, hint: String, default: String? = null): String? {
    return CoroutinePickers.text(requireContext(), title, default = default, hint = hint)
}

fun Fragment.showMenu(anchor: View, vararg items: Pair<Int, () -> Unit>?) {
    Pickers.menu(
        anchor,
        items.filterNotNull().map { (title, action) ->
            MenuItem(getString(title)) {
                action()
                true
            }
        }
    )
}
