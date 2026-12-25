package com.kylecorry.trail_sense.test_utils.views

import androidx.annotation.IdRes
import androidx.test.uiautomator.By
import com.kylecorry.trail_sense.test_utils.AutomationLibrary
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.byResId
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

fun quickAction(quickActionId: Int, @IdRes containerRes: Int? = null, index: Int = 0): TestView {
    var selector = By.desc(quickActionName(quickActionId))
    if (containerRes != null) {
        selector =
            selector.hasAncestor(byResId(containerRes, packageName = AutomationLibrary.packageName))
    }
    return view(selector, index)
}

fun quickActionName(quickActionId: Int): String {
    return Tools.getQuickActions(TestUtils.context).first { it.id == quickActionId }.name
}
