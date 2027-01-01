package com.kylecorry.trail_sense.shared.map_layers.preferences.ui

import androidx.fragment.app.Fragment
import com.kylecorry.andromeda.core.tryOrNothing
import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.core.ui.useCallback
import com.kylecorry.trail_sense.shared.extensions.usePauseEffect

fun <T> T.useMapLayersSheet(
    mapId: String,
    onShow: () -> Unit,
    onDismiss: () -> Unit
): () -> Unit where T : Fragment, T : ReactiveComponent {
    val sheet = useMemo(mapId) { MapLayersBottomSheet(mapId) }

    val onShowRef = useRef(onShow)
    val onDismissRef = useRef(onDismiss)
    onShowRef.current = onShow
    onDismissRef.current = onDismiss

    usePauseEffect(sheet) {
        tryOrNothing {
            sheet.setOnDismissListener(null)
            sheet.dismiss()
        }
    }

    return useCallback<Unit>(sheet) {
        if (!sheet.isAdded) {
            onShowRef.current()
            sheet.setOnDismissListener { onDismissRef.current() }
            // WHY: show() adds the sheet later, so a second request made before then would add it twice and crash
            sheet.showNow(requireActivity().supportFragmentManager, sheet.javaClass.name)
        }
    }
}
