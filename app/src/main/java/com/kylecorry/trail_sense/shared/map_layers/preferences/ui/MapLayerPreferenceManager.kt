package com.kylecorry.trail_sense.shared.map_layers.preferences.ui

import android.content.Context
import androidx.core.text.buildSpannedString
import androidx.core.text.color
import androidx.core.text.scale
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.markdown.MarkdownService
import com.kylecorry.andromeda.pickers.Pickers
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.DefaultMapLayerDefinitions
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerDefinition
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.MapLayerPreferenceRepo
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.getFullDependencyPreferenceKey
import com.kylecorry.trail_sense.shared.map_layers.preferences.repo.getFullPreferenceKey
import com.kylecorry.trail_sense.shared.map_layers.preferences.ui.converters.MapLayerViewPreferenceConverterFactory
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.tools.map.MapToolRegistration
import com.kylecorry.trail_sense.tools.navigation.NavigationToolRegistration
import com.kylecorry.trail_sense.tools.offline_maps.OfflineMapsToolRegistration

class MapLayerPreferenceManager(
    private val mapId: String,
    private val layers: List<MapLayerDefinition>,
    private val alwaysEnabledLayerIds: List<String>
) {

    private val prefs = DependencyRegistry.get<PreferencesSubsystem>().preferences
    private val markdown = DependencyRegistry.get<MarkdownService>()
    private val repo = DependencyRegistry.get<MapLayerPreferenceRepo>()

    private val expanded = mutableSetOf<String>()

    var onScrollToTop: (() -> Unit)? = null
    var onLayerDropped: ((LayerHeaderPreference, Int) -> Unit)? = null

    fun populatePreferences(screen: PreferenceScreen, context: Context): List<LayerHeaderPreference> {
        val selectedLayers = repo.getActiveLayerIds(mapId).toMutableList()
        val factory = MapLayerViewPreferenceConverterFactory()
        screen.removeAll()
        // WHY: Reversed so the highest layer appears at the top of the list like other map apps
        val displayed = layers.filter { selectedLayers.contains(it.id) }
            .sortedBy { selectedLayers.indexOf(it.id) }
            .reversed()
        val headers = mutableListOf<LayerHeaderPreference>()
        val dividers = mutableListOf<Preference>()
        val categories = mutableMapOf<String, PreferenceCategory>()
        val onDragging: (Boolean) -> Unit = { dragging ->
            dividers.forEach { it.isVisible = !dragging }
            expanded.forEach { categories[it]?.isVisible = !dragging }
        }
        displayed
            .forEachIndexed { index, layer ->
                if (index > 0) {
                    val divider = Preference(context)
                    divider.layoutResource = R.layout.preference_divider
                    divider.isSelectable = false
                    dividers.add(divider)
                    screen.addPreference(divider)
                }

                val header = LayerHeaderPreference(context, index, displayed.size, onDragging) { destination, offset ->
                    val target = selectedLayers.indexOf(displayed[destination].id)
                    selectedLayers.remove(layer.id)
                    selectedLayers.add(target, layer.id)
                    repo.setActiveLayerIds(mapId, selectedLayers)
                    val reordered = populatePreferences(screen, context)
                    if (offset != null) {
                        onLayerDropped?.invoke(reordered[destination], offset)
                    }
                }
                header.title = layer.name
                header.summary = layer.description
                header.isExpanded = layer.id in expanded
                screen.addPreference(header)
                headers.add(header)

                val category = createCategory(context)
                categories[layer.id] = category
                category.isVisible = header.isExpanded
                screen.addPreference(category)

                header.onPreferenceClickListener = Preference.OnPreferenceClickListener {
                    header.isExpanded = !header.isExpanded
                    if (header.isExpanded) expanded.add(layer.id) else expanded.remove(layer.id)
                    category.isVisible = header.isExpanded
                    true
                }

                val isAlwaysEnabled = alwaysEnabledLayerIds.contains(layer.id)
                val base = DefaultMapLayerDefinitions.getBasePreferences(
                    context,
                    context.getString(R.string.visible)
                )
                val preferences = base + layer.preferences
                val viewPreferences = preferences.map {
                    it to factory.getConverter(it.type).convert(context, mapId, layer.id, it)
                }

                viewPreferences.forEach {
                    val preference = it.second
                    if (isAlwaysEnabled && it.first.id == DefaultMapLayerDefinitions.ENABLED) {
                        preference.isVisible = false
                    }

                    if (it.first.id == DefaultMapLayerDefinitions.ENABLED) {

                        header.isLayerEnabled = if (isAlwaysEnabled) {
                            true
                        } else {
                            val key = it.first.getFullPreferenceKey(mapId, layer.id)
                            prefs.getBoolean(key) ?: (it.first.defaultValue as? Boolean ?: true)
                        }

                        preference.onPreferenceChangeListener =
                            Preference.OnPreferenceChangeListener { pref: Preference, newValue: Any ->
                                header.isLayerEnabled = newValue as Boolean
                                true
                            }
                    }

                    category.addPreference(preference)

                    val dependency = it.first.getFullDependencyPreferenceKey(mapId, layer.id)
                    if (dependency != null) {
                        preference.dependency = dependency
                    }
                }

                val mapIdToName = mapOf(
                    MapToolRegistration.MAP_ID to context.getString(R.string.map),
                    NavigationToolRegistration.MAP_ID to context.getString(R.string.navigation),
                    OfflineMapsToolRegistration.PHOTO_MAPS_ID to context.getString(R.string.photo_maps)
                )

                if (layer.attribution != null) {
                    val licensePreference = createLabelPreference(
                        context,
                        context.getString(R.string.attribution),
                        markdown.toMarkdown(
                            layer.attribution.longAttribution ?: layer.attribution.attribution
                        )
                    )
                    category.addPreference(licensePreference)
                }

                val copyPreference = createLabelPreference(
                    context,
                    context.getString(R.string.copy_settings_to_other_maps)
                ) {
                    val otherMaps = getOtherMapIds()
                    Pickers.items(
                        context,
                        context.getString(R.string.copy_settings_to_other_maps),
                        otherMaps.mapNotNull { mapIdToName[it] },
                        otherMaps.indices.toList()
                    ) { indices ->
                        if (indices == null || indices.isEmpty()) {
                            return@items
                        }

                        val destinationIds = indices.map { otherMaps[it] }
                        repo.copyLayerPreferences(layer.id, mapId, destinationIds)
                        Alerts.toast(context, context.getString(R.string.settings_copied))
                    }
                }
                category.addPreference(copyPreference)

                val removePreference = createLabelPreference(
                    context,
                    context.getString(R.string.remove_layer)
                ) {
                    Alerts.dialog(
                        context,
                        context.getString(R.string.remove_layer),
                        layer.name
                    ) { cancelled ->
                        if (!cancelled) {
                            expanded.remove(layer.id)
                            selectedLayers.remove(layer.id)
                            repo.setActiveLayerIds(mapId, selectedLayers)
                            repo.removeLayerPreferences(mapId, layer.id)
                            populatePreferences(screen, context)
                        }
                    }
                }
                if (!isAlwaysEnabled) {
                    category.addPreference(removePreference)
                }
            }

        if (selectedLayers.isNotEmpty()) {
            val divider = Preference(context)
            divider.layoutResource = R.layout.preference_divider
            divider.isSelectable = false
            screen.addPreference(divider)
        }

        val additionalLayersPreference = createLabelPreference(
            context,
            context.getString(R.string.additional_layers)
        ) {
            val availableLayers = layers
                .sortedBy { it.name }
                .filter { !selectedLayers.contains(it.id) }
            Pickers.items(
                context,
                context.getString(R.string.additional_layers),
                availableLayers.map { getAdditionalLayerPickerLabel(context, it) }
            ) { selection ->
                if (selection == null) {
                    return@items
                }
                val newLayers = selection.map { availableLayers[it].id }
                newLayers.forEach {
                    repo.removeLayerPreferences(mapId, it)
                }
                selectedLayers.addAll(newLayers)
                repo.setActiveLayerIds(mapId, selectedLayers)
                populatePreferences(screen, context)
                onScrollToTop?.invoke()
            }
        }
        additionalLayersPreference.icon = Resources.drawable(context, R.drawable.ic_add)
        additionalLayersPreference.icon?.setTint(Resources.androidTextColorSecondary(context))
        screen.addPreference(additionalLayersPreference)
        return headers
    }

    private fun getAdditionalLayerPickerLabel(
        context: Context,
        layer: MapLayerDefinition
    ): CharSequence {
        val sourceName = layer.sourceName ?: return layer.name
        return buildSpannedString {
            append(layer.name)
            append("\n")
            color(Resources.androidTextColorSecondary(context)) {
                scale(0.85f) {
                    append(sourceName)
                }
            }
        }
    }

    private fun createLabelPreference(
        context: Context,
        title: CharSequence? = null,
        summary: CharSequence? = null,
        onClick: (() -> Unit)? = null
    ): Preference {
        val preference = SummaryClickablePreference(context)
        preference.title = title
        preference.summary = summary
        preference.isIconSpaceReserved = false
        preference.isSingleLineTitle = false
        preference.onPreferenceClickListener = Preference.OnPreferenceClickListener {
            onClick?.invoke()
            onClick != null
        }
        return preference
    }

    private fun getOtherMapIds(): List<String> {
        val mapIds = listOf(
            MapToolRegistration.MAP_ID,
            NavigationToolRegistration.MAP_ID,
            OfflineMapsToolRegistration.PHOTO_MAPS_ID
        )
        return mapIds.filter { it != mapId }
    }

    private fun createCategory(context: Context): PreferenceCategory {
        val category = PreferenceCategory(context)
        category.isSingleLineTitle = false
        category.isIconSpaceReserved = false
        return category
    }
}
