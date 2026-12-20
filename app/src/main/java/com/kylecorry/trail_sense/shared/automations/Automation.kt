package com.kylecorry.trail_sense.shared.automations

data class Automation(val broadcast: String, val action: String) {
    companion object {
        const val PARAM_AUTOMATED = "automated"
    }
}
