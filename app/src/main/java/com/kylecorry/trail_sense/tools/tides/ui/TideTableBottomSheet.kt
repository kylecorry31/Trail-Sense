package com.kylecorry.trail_sense.tools.tides.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentTideTableBottomSheetBinding
import com.kylecorry.trail_sense.databinding.ViewTideTableDayBinding
import com.kylecorry.trail_sense.databinding.ViewTideTableEntryBinding
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.extensions.Loaded
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveBottomSheetFragment
import com.kylecorry.trail_sense.shared.extensions.useBinding
import com.kylecorry.trail_sense.shared.extensions.useClick
import com.kylecorry.trail_sense.shared.extensions.useLoaded
import com.kylecorry.trail_sense.shared.extensions.useRender
import com.kylecorry.trail_sense.shared.extensions.useSettings
import com.kylecorry.trail_sense.tools.tides.domain.TideListEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

class TideTableBottomSheet : TrailSenseReactiveBottomSheetFragment(R.layout.fragment_tide_table_bottom_sheet) {

    private val formatter by lazy { FormatService.getInstance(requireContext()) }
    private val tideFormatter by lazy { TideFormatService(requireContext()) }

    var loadTides: suspend () -> List<Pair<LocalDate, List<TideListEntry>>> = { emptyList() }

    var hasOfficialTides = false
    var onTideSelected: (Instant) -> Unit = {}

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // WHY: A recreated sheet has lost the tides and listener which its owner gave it
        if (savedInstanceState != null) {
            dismiss()
        }
    }

    override fun update() {
        val binding = useBinding(FragmentTideTableBottomSheetBinding::bind)
        val units = useSettings { baseDistanceUnits }
        val loadedDays = useLoaded { loadTides() }
        val days = (loadedDays as? Loaded.Ready)?.value.orEmpty()
        val screen = useMemo(days) { TideTableScreen.from(days, Instant.now(), LocalDate.now()) }

        useClick(binding.tideTableTitle.rightButton) { dismiss() }

        useRender(hasOfficialTides) {
            binding.tideTableTitle.rightButton.contentDescription = getString(R.string.close)
            binding.tideTableOfficialNote.isVisible = it
        }

        useRender(screen to units) {
            val unitName = formatter.getDistanceUnitName(units, short = true).takeIf { screen.hasHeights }
            binding.tideTableHigh.text = formatter.join(getString(R.string.high_tide), unitName)
            binding.tideTableLow.text = formatter.join(getString(R.string.low_tide), unitName)
            binding.tideTableDays.removeAllViews()
            screen.days.forEach { addDay(binding.tideTableDays, it) }
        }
    }

    private fun addDay(parent: ViewGroup, day: TideTableDay) {
        val dayView = ViewTideTableDayBinding.inflate(layoutInflater, parent, false)
        val weekday = day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        val date = formatter.formatDate(
            day.date.atStartOfDay(ZoneId.systemDefault()),
            includeWeekDay = false,
            abbreviateMonth = true,
            includeYear = false
        )
        dayView.tideTableWeekday.text = weekday
        dayView.tideTableDate.text = date

        for (row in day.rows) {
            val column = if (row.entry.tide.isHigh) dayView.tideTableHighs else dayView.tideTableLows
            addTide(column, "$weekday $date", row)
        }
        parent.addView(dayView.root)
    }

    private fun addTide(parent: ViewGroup, date: String, row: TideTableRow) {
        val binding = ViewTideTableEntryBinding.inflate(layoutInflater, parent, false)
        val view = binding.root
        val tide = row.entry.tide
        val official = getString(R.string.official_tide).takeIf { !row.entry.isEstimated }
        val time = formatter.formatTime(tide.time.toInstant(), includeSeconds = false)
        val isLargeText = resources.configuration.fontScale > MAX_SINGLE_LINE_FONT_SCALE
        binding.tideTableTime.text = time
        binding.tideTableHeight.text = formatter.join(
            tide.height?.let { tideFormatter.formatShortHeight(it, includeUnits = false) },
            official,
            separator = if (isLargeText) FormatService.Separator.NewLine else FormatService.Separator.Dot
        )
        binding.tideTableHeight.isVisible = binding.tideTableHeight.text.isNotEmpty()

        // WHY: The time and what's beside it don't fit in a column with large text
        if (official != null || isLargeText) {
            view.orientation = LinearLayout.VERTICAL
            view.gravity = Gravity.CENTER_VERTICAL
            binding.tideTableSpacer.isVisible = false
        }

        if (row.isPast) {
            view.alpha = PAST_OPACITY
        }

        if (row.isNext) {
            view.setBackgroundResource(R.drawable.rounded_rectangle)
            view.backgroundTintList = ColorStateList.valueOf(
                Resources.getAndroidColorAttr(requireContext(), com.google.android.material.R.attr.colorSecondaryContainer)
            )
        }

        view.contentDescription = formatter.join(
            getString(R.string.next).takeIf { row.isNext },
            getString(if (tide.isHigh) R.string.high_tide else R.string.low_tide),
            date,
            time,
            tide.height?.let { tideFormatter.formatShortHeight(it) },
            official
        )
        view.setOnClickListener {
            onTideSelected(tide.time.toInstant())
            dismiss()
        }
        parent.addView(view)
    }

    private companion object {
        const val PAST_OPACITY = 0.5f
        const val MAX_SINGLE_LINE_FONT_SCALE = 1.15f
    }
}
