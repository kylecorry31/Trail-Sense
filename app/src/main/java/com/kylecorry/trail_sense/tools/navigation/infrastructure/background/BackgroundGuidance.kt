package com.kylecorry.trail_sense.tools.navigation.infrastructure.background

data class BackgroundGuidance(
    val title: String,
    val text: String,
    val status: String? = null,
    val progress: Float? = null
)
