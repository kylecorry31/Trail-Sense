package com.kylecorry.trail_sense.shared.andromeda_temp

import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.checkThat
import org.junit.jupiter.api.Test

/** Lower bounds in sorted arrays and monotone predicates, including empty inputs. */
class BinarySearchPropertyTest {

    // A small range makes repeated values common. Fractional targets can fall between them.
    private fun anyValues() = anyList(anyInt(-5, 5), 0..50)

    @Test
    fun `the lower bound skips exactly the values below the target`() {
        checkThat(anyPair(anyValues(), anyDouble(-6.0, 6.0))).satisfies { values, target ->
            val sorted = values.sorted().map { it.toDouble() }.toDoubleArray()
            BinarySearch.firstIndexAtOrAbove(sorted, target) == values.count { it < target }
        }
    }

    // No array is allocated, so even counts near the integer limit are cheap to check.
    @Test
    fun `the first true index is the threshold capped at the length`() {
        checkThat(anyPair(anyInt(min = 0), anyInt(min = 0))).satisfies { count, threshold ->
            BinarySearch.firstIndex(count) { it >= threshold } == minOf(count, threshold)
        }
    }
}
