package com.kylecorry.trail_sense.shared.quickactions

import androidx.fragment.app.Fragment
import com.kylecorry.trail_sense.shared.QuickActionButton
import com.kylecorry.trail_sense.shared.views.QuickActionNone
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

class QuickActionFactory {

    fun create(
        id: Int,
        button: QuickActionButtonView,
        fragment: Fragment
    ): QuickActionButton {
        val quickAction = Tools.getQuickActions(fragment.requireContext()).firstOrNull { it.id == id }
        button.contentDescription = quickAction?.name
        return quickAction?.create?.invoke(button, fragment)
            ?: QuickActionNone(button, fragment)
    }

}
