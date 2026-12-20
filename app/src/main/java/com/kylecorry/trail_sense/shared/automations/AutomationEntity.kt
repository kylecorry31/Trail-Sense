package com.kylecorry.trail_sense.shared.automations

import androidx.room.Entity

@Entity(tableName = "automations", primaryKeys = ["broadcast", "action"])
data class AutomationEntity(val broadcast: String, val action: String) {
    fun toAutomation() = Automation(broadcast, action)

    companion object {
        fun from(automation: Automation) = AutomationEntity(automation.broadcast, automation.action)
    }
}
