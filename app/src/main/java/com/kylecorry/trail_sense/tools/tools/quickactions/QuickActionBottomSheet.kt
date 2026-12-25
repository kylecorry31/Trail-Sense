package com.kylecorry.trail_sense.tools.tools.quickactions

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.doOnAttach
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.tabs.TabLayout
import com.kylecorry.andromeda.fragments.BoundBottomSheetDialogFragment
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ViewQuickActionSheetBinding
import com.kylecorry.trail_sense.main.theme.applyNightModeFilter
import com.kylecorry.trail_sense.shared.requireMainActivity
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickAction
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolQuickActionType
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.ui.QuickActionPickerDialog
import com.kylecorry.trail_sense.tools.tools.ui.widgets.ToolWidgetViewBinder

class QuickActionBottomSheet : BoundBottomSheetDialogFragment<ViewQuickActionSheetBinding>() {

    private var widgetBinder: ToolWidgetViewBinder? = null

    private val sheet: View
        get() = binding.root.parent as View

    val selectedTab: Int
        get() = if (isBound) binding.tabs.selectedTabPosition else TAB_QUICK_ACTIONS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            // WHY: The screen that the actions run on is recreated after this, so MainActivity opens a new sheet
            dismissAllowingStateLoss()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val screen = requireMainActivity().getFragment()
        if (savedInstanceState != null || screen == null) {
            dismissAllowingStateLoss()
            return
        }

        val quickActionBinder =
            MainActivityQuickActionBinder(screen, binding, viewLifecycleOwner, ::onRun)
        quickActionBinder.bind()
        widgetBinder = ToolWidgetViewBinder(screen, binding).also { it.bind() }

        childFragmentManager.setFragmentResultListener(
            QuickActionPickerDialog.RESULT_KEY,
            viewLifecycleOwner
        ) { _, _ -> quickActionBinder.bind() }

        binding.closeButton.setOnClickListener { dismiss() }
        binding.editQuickActions.setOnClickListener {
            QuickActionPickerDialog().show(childFragmentManager, null)
        }
        binding.holdQuickActionsRow.setOnClickListener {
            QuickActionPickerDialog.forHold().show(childFragmentManager, null)
        }

        bindTabs()
        view.doOnAttach {
            sheet.applyNightModeFilter()
            showTab(selectedTab)
        }
    }

    override fun onDestroyView() {
        widgetBinder?.unbind()
        widgetBinder = null
        super.onDestroyView()
    }

    override fun generateBinding(
        layoutInflater: LayoutInflater,
        container: ViewGroup?
    ): ViewQuickActionSheetBinding {
        return ViewQuickActionSheetBinding.inflate(layoutInflater, container, false)
    }

    fun selectTab(tab: Int) {
        binding.tabs.selectTab(binding.tabs.getTabAt(tab))
    }

    private fun bindTabs() {
        listOf(R.string.quick_actions, R.string.widgets).forEach {
            binding.tabs.addTab(binding.tabs.newTab().setText(it))
        }
        selectTab(arguments?.getInt(ARG_TAB) ?: TAB_QUICK_ACTIONS)
        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                showTab(tab.position)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {
            }

            override fun onTabReselected(tab: TabLayout.Tab) {
            }
        })
    }

    private fun showTab(tab: Int) {
        val isWidgets = tab == TAB_WIDGETS
        binding.quickActionsContainer.isVisible = !isWidgets
        binding.widgets.isVisible = isWidgets
        sheet.updateLayoutParams {
            height = if (isWidgets) {
                ViewGroup.LayoutParams.MATCH_PARENT
            } else {
                ViewGroup.LayoutParams.WRAP_CONTENT
            }
        }
        val behavior = (dialog as? BottomSheetDialog)?.behavior ?: return
        behavior.skipCollapsed = !isWidgets
        behavior.state = if (isWidgets) {
            BottomSheetBehavior.STATE_COLLAPSED
        } else {
            BottomSheetBehavior.STATE_EXPANDED
        }
    }

    private fun onRun(quickAction: ToolQuickAction) {
        val staysOpen = quickAction.type == ToolQuickActionType.Toggle ||
                quickAction.type == ToolQuickActionType.Hold ||
                quickAction.id == Tools.QUICK_ACTION_TOOL_WIDGETS
        if (!staysOpen) {
            dismiss()
        }
    }

    companion object {
        const val TAB_QUICK_ACTIONS = 0
        const val TAB_WIDGETS = 1
        private const val ARG_TAB = "tab"

        fun create(tab: Int): QuickActionBottomSheet {
            return QuickActionBottomSheet().apply {
                arguments = bundleOf(ARG_TAB to tab)
            }
        }
    }
}
