package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.photo_maps.persistence

import androidx.room.Embedded

data class GroupedPhotoMapEntity(
    val groupId: Long,
    @Embedded val map: PhotoMapEntity
)
