package com.kylecorry.trail_sense.tools.whitenoise.infrastructure

import com.kylecorry.trail_sense.shared.data.Identifiable

enum class SleepSound(override val id: Long) : Identifiable {
    WhiteNoise(1),
    PinkNoise(2),
    BrownNoise(3),
    Crickets(4),
    OceanWaves(6),
    Fan(7),
    Campfire(8),
    Rain(9),
    Thunder(10),
    LowInsects(11),
    HighInsects(12),
    Katydids(13),
    Wind(14),
    Stream(15)
}
