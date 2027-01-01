package com.kylecorry.trail_sense.shared.map_layers.tiles

import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test

/**
 * The queue which decides which map tile to load next.
 * Generated: random sequences of operations. After each one the queue is compared to a model.
 */
class LazyPriorityQueuePropertyTest {

    // An item whose priority can change while it is queued. Lower numbers come first.
    private class Item(var priority: Int)

    // The things done to the queue. Dequeue asks for up to "count" items.
    private sealed interface Operation {
        data class Enqueue(val priority: Int) : Operation
        data class Dequeue(val count: Int) : Operation
        data class Reprioritize(val index: Int, val priority: Int) : Operation
        data object Clear : Operation
    }

    // Enqueues are the most common, so the queue has something in it
    private fun anyOperation() = anyWeighted(
        3 to anyValue { Operation.Enqueue(anyInt(0, 10).value) },
        2 to anyValue { Operation.Dequeue(anyInt(0, 5).value) },
        2 to anyValue { Operation.Reprioritize(anyInt(0, 20).value, anyInt(0, 10).value) },
        1 to anyOf(Operation.Clear)
    )

    // The model is a plain list of what should be queued.
    // Items with equal priority may come out in either order, so only priorities are compared.
    @Test
    fun `items are dequeued lowest priority first`() {
        checkThat(system { LazyPriorityQueue<Item>(1, compareBy { it.priority }) })
            .behavesLike { mutableListOf<Item>() }
            .underRandomOperations(anyOperation())
            .whenApplying { model, queue, operation ->
                when (operation) {
                    is Operation.Enqueue -> {
                        val item = Item(operation.priority)
                        model.add(item)
                        queue.enqueue(item)
                        queue.count() == model.size
                    }

                    is Operation.Dequeue -> {
                        val expected = model.map { it.priority }.sorted().take(operation.count)
                        val dequeued = queue.dequeue(operation.count)
                        dequeued.forEach { model.remove(it) }
                        dequeued.map { it.priority } == expected
                    }

                    is Operation.Reprioritize -> {
                        model.getOrNull(operation.index)?.priority = operation.priority
                        queue.recalculatePriorities()
                        true
                    }

                    Operation.Clear -> {
                        model.clear()
                        queue.clear()
                        queue.count() == 0
                    }
                }
            }
    }
}
