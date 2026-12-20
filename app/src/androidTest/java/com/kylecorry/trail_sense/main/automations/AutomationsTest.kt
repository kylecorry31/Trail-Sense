package com.kylecorry.trail_sense.main.automations

import android.os.Bundle
import com.kylecorry.trail_sense.shared.automations.Automation
import com.kylecorry.trail_sense.shared.automations.AutomationRepo
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.tools.tools.infrastructure.Action
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tool
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolBroadcast
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolCategory
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomationsTest {

    @Test
    fun earlyBroadcastRunsOnceAfterRulesLoad() = runBlocking {
        val rule = Automation("test-start", "test-action")
        val calls = Channel<Bundle>(Channel.UNLIMITED)
        val other = Channel<Int>(Channel.UNLIMITED)
        val listener: suspend (Bundle) -> Unit = { other.send(it.getInt("value")) }
        val tool = Tool(
            0, "Test", 0, 0, ToolCategory.Other,
            broadcasts = listOf(ToolBroadcast(rule.broadcast, "Start")),
            actions = listOf(ToolAction(rule.action, "Action", Action { _, data -> calls.send(data) }))
        )
        val repo = AutomationRepo.getInstance()
        repo.setEnabled(rule, true)
        val job = Automations.setup(TestUtils.context, listOf(tool))
        Tools.subscribe(rule.broadcast, listener)
        try {
            withTimeout(5000) {
                Tools.broadcast(rule.broadcast, Bundle().apply { putInt("value", 1) })
                assertEquals(1, other.receive())
                val early = calls.receive()
                assertTrue(early.getBoolean(Automation.PARAM_AUTOMATED))
                assertEquals(1, early.getInt("value"))

                Tools.broadcast(rule.broadcast, Bundle().apply { putInt("value", 2) })
                assertEquals(2, calls.receive().getInt("value"))
                assertEquals(2, other.receive())
            }
        } finally {
            Tools.unsubscribe(rule.broadcast, listener)
            job.cancelAndJoin()
            repo.setEnabled(rule, false)
        }
    }

    @Test
    fun failedActionDoesNotPreventOtherActionsOrLaterBroadcasts() = runBlocking {
        val broadcast = "test-failure"
        val calls = Channel<String>(Channel.UNLIMITED)
        val broken = ToolAction("broken", "Broken", Action { _, _ ->
            calls.send("broken")
            error("Test action failed")
        })
        val working = ToolAction("working", "Working", Action { _, _ -> calls.send("working") })
        val tool = Tool(
            0, "Test", 0, 0, ToolCategory.Other,
            broadcasts = listOf(ToolBroadcast(broadcast, "Test")),
            actions = listOf(broken, working)
        )
        val repo = AutomationRepo.getInstance()
        val rules = listOf(Automation(broadcast, broken.id), Automation(broadcast, working.id))
        rules.forEach { repo.setEnabled(it, true) }
        val job = Automations.setup(TestUtils.context, listOf(tool))
        try {
            withTimeout(5000) {
                repeat(2) {
                    Tools.broadcast(broadcast)
                    assertEquals(setOf("broken", "working"), setOf(calls.receive(), calls.receive()))
                }
            }
        } finally {
            job.cancelAndJoin()
            rules.forEach { repo.setEnabled(it, false) }
        }
    }

    @Test
    fun changingTriggerOnlyReplacesRulesForThatList() = runBlocking {
        val repo = AutomationRepo.getInstance()
        val existing = repo.getAll().first()
        val first = Automation("first", "start")
        val second = Automation("second", "start")
        val independent = Automation("first", "stop")
        val options = listOf(first, second)
        try {
            repo.setEnabled(independent, true)
            repo.setSelection(options, first)
            repo.setSelection(options, second)
            assertEquals(existing + second + independent, repo.getAll().first())

            repo.setSelection(options, null)
            assertEquals(existing + independent, repo.getAll().first())
        } finally {
            repo.setSelection(options, null)
            repo.setEnabled(independent, false)
        }
    }
}
