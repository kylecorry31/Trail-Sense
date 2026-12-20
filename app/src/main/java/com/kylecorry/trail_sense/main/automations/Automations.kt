package com.kylecorry.trail_sense.main.automations

import android.content.Context
import android.os.Bundle
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.automations.Automation
import com.kylecorry.trail_sense.shared.automations.AutomationRepo
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tool
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

class Automations private constructor(private val context: Context, tools: List<Tool>) {

    private val actions = tools.flatMap { it.actions }.associateBy { it.id }
    private val listeners = mutableMapOf<String, suspend (Bundle) -> Unit>()
    private val queue = Channel<Pair<String, Bundle>>(Channel.BUFFERED)

    private var actionsByBroadcast = emptyMap<String, List<ToolAction>>()

    init {
        val broadcasts = tools.flatMap { it.broadcasts }.map { it.id }.toSet()
        setSubscriptions(broadcasts)
    }

    private fun start(): Job = scope.launch {
        val updates = getAppService<AutomationRepo>().getAll().produceIn(this)
        try {
            update(updates.receive())
            while (isActive) {
                select<Unit> {
                    updates.onReceive { update(it) }
                    queue.onReceive { (broadcast, data) -> dispatch(broadcast, data) }
                }
            }
        } finally {
            setSubscriptions(emptySet())
        }
    }

    private fun update(rules: Set<Automation>) {
        actionsByBroadcast = rules.filter { it.action in actions }
            .groupBy({ it.broadcast }, { actions.getValue(it.action) })
        setSubscriptions(actionsByBroadcast.keys)
    }

    private fun setSubscriptions(broadcasts: Set<String>) {
        for (id in listeners.keys - broadcasts) {
            Tools.unsubscribe(id, listeners.remove(id) ?: continue)
        }
        for (id in broadcasts - listeners.keys) {
            val listener: suspend (Bundle) -> Unit = { data -> queue.send(id to Bundle(data)) }
            listeners[id] = listener
            Tools.subscribe(id, listener)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun dispatch(broadcast: String, data: Bundle) {
        for (action in actionsByBroadcast[broadcast].orEmpty()) {
            try {
                if (!action.isEnabled(context)) continue
                val params = Bundle(data).apply { putBoolean(Automation.PARAM_AUTOMATED, true) }
                action.action.onReceive(context, params)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                getAppService<Logger>().error("Automations", "Failed to run ${action.id} for $broadcast", e)
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(Dispatchers.Default)

        fun setup(context: Context, tools: List<Tool>): Job = Automations(context, tools).start()
    }
}
