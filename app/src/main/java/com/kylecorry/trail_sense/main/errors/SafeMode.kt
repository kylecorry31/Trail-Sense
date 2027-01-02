package com.kylecorry.trail_sense.main.errors

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.core.content.getSystemService
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.debugging.isDebug
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem

object SafeMode {

    fun initialize(context: Context) {
        val preferences = PreferencesSubsystem.getInstance(context).preferences

        val lastStartTime = preferences.getLong("cache_last_start_time") ?: 0L
        val lastMinus1StartTime = preferences.getLong("cache_last_minus_1_start_time") ?: 0L
        val now = System.currentTimeMillis()
        preferences.putLong("cache_last_start_time", now)
        preferences.putLong("cache_last_minus_1_start_time", lastStartTime)

        val enterSafeMode = shouldEnterSafeMode(now, lastStartTime, lastMinus1StartTime) {
            wasOnlyClosedByUser(context, lastMinus1StartTime)
        }
        if (enterSafeMode) {
            getAppService<Logger>().warn(TAG, "App restarted twice within ${RESTART_CRASH_THRESHOLD_MILLIS / 1000}s, entering safe mode")
            safeModeEndTime = now + SAFE_MODE_DURATION_MILLIS
        } else {
            safeModeEndTime = 0L
        }
    }

    internal fun shouldEnterSafeMode(
        now: Long,
        lastStart: Long,
        previousStart: Long,
        wasOnlyClosedByUser: () -> Boolean
    ): Boolean {
        return now - lastStart in 0L..RESTART_CRASH_THRESHOLD_MILLIS &&
            lastStart - previousStart in 0L..RESTART_CRASH_THRESHOLD_MILLIS &&
            !wasOnlyClosedByUser()
    }

    private fun wasOnlyClosedByUser(context: Context, since: Long): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return runCatching {
            val manager = context.getSystemService<ActivityManager>() ?: return false
            val exits = manager.getHistoricalProcessExitReasons(context.packageName, 0, 0)
                .filter { it.processName == context.packageName && it.timestamp >= since }
                .map { it.reason to it.description }
            isOnlyClosedByUser(exits)
        }.getOrDefault(false)
    }

    internal fun isOnlyClosedByUser(exits: List<Pair<Int, String?>>): Boolean {
        return exits.any { (reason, description) -> isUserExit(reason, description) } &&
            exits.none { (reason, _) -> isFailure(reason) }
    }

    private fun isUserExit(reason: Int, description: String?): Boolean {
        // WHY: Xiaomi reports swiping the app away as REASON_OTHER.
        return reason == ApplicationExitInfo.REASON_USER_REQUESTED ||
            (reason == ApplicationExitInfo.REASON_OTHER && description == "SwipeUpClean")
    }

    private fun isFailure(reason: Int): Boolean {
        return reason == ApplicationExitInfo.REASON_CRASH ||
            reason == ApplicationExitInfo.REASON_CRASH_NATIVE ||
            reason == ApplicationExitInfo.REASON_ANR
    }

    private const val TAG = "SafeMode"
    private const val RESTART_CRASH_THRESHOLD_MILLIS = 30_000L
    private const val SAFE_MODE_DURATION_MILLIS = 20 * 1000
    private var safeModeEndTime: Long = 0L

    fun isEnabled(): Boolean {
        return !isDebug() && safeModeEndTime > 0 && System.currentTimeMillis() < safeModeEndTime
    }

}
