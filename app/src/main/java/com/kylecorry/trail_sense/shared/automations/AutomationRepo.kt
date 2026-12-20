package com.kylecorry.trail_sense.shared.automations

import com.kylecorry.trail_sense.main.automations.PowerSavingModeAutomation
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class AutomationRepo private constructor(private val dao: AutomationDao) {

    private val powerSaving = PowerSavingModeAutomation.getAll(getAppService())

    fun getAll(): Flow<Set<Automation>> = combine(dao.getAll(), powerSaving) { rows, defaults ->
        buildSet {
            rows.mapTo(this) { it.toAutomation() }
            addAll(defaults)
        }
    }

    suspend fun enableAll(automations: List<Automation>) {
        dao.upsert(automations.map(AutomationEntity::from))
    }

    suspend fun setEnabled(automation: Automation, enabled: Boolean) {
        setSelection(listOf(automation), automation.takeIf { enabled })
    }

    suspend fun setSelection(options: List<Automation>, selected: Automation?) {
        require(selected == null || selected in options)
        dao.setSelection(options.map(AutomationEntity::from), selected?.let(AutomationEntity::from))
    }

    companion object {
        private val repo by lazy { AutomationRepo(getAppService<AppDatabase>().automationDao()) }

        fun getInstance(): AutomationRepo = repo
    }
}
