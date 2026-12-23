package com.kylecorry.trail_sense.test_utils

/**
 * The tool isn't opened before the test, so the test must call relaunchTool if it needs the UI.
 */
@Target(AnnotationTarget.FUNCTION)
annotation class ManualLaunch
