package com.kylecorry.trail_sense.shared.text

fun String.unslugify(): String {
    return replace(Regex("[-_\\s]+"), " ")
        .trim()
        .replaceFirstChar { it.uppercase() }
}
