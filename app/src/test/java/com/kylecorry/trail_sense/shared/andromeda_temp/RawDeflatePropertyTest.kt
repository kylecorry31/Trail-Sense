package com.kylecorry.trail_sense.shared.andromeda_temp

import com.kylecorry.lynx.anyByte
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import org.junit.jupiter.api.Test

/** Round trips for nonempty geopoint blocks with both random and repeating bytes. */
class RawDeflatePropertyTest {

    // Small random payloads and repeated patterns spanning the inflater's 8 KiB buffer.
    private fun anyBlock() = anyValue {
        val pattern = anyList(anyByte(), 1..256).value
        val size = anyOf(pattern.size, 8191, 8192, 8193, 16384).value
        ByteArray(size) { pattern[it % pattern.size] }
    }

    @Test
    fun `inflating a compressed block restores every byte`() {
        checkThat(anyBlock()).satisfies { block ->
            val compressed = deflate(block)
            RawDeflate.inflate(compressed, block.size).contentEquals(block)
        }
    }
}
