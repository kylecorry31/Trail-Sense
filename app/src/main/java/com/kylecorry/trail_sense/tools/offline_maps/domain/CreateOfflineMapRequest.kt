package com.kylecorry.trail_sense.tools.offline_maps.domain

import android.net.Uri

data class CreateOfflineMapRequest(
    val uri: Uri,
    val name: String,
    val parentId: Long? = null
)
