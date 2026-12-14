package com.kylecorry.trail_sense.tools.tides.ui

import android.content.res.ColorStateList
import android.graphics.Rect
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.core.text.bold
import androidx.core.text.buildSpannedString
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.setCompoundDrawables
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useArgument
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.list.ListView
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ListItemTideEntryBinding
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.DistanceUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.flatten
import com.kylecorry.trail_sense.shared.extensions.useCoordinateInputView
import com.kylecorry.trail_sense.shared.extensions.useNavController
import com.kylecorry.trail_sense.shared.extensions.useUnsavedChangesPrompt
import com.kylecorry.trail_sense.shared.views.CoordinateInputView
import com.kylecorry.trail_sense.shared.views.DurationInputView
import com.kylecorry.trail_sense.shared.views.MaterialSpinnerView
import com.kylecorry.trail_sense.shared.views.TextInputView
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.trail_sense.tools.guide.infrastructure.UserGuideUtils
import com.kylecorry.trail_sense.tools.tides.domain.LunitidalIntervalSource
import com.kylecorry.trail_sense.tools.tides.domain.TideForm
import com.kylecorry.trail_sense.tools.tides.domain.TideFormEntry
import com.kylecorry.trail_sense.tools.tides.domain.TideFormField
import com.kylecorry.trail_sense.tools.tides.domain.TideFrequencyClassifier
import com.kylecorry.trail_sense.tools.tides.domain.TideMethod
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.model.TideModel
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceRepo
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime

private typealias UpdateForm = ((TideForm) -> TideForm) -> Unit

class CreateTideFragment : TrailSenseReactiveFragment(R.layout.fragment_create_tide) {

    private val methods = listOf(TideMethod.TideModel, TideMethod.TideClock, TideMethod.LunitidalInterval)

    private val intervalSourceButtons = mapOf(
        LunitidalIntervalSource.Automatic to R.id.lunitidal_interval_automatic,
        LunitidalIntervalSource.Local to R.id.lunitidal_interval_local,
        LunitidalIntervalSource.Utc to R.id.lunitidal_interval_utc
    )

    override fun update() {
        val prefs = useService<UserPreferences>()
        val context = useAndroidContext()
        val tideRepo = useMemo(context) { TideSourceRepo.getInstance(context) }
        val units = useMemo(prefs) { prefs.baseDistanceUnits }
        val tideId = useArgument<Long>("edit_tide_id") ?: 0L

        val formRef = useRef(TideForm())
        val (form, setForm) = useState(formRef.current)
        val updateForm: UpdateForm = useMemo {
            { change: (TideForm) -> TideForm ->
                formRef.current = change(formRef.current)
                setForm(formRef.current)
            }
        }
        val (initialForm, setInitialForm) = useState<TideForm?>(null)
        val (submitAttempts, setSubmitAttempts) = useState(0)

        val savedTide = useBackgroundMemo(tideRepo, tideId) {
            SavedTide(if (tideId == 0L) null else onIO { tideRepo.getTideSource(tideId) })
        }

        val missing = if (submitAttempts > 0) form.getMissingFields() else emptyList()

        useToolbar()
        useInputListeners(updateForm)
        useSavedTide(savedTide, units, updateForm, setInitialForm)
        useMethodFields(form, missing)
        useTideTimes(form, TideFormField.TideTimes in missing, updateForm, formRef::current)
        useSaveButton(savedTide, form, tideRepo) {
            setSubmitAttempts(submitAttempts + 1)
        }
        useScrollToError(submitAttempts, missing)
        useUnsavedChangesPrompt(initialForm != null && initialForm != form)
    }

