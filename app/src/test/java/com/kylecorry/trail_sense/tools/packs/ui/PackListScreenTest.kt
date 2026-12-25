package com.kylecorry.trail_sense.tools.packs.ui

import com.kylecorry.trail_sense.tools.packs.domain.Pack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PackListScreenTest {

    @Test
    fun loadingIsNotEmpty() {
        assertEquals(PackListScreen.Loading, PackListScreen.from(null))
        assertEquals(PackListScreen.Ready(emptyList()), PackListScreen.from(emptyList()))
    }

    @Test
    fun showsTheNewestPacksFirst() {
        val old = Pack(1, "B")
        val new = Pack(2, "A")

        assertEquals(PackListScreen.Ready(listOf(new, old)), PackListScreen.from(listOf(old, new)))
    }
}
