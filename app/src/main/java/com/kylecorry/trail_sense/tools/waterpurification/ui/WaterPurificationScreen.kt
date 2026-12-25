package com.kylecorry.trail_sense.tools.waterpurification.ui

import com.kylecorry.trail_sense.shared.extensions.Loaded
import java.time.Duration
import java.time.Instant

enum class BoilTimeSelection {
    Auto,
    LowAltitude,
    HighAltitude
}

sealed interface WaterPurificationScreen {
    data object Loading : WaterPurificationScreen
    data class Ready(val boilTime: Duration) : WaterPurificationScreen
    data class Running(val secondsLeft: Long) : WaterPurificationScreen

    companion object {
        fun from(now: Instant, timerEnd: Instant?, boilTime: Loaded<Duration>): WaterPurificationScreen {
            val timeLeft = timerEnd?.let { Duration.between(now, it) } ?: Duration.ZERO
            return when {
                timeLeft > Duration.ZERO -> Running(timeLeft.seconds)
                boilTime is Loaded.Ready && !boilTime.isOutdated -> Ready(boilTime.value)
                else -> Loading
            }
        }
    }
}