    private fun useToolbar() {
        val toolbarView = useView<Toolbar>(R.id.create_tide_title)

        useEffect(toolbarView) {
            toolbarView.leftButton.flatten()
            toolbarView.leftButton.contentDescription = getString(android.R.string.cancel)
            toolbarView.leftButton.setOnClickListener {
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
            toolbarView.rightButton.flatten()
            toolbarView.rightButton.contentDescription = getString(R.string.tool_user_guide_title)
            toolbarView.rightButton.setOnClickListener {
                UserGuideUtils.showGuide(this, R.raw.guide_tool_tides)
            }
        }
    }

    private fun useInputListeners(updateForm: UpdateForm) {
        val methodView = useView<MaterialSpinnerView>(R.id.estimate_algorithm_spinner)
        val intervalSourceView = useView<MaterialButtonToggleGroup>(R.id.lunitidal_interval_source)
        val intervalView = useView<DurationInputView>(R.id.lunitidal_interval_duration)
        val nameView = useView<TextInputView>(R.id.tide_name)
        val locationView = useCoordinateInputView(R.id.tide_location, lifecycleHookTrigger)
        val frequencyView = useView<MaterialButtonToggleGroup>(R.id.tide_frequency)
        val diurnalView = useView<MaterialButton>(R.id.tide_frequency_diurnal)
        val semidiurnalView = useView<MaterialButton>(R.id.tide_frequency_semidiurnal)

        useEffect(methodView) {
            methodView.setHint(getString(R.string.estimate_method))
            methodView.setItems(methods.map { getMethodName(it) })
            methodView.setDescriptions(methods.map { getMethodDescription(it) })
            methodView.setOnItemSelectedListener { position ->
                updateForm { it.copy(method = methods[position ?: 0]) }
            }
        }

        useEffect(intervalSourceView) {
            intervalSourceView.addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (isChecked) {
                    updateForm { it.copy(intervalSource = getIntervalSource(checkedId)) }
                }
            }
        }

        useEffect(intervalView) {
            intervalView.showSeconds = false
            intervalView.allowNegative = true
            intervalView.hint = getString(R.string.required_field_label, getString(R.string.lunitidal_interval))
            intervalView.setOnDurationChangeListener { duration ->
                updateForm { it.copy(interval = duration ?: Duration.ZERO) }
            }
        }

        useEffect(nameView) {
            nameView.setOnTextChangeListener { text ->
                updateForm { it.copy(name = getTideName(text)) }
            }
        }

        useEffect(locationView) {
            locationView.setOnCoordinateChangeListener { location ->
                updateForm { it.copy(location = location) }
            }
        }

        useEffect(diurnalView, semidiurnalView) {
            diurnalView.text = getFrequencyLabel(1, R.string.tide_diurnal)
            semidiurnalView.text = getFrequencyLabel(2, R.string.tide_semidiurnal)
        }

        useEffect(frequencyView) {
            frequencyView.addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (isChecked) {
                    updateForm { it.copy(isSemidiurnal = checkedId == R.id.tide_frequency_semidiurnal) }
                }
            }
        }
    }

    private fun useSavedTide(
        savedTide: SavedTide?,
        units: DistanceUnits,
        updateForm: UpdateForm,
        setInitialForm: (TideForm) -> Unit
    ) {
        val methodView = useView<MaterialSpinnerView>(R.id.estimate_algorithm_spinner)
        val intervalSourceView = useView<MaterialButtonToggleGroup>(R.id.lunitidal_interval_source)
        val intervalView = useView<DurationInputView>(R.id.lunitidal_interval_duration)
        val nameView = useView<TextInputView>(R.id.tide_name)
        val locationView = useView<CoordinateInputView>(R.id.tide_location)
        val frequencyView = useView<MaterialButtonToggleGroup>(R.id.tide_frequency)

        useEffect(
            savedTide,
            methodView,
            intervalSourceView,
            intervalView,
            nameView,
            locationView,
            frequencyView
        ) {
            val source = (savedTide ?: return@useEffect).source
            val saved = source?.let { TideForm.from(it, units) }
            val filled = saved ?: TideForm(entries = listOf(TideFormEntry(true, null, null)))

            if (saved != null) {
                nameView.text = saved.name
                locationView.coordinate = saved.location
            }
            intervalSourceView.check(intervalSourceButtons.getValue(filled.intervalSource))
            frequencyView.check(
                if (filled.isSemidiurnal) R.id.tide_frequency_semidiurnal else R.id.tide_frequency_diurnal
            )
            intervalView.updateDuration(filled.interval)
            methodView.setSelection(methods.indexOf(filled.method))

            // WHY: The location field rounds the coordinate, so compare against what it holds
            val shown = filled.copy(name = getTideName(nameView.text), location = locationView.coordinate)
            updateForm { shown }
            setInitialForm(shown)
        }
    }

    private fun useMethodFields(form: TideForm, missing: List<TideFormField>) {
        val intervalGroupView = useView<View>(R.id.lunitidal_interval_group)
        val intervalDescriptionView = useView<TextView>(R.id.lunitidal_interval_source_description)
        val intervalView = useView<DurationInputView>(R.id.lunitidal_interval_duration)
        val locationView = useView<CoordinateInputView>(R.id.tide_location)
        val frequencyGroupView = useView<View>(R.id.tide_frequency_group)
        val isIntervalMissing = TideFormField.Interval in missing
        val isLocationMissing = TideFormField.Location in missing

        useEffect(intervalGroupView, form.method) {
            intervalGroupView.isVisible = form.method == TideMethod.LunitidalInterval
        }

        useEffect(intervalDescriptionView, form.intervalSource) {
            intervalDescriptionView.text = getIntervalSourceDescription(form.intervalSource)
        }

        useEffect(intervalView, form.requiresInterval, isIntervalMissing) {
            intervalView.isVisible = form.requiresInterval
            intervalView.error = getRequiredError(isIntervalMissing)
        }

        useEffect(locationView, form.requiresLocation, isLocationMissing) {
            locationView.required = form.requiresLocation
            locationView.error = getRequiredError(isLocationMissing)
        }

        useEffect(frequencyGroupView, form.method) {
            frequencyGroupView.isVisible = form.method == TideMethod.TideClock
        }
    }

    private fun useTideTimes(
        form: TideForm,
        isMissing: Boolean,
        updateForm: UpdateForm,
        getForm: () -> TideForm
    ) {
        val showTideTimesView = useView<View>(R.id.show_tide_times)
        val groupView = useView<View>(R.id.tide_times_group)
        val titleView = useView<TextView>(R.id.tide_times_title)
        val descriptionView = useView<TextView>(R.id.tide_times_description)
        val addTideView = useView<ImageButton>(R.id.add_tide_entry)
        val listView = useView<RecyclerView>(R.id.tide_times)

        val prefs = useService<UserPreferences>()
        val formatService = useService<FormatService>()
        val shouldScrollToNewEntry = useRef(false)
        val (isExpanded, setExpanded) = useState(false)
        val isShown = form.requiresTideTimes || form.hasTideTimes || isExpanded

        val list = useMemo(listView, prefs, formatService) {
            createTideTimesList(listView, prefs, formatService, getForm) { change ->
                updateForm { it.copy(entries = change(it.entries)) }
            }
        }

        useEffect(showTideTimesView) {
            showTideTimesView.setOnClickListener {
                setExpanded(true)
            }
        }

        useEffect(addTideView) {
            addTideView.setOnClickListener {
                shouldScrollToNewEntry.current = true
                updateForm {
                    val isHigh = it.entries.lastOrNull()?.isHigh?.not() ?: true
                    it.copy(entries = it.entries + TideFormEntry(isHigh, null, null))
                }
            }
        }

        useEffect(showTideTimesView, groupView, isShown) {
            showTideTimesView.isVisible = !isShown
            groupView.isVisible = isShown
        }

        useEffect(titleView, form.requiresTideTimes) {
            val title = getString(R.string.tide_times)
            titleView.text = if (form.requiresTideTimes) {
                getString(R.string.required_field_label, title)
            } else {
                title
            }
        }

        useEffect(descriptionView, form.requiresTideTimes, form.requiresHighTide, isMissing) {
            updateTideTimesDescription(descriptionView, form, isMissing)
        }

        useEffect(list, form.entries) {
            list.setData(form.entries)
            if (shouldScrollToNewEntry.current) {
                shouldScrollToNewEntry.current = false
                list.scrollToPosition(form.entries.lastIndex)
            }
        }
    }

    private fun useSaveButton(
        savedTide: SavedTide?,
        form: TideForm,
        tideRepo: TideSourceRepo,
        onInvalid: () -> Unit
    ) {
        val toolbarView = useView<Toolbar>(R.id.create_tide_title)
        val navController = useNavController()
        val prefs = useService<UserPreferences>()

        useEffect(toolbarView, navController, prefs, tideRepo, savedTide, form, onInvalid) {
            toolbarView.actionButton.setOnClickListener {
                if (form.getMissingFields().isNotEmpty()) {
                    onInvalid()
                    return@setOnClickListener
                }
                val source = (savedTide ?: return@setOnClickListener).source
                toolbarView.actionButton.isEnabled = false
                inBackground {
                    val isModelSemidiurnal = isModelSemidiurnal(form)
                    val id = onIO {
                        tideRepo.addTideSource(
                            form.toTideSource(source?.id ?: 0L, source?.isVisible ?: true, isModelSemidiurnal)
                        )
                    }

                    onMain {
                        if (source == null) {
                            prefs.tides.lastTide = id
                            navController.popBackStack(R.id.tidesFragment, false)
                        } else {
                            navController.navigateUp()
                        }
                    }
                }
            }
        }
    }

    private fun useScrollToError(submitAttempts: Int, missing: List<TideFormField>) {
        val intervalView = useView<View>(R.id.lunitidal_interval_duration)
        val locationView = useView<View>(R.id.tide_location)
        val tideTimesView = useView<View>(R.id.tide_times_group)

        // WHY: Called after the hooks that show the errors, so they are laid out before scrolling
        useEffect(submitAttempts) {
            when (missing.firstOrNull()) {
                TideFormField.Interval -> scrollTo(intervalView)
                TideFormField.Location -> scrollTo(locationView)
                TideFormField.TideTimes -> scrollTo(tideTimesView)
                null -> {}
            }
        }
    }

    private fun createTideTimesList(
        listView: RecyclerView,
        prefs: UserPreferences,
        formatService: FormatService,
        getForm: () -> TideForm,
        updateEntries: ((List<TideFormEntry>) -> List<TideFormEntry>) -> Unit
    ): ListView<TideFormEntry> {
        fun replace(old: TideFormEntry, new: TideFormEntry) {
            if (old != new) {
                updateEntries { entries -> entries.map { if (it === old) new else it } }
            }
        }

        val list = ListView<TideFormEntry>(listView, R.layout.list_item_tide_entry) { view, tide ->
            val itemBinding = ListItemTideEntryBinding.bind(view)

            itemBinding.tideType.text = getTideTypeLetter(tide.isHigh)
            itemBinding.tideType.setOnClickListener {
                replace(tide, tide.copy(isHigh = !tide.isHigh))
            }

            itemBinding.delete.setOnClickListener {
                updateEntries { entries -> entries.filterNot { it === tide } }
                CustomUiUtils.snackbar(
                    this,
                    getString(R.string.tide_deleted),
                    action = getString(R.string.undo)
                ) {
                    updateEntries { it + tide }
                }
            }

            itemBinding.tideTime.text = tide.time?.let { formatTime(formatService, it) }
                ?: getString(R.string.time_not_set)

            itemBinding.tideTime.setOnClickListener {
                inBackground {
                    val form = getForm()
                    val default = tide.time ?: form.estimateTime(tide, isModelSemidiurnal(form))
                    onMain {
                        CustomUiUtils.pickDatetime(
                            requireContext(),
                            prefs.use24HourTime,
                            default?.toLocalDateTime() ?: LocalDateTime.now()
                        ) {
                            if (it != null) {
                                replace(tide, tide.copy(time = it.toZonedDateTime()))
                            }
                        }
                    }
                }
            }

            itemBinding.tideHeight.text = formatHeight(formatService, tide.height)
            itemBinding.tideHeight.setOnClickListener {
                val heightUnits = formatService.sortDistanceUnits(DistanceUtils.humanDistanceUnits)
                CustomUiUtils.pickDistance(
                    requireContext(),
                    heightUnits,
                    tide.height,
                    getString(R.string.height)
                ) { distance, cancelled ->
                    if (!cancelled) {
                        replace(tide, tide.copy(height = distance))
                    }
                }
            }
        }

        list.addLineSeparator()
        return list
    }

    private fun updateTideTimesDescription(view: TextView, form: TideForm, isMissing: Boolean) {
        view.isVisible = form.requiresTideTimes
        val description = getString(
            if (form.requiresHighTide) {
                R.string.tide_times_high_required_description
            } else {
                R.string.tide_times_required_description
            }
        )
        val color = MaterialColors.getColor(
            view,
            if (isMissing) {
                androidx.appcompat.R.attr.colorError
            } else {
                com.google.android.material.R.attr.colorOnSurfaceVariant
            }
        )
        view.text = description
        view.contentDescription = if (isMissing) getString(R.string.error_description, description) else null
        view.setTextColor(color)
        view.setCompoundDrawables(
            Resources.dp(requireContext(), 16f).toInt(),
            left = if (isMissing) R.drawable.ic_alert else null
        )
        TextViewCompat.setCompoundDrawableTintList(view, ColorStateList.valueOf(color))
    }

    private suspend fun isModelSemidiurnal(form: TideForm): Boolean {
        val location = form.location
        if (form.method != TideMethod.TideModel || location == null) {
            return true
        }
        val harmonics = TideModel.getHarmonics(location)?.harmonics ?: return true
        return TideFrequencyClassifier.isSemidiurnal(harmonics)
    }

    private fun scrollTo(view: View) {
        view.post {
            view.requestRectangleOnScreen(Rect(0, 0, view.width, view.height))
        }
    }

    private fun getTideName(text: CharSequence?): String? {
        return text?.toString()?.takeIf { it.isNotBlank() }
    }

    private fun getRequiredError(isMissing: Boolean): String? {
        return if (isMissing) getString(R.string.required_field_error) else null
    }

    private fun getIntervalSource(buttonId: Int): LunitidalIntervalSource {
        return intervalSourceButtons.entries.firstOrNull { it.value == buttonId }?.key
            ?: LunitidalIntervalSource.Automatic
    }

    private fun formatTime(formatService: FormatService, time: ZonedDateTime): String {
        return formatService.formatDateTime(time, false, abbreviateMonth = true)
    }

    private fun formatHeight(formatService: FormatService, height: Distance?): String {
        return if (height == null) getString(R.string.dash) else formatService.formatDistance(height, 2)
    }

    private fun getTideTypeLetter(isHigh: Boolean): String {
        return getString(if (isHigh) R.string.high_tide_letter else R.string.low_tide_letter)
    }

    private fun getFrequencyLabel(tidesPerDay: Int, name: Int): CharSequence {
        return buildSpannedString {
            bold {
                append(tidesPerDay.toString())
            }
            append("    ")
            append(getString(name))
        }
    }

    private fun getMethodName(method: TideMethod): String {
        return getString(
            when (method) {
                TideMethod.TideModel -> R.string.tide_model_auto
                TideMethod.TideClock -> R.string.tide_clock
                TideMethod.LunitidalInterval -> R.string.lunitidal_interval
            }
        )
    }

    private fun getMethodDescription(method: TideMethod): String {
        return getString(
            when (method) {
                TideMethod.TideModel -> R.string.tide_estimation_description_tide_model
                TideMethod.TideClock -> R.string.tide_estimation_description_tide_clock
                TideMethod.LunitidalInterval -> R.string.tide_estimation_description_lunitidal_interval
            }
        )
    }

    private fun getIntervalSourceDescription(source: LunitidalIntervalSource): String {
        return getString(
            when (source) {
                LunitidalIntervalSource.Automatic -> R.string.tide_estimation_description_lunitidal_interval_auto
                LunitidalIntervalSource.Local -> R.string.tide_estimation_description_lunitidal_interval_local
                LunitidalIntervalSource.Utc -> R.string.tide_estimation_description_lunitidal_interval_utc
            }
        )
    }

    private data class SavedTide(val source: TideSource?)
}
